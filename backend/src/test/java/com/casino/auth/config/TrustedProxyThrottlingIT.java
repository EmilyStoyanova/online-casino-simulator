package com.casino.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.casino.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Throttling behind Render with the Vercel rewrite's secret configured (B1 of
 * infrastructure/production-rollout.md), over real HTTP with the embedded Tomcat. The resend limit per
 * client address (20 per hour) stands for every per-address limit: they all key on
 * {@code request.getRemoteAddr()}. Registration is closed, as on Render; resend requests are counted anyway.
 *
 * <p>The tests share one application context and therefore one throttle store: each uses its own client
 * addresses, and only {@link #requestsWithoutTheSecretShareTheProxyAddressWhateverTheyForge} uses the TCP
 * peer's bucket.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.security.trusted-proxy.secrets=" + TrustedProxyThrottlingIT.SECRET)
@ActiveProfiles("render")
@Import({TestcontainersConfiguration.class, ClientAddressIT.ProbeConfiguration.class})
class TrustedProxyThrottlingIT {

    static final String SECRET = "5c2e7a9b1d3f4e6a8c0b2d4f6e8a0c1b3d5f7e9a1c3e5b7d9f1a3c5e7b9d1f3a";
    private static final int RESEND_LIMIT = 20;

    @LocalServerPort
    private int port;

    @Autowired
    private ClientAddressIT.ClientAddressProbe probe;

    @Test
    void requestsWithoutTheSecretShareTheProxyAddressWhateverTheyForge() throws Exception {
        String token = csrfToken();

        for (int attempt = 1; attempt <= RESEND_LIMIT; attempt++) {
            // A different forged address in every header and every request; half of them with a wrong secret.
            Map<String, String> forged = new HashMap<>(Map.of("X-Forwarded-For", "198.51.100." + attempt,
                    "X-Real-IP", "198.51.101." + attempt, "Forwarded", "for=198.51.102." + attempt,
                    "CF-Connecting-IP", "198.51.103." + attempt, "True-Client-IP", "198.51.104." + attempt));
            if (attempt % 2 == 0) {
                forged.put("X-Origin-Secret", SECRET.replace('5', '6'));
            }
            assertThat(resend(token, forged).statusCode()).as("attempt %d", attempt).isEqualTo(202);
            assertThat(probe.remoteAddr).isEqualTo("127.0.0.1");
        }

        HttpResponse<String> blocked = resend(token, Map.of("X-Forwarded-For", "203.0.113.250", "X-Origin-Secret", "guess"));

        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.body()).contains("\"code\":\"TOO_MANY_ATTEMPTS\"");
    }

    @Test
    void clientsBehindTheFrontendProxyHaveTheirOwnLimits() throws Exception {
        String token = csrfToken();

        for (int attempt = 1; attempt <= RESEND_LIMIT; attempt++) {
            assertThat(resend(token, viaVercel("203.0.113.10")).statusCode()).as("attempt %d", attempt).isEqualTo(202);
        }
        assertThat(probe.remoteAddr).isEqualTo("203.0.113.10");

        // The first client is blocked, and an entry appended after Vercel's does not move it.
        assertThat(resend(token, viaVercel("203.0.113.10")).statusCode()).isEqualTo(429);
        assertThat(resend(token, viaVercel("203.0.113.10, 203.0.113.99")).statusCode()).isEqualTo(429);
        // Another visitor is not affected by it: the shared limit of B1 is gone.
        assertThat(resend(token, viaVercel("203.0.113.11")).statusCode()).isEqualTo(202);
        assertThat(probe.remoteAddr).isEqualTo("203.0.113.11");
    }

    @Test
    void addressesInOneIpv6Slash64ShareALimit() throws Exception {
        String token = csrfToken();

        for (int attempt = 1; attempt <= RESEND_LIMIT; attempt++) {
            String rotated = "2001:db8:42:7::" + Integer.toHexString(attempt);
            assertThat(resend(token, viaVercel(rotated)).statusCode()).as("attempt %d", attempt).isEqualTo(202);
        }

        assertThat(resend(token, viaVercel("2001:db8:42:7::ffff")).statusCode()).isEqualTo(429);
        assertThat(resend(token, viaVercel("2001:db8:42:8::1")).statusCode()).isEqualTo(202);
    }

    // ------------------------------------------------------------------ helpers

    /** What the Vercel rewrite sends: its secret and the visitor's address, followed by what Render appended. */
    private static Map<String, String> viaVercel(String forwardedFor) {
        return Map.of("X-Origin-Secret", SECRET, "X-Forwarded-For", forwardedFor + ", 198.51.100.200",
                "X-Real-IP", "198.51.100.201");
    }

    private HttpResponse<String> resend(String token, Map<String, String> headers) throws IOException, InterruptedException {
        String body = "{\"email\":\"probe-" + UUID.randomUUID() + "@example.com\",\"language\":\"en\"}";
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri("/api/v1/auth/email-verification/resend"))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(builder::header);
        return send(builder.build());
    }

    private String csrfToken() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/v1/auth/csrf")).GET().build());
        String cookie = response.headers().allValues("Set-Cookie").stream()
                .filter(header -> header.startsWith("XSRF-TOKEN=")).findFirst().orElseThrow();
        return cookie.substring("XSRF-TOKEN=".length(), cookie.indexOf(';'));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private static HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
