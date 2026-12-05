package com.casino.common.email.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpTimeoutException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The Brevo sender against a mock server: never a real request. */
@ExtendWith(OutputCaptureExtension.class)
class BrevoEmailSenderTest {

    /** Not a real key: a placeholder with Brevo's prefix, so the log check below is meaningful. */
    private static final String KEY = "xkeysib-test-placeholder-not-a-real-key";
    private static final String URL = "https://api.brevo.test/v3/smtp/email";
    private static final EmailMessage MESSAGE = new EmailMessage("alice@example.com", "Subject",
            "<p>secret-html https://casino.test/complete-registration#token=AAAA</p>", "secret-text", "registration-link");

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final BrevoEmailSender sender = new BrevoEmailSender(builder, URI.create("https://api.brevo.test/v3"), KEY,
            "sender@example.com", "Online Casino Simulator");

    @Test
    void sendsTheDocumentedRequestAndReadsTheMessageId() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", KEY))
                .andExpect(header("accept", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"sender":{"name":"Online Casino Simulator","email":"sender@example.com"},
                         "to":[{"email":"alice@example.com","contactPixelTrackingConsent":false}],
                         "subject":"Subject",
                         "htmlContent":"<p>secret-html https://casino.test/complete-registration#token=AAAA</p>",
                         "textContent":"secret-text","tags":["registration-link"]}""", org.springframework.test.json.JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"messageId\":\"<201798300811.5787683@relay.domain.com>\"}"));

        assertThat(sender.send(MESSAGE)).isEqualTo(new DeliveryResult.Sent("<201798300811.5787683@relay.domain.com>"));
        server.verify();
    }

    @Test
    void classifiesEveryOutcome() {
        assertThat(respond(HttpStatus.BAD_REQUEST, "{\"code\":\"invalid_parameter\",\"message\":\"bad alice@example.com\"}"))
                .isEqualTo(new DeliveryResult.NotSent("HTTP_400", false));
        assertThat(respond(HttpStatus.UNAUTHORIZED, "{\"code\":\"unauthorized\",\"message\":\"Key not found\"}"))
                .isEqualTo(new DeliveryResult.NotSent("HTTP_401", true));
        assertThat(respond(HttpStatus.FORBIDDEN, "{}")).isEqualTo(new DeliveryResult.NotSent("HTTP_403", true));
        assertThat(respond(HttpStatus.TOO_MANY_REQUESTS, "")).isEqualTo(new DeliveryResult.NotSent("HTTP_429", true));
        assertThat(respond(HttpStatus.UNPROCESSABLE_CONTENT, "")).isEqualTo(new DeliveryResult.NotSent("HTTP_422", false));
        assertThat(respond(HttpStatus.INTERNAL_SERVER_ERROR, "")).isEqualTo(new DeliveryResult.Uncertain("HTTP_500"));
        assertThat(respond(HttpStatus.BAD_GATEWAY, "<html>")).isEqualTo(new DeliveryResult.Uncertain("HTTP_502"));
    }

    @Test
    void transportFailuresAreNotSentOrUncertain() {
        server.expect(requestTo(URL)).andRespond(withException(new ConnectException("refused")));
        assertThat(sender.send(MESSAGE)).isEqualTo(new DeliveryResult.NotSent("CONNECT_FAILED", true));
        server.reset();
        server.expect(requestTo(URL)).andRespond(withException(new HttpTimeoutException("timed out")));
        assertThat(sender.send(MESSAGE)).isEqualTo(new DeliveryResult.Uncertain("TIMEOUT"));
        server.reset();
        server.expect(requestTo(URL)).andRespond(withException(new java.io.IOException("reset")));
        assertThat(sender.send(MESSAGE)).isEqualTo(new DeliveryResult.Uncertain("IO_ERROR"));
    }

    @Test
    void logsNeverContainTheKeyTheRecipientTheBodiesOrBrevosMessage(CapturedOutput output) {
        respond(HttpStatus.UNAUTHORIZED, "{\"code\":\"unauthorized\",\"message\":\"Key " + KEY + " for alice@example.com\"}");
        respond(HttpStatus.BAD_REQUEST, "{\"code\":\"<script>alice@example.com\",\"message\":\"x\"}");
        respond(HttpStatus.CREATED, "{\"messageId\":\"m\"}");

        assertThat(output.getAll()).contains("HTTP 401 (unauthorized)", "Authorized IPs", "(no code)")
                .doesNotContain(KEY, "alice@example.com", "secret-html", "secret-text", "#token=");
    }

    private DeliveryResult respond(HttpStatus status, String body) {
        server.reset();
        server.expect(requestTo(URL)).andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON).body(body));
        return sender.send(MESSAGE);
    }
}
