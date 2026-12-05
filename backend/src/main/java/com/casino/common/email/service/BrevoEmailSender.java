package com.casino.common.email.service;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Sends emails with Brevo's transactional email API ({@code POST /v3/smtp/email}, header
 * {@code api-key}). The key comes from the backend configuration only ({@code BREVO_API_KEY}); it is
 * never logged, returned or sent anywhere else.
 *
 * <p>Brevo documents no idempotency key, so delivery is at least once: a timeout or a server error is
 * reported as {@link DeliveryResult.Uncertain} (the email may have been delivered). Classification:
 * <ul>
 *   <li>{@code 2xx}: sent ({@code messageId} from the response);</li>
 *   <li>{@code 400} and other {@code 4xx}: not sent, permanent (an invalid request does not get better);</li>
 *   <li>{@code 401}/{@code 403}: not sent, retryable: a rejected key or a client IP that is not in
 *       Brevo's "Authorized IPs" (the owner can fix both; logged as an error with that hint);</li>
 *   <li>{@code 429}: not sent, retryable;</li>
 *   <li>{@code 5xx}, timeouts and other I/O errors: uncertain, retryable;</li>
 *   <li>connection refused, unknown host: not sent, retryable.</li>
 * </ul>
 * Logs contain the HTTP status and Brevo's error {@code code} at most, never the response message,
 * the recipient, the bodies or the key.
 */
public class BrevoEmailSender implements EmailSender {

    static final String SEND_PATH = "/smtp/email";

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailSender.class);
    /** Brevo's error codes are lower-case words (e.g. {@code invalid_parameter}); anything else is not logged. */
    private static final Pattern SAFE_CODE = Pattern.compile("[a-z_]{1,40}");
    private static final Pattern MESSAGE_ID = Pattern.compile("\"messageId\"\\s*:\\s*\"([^\"]{1,200})\"");
    private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*\"([^\"]*)\"");

    private final RestClient restClient;
    private final Sender sender;

    /**
     * @param builder     a builder with the HTTP client (timeouts) already set; tests bind a mock server to it
     * @param baseUrl     {@code https://api.brevo.com/v3}
     * @param apiKey      the restricted transactional key
     * @param senderEmail the verified sender address
     * @param senderName  the sender's display name
     */
    public BrevoEmailSender(RestClient.Builder builder, URI baseUrl, String apiKey, String senderEmail, String senderName) {
        Objects.requireNonNull(apiKey, "apiKey");
        this.restClient = builder.baseUrl(baseUrl.toString())
                .defaultHeader("api-key", apiKey)
                .defaultHeader("accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.sender = new Sender(Objects.requireNonNull(senderName, "senderName"), Objects.requireNonNull(senderEmail, "senderEmail"));
    }

    @Override
    public DeliveryResult send(EmailMessage message) {
        // contactPixelTrackingConsent=false anonymises open and click events where Brevo's per-contact
        // consent feature is enabled; Brevo ignores it otherwise. It does not stop link rewriting.
        SendRequest body = new SendRequest(sender, List.of(new Recipient(message.to(), false)), message.subject(),
                message.htmlContent(), message.textContent(), List.of(message.tag()));
        try {
            return restClient.post().uri(SEND_PATH).contentType(MediaType.APPLICATION_JSON).body(body)
                    .exchange((request, response) -> classify(response), true);
        } catch (ResourceAccessException ex) {
            return transportFailure(ex);
        } catch (RestClientException ex) {
            log.warn("Brevo request failed before a response was classified ({})", ex.getClass().getSimpleName());
            return new DeliveryResult.Uncertain("CLIENT_ERROR");
        }
    }

    private DeliveryResult classify(ClientHttpResponse response) throws IOException {
        HttpStatusCode status = response.getStatusCode();
        int code = status.value();
        if (status.is2xxSuccessful()) {
            String messageId = readMessageId(response);
            log.info("Brevo accepted an email (HTTP {})", code);
            return new DeliveryResult.Sent(messageId);
        }
        String brevoCode = readErrorCode(response);
        String failure = "HTTP_" + code;
        if (code == 401 || code == 403) {
            log.error("Brevo rejected the request with HTTP {} ({}): check that BREVO_API_KEY is valid and that this "
                    + "server's IP address is in Brevo's Authorized IPs (Settings > Security). Retrying later.", code, brevoCode);
            return new DeliveryResult.NotSent(failure, true);
        }
        if (code == 429) {
            log.warn("Brevo rate limit reached (HTTP 429); retrying later");
            return new DeliveryResult.NotSent(failure, true);
        }
        if (status.is4xxClientError()) {
            log.error("Brevo rejected an email with HTTP {} ({}); it will not be retried", code, brevoCode);
            return new DeliveryResult.NotSent(failure, false);
        }
        log.warn("Brevo answered HTTP {} ({}); the email may or may not have been sent, retrying later", code, brevoCode);
        return new DeliveryResult.Uncertain(failure);
    }

    private static String readMessageId(ClientHttpResponse response) {
        try {
            String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = MESSAGE_ID.matcher(body);
            return matcher.find() ? matcher.group(1) : null;
        } catch (IOException ex) {
            return null;
        }
    }

    /** Only Brevo's machine-readable {@code code}, never its {@code message}. */
    private static String readErrorCode(ClientHttpResponse response) {
        try {
            String body = new String(response.getBody().readNBytes(4096), StandardCharsets.UTF_8);
            Matcher matcher = ERROR_CODE.matcher(body);
            if (matcher.find() && SAFE_CODE.matcher(matcher.group(1)).matches()) {
                return matcher.group(1);
            }
        } catch (IOException ex) {
            // No code then.
        }
        return "no code";
    }

    private static DeliveryResult transportFailure(ResourceAccessException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof UnknownHostException
                    || cause instanceof NoRouteToHostException) {
                log.warn("Brevo could not be reached ({}); retrying later", cause.getClass().getSimpleName());
                return new DeliveryResult.NotSent("CONNECT_FAILED", true);
            }
            if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
                log.warn("Brevo did not answer in time; the email may or may not have been sent, retrying later");
                return new DeliveryResult.Uncertain("TIMEOUT");
            }
        }
        log.warn("Brevo request failed ({}); the email may or may not have been sent, retrying later",
                ex.getClass().getSimpleName());
        return new DeliveryResult.Uncertain("IO_ERROR");
    }

    /** Request body of {@code POST /v3/smtp/email} (only the fields used here). */
    record SendRequest(Sender sender, List<Recipient> to, String subject, String htmlContent, String textContent,
                       List<String> tags) {
    }

    record Sender(String name, String email) {
    }

    record Recipient(String email, boolean contactPixelTrackingConsent) {
    }
}
