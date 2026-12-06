package com.casino.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.Collections;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** {@link TrustedProxyClientAddressFilter}: which requests may name their client address, and how it is read. */
class TrustedProxyClientAddressFilterTest {

    private static final String SECRET = "a3f1c9e07b2d4e6f8a1b3c5d7e9f0a2b4c6d8e0f1a3b5c7d9e1f3a5b7c9d1e3f";
    private static final String NEXT_SECRET = "0f9e8d7c6b5a49382716051f2e3d4c5b6a798897a6b5c4d3e2f1001122334455";
    private static final String PROXY = "10.20.30.40";

    private final TrustedProxyClientAddressFilter filter = new TrustedProxyClientAddressFilter(List.of(SECRET));

    @Test
    void aRequestFromTheFrontendProxyUsesTheLeftMostForwardedForEntry() throws Exception {
        // Vercel wrote the visitor's address; Render's proxy appended the address it saw (Vercel's).
        HttpServletRequest seen = filter(request(SECRET, "203.0.113.7, 198.51.100.20"));

        assertThat(seen.getRemoteAddr()).isEqualTo("203.0.113.7");
        assertThat(seen.getRemoteHost()).isEqualTo("203.0.113.7");
    }

    @Test
    void withoutTheSecretForwardedHeadersAreIgnored() throws Exception {
        MockHttpServletRequest request = request(null, "203.0.113.7");
        request.addHeader("X-Real-IP", "203.0.113.8");
        request.addHeader("Forwarded", "for=203.0.113.9");

        assertThat(filter(request).getRemoteAddr()).isEqualTo(PROXY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "wrong", "A3F1C9E07B2D4E6F8A1B3C5D7E9F0A2B4C6D8E0F1A3B5C7D9E1F3A5B7C9D1E3F",
            SECRET + " ", SECRET + "0"})
    void aWrongSecretIsIgnored(String presented) throws Exception {
        assertThat(filter(request(presented, "203.0.113.7")).getRemoteAddr()).isEqualTo(PROXY);
    }

    @Test
    void duringARotationBothSecretsAreAccepted() throws Exception {
        TrustedProxyClientAddressFilter rotating = new TrustedProxyClientAddressFilter(List.of(SECRET, NEXT_SECRET));

        assertThat(filter(rotating, request(SECRET, "203.0.113.7")).getRemoteAddr()).isEqualTo("203.0.113.7");
        assertThat(filter(rotating, request(NEXT_SECRET, "203.0.113.8")).getRemoteAddr()).isEqualTo("203.0.113.8");
    }

    @Test
    void withoutConfiguredSecretsTheFilterDoesNothing() throws Exception {
        TrustedProxyClientAddressFilter off = new TrustedProxyClientAddressFilter(List.of(""));

        assertThat(off.enabled()).isFalse();
        assertThat(filter(off, request(SECRET, "203.0.113.7")).getRemoteAddr()).isEqualTo(PROXY);
        assertThat(new TrustedProxyClientAddressFilter(List.of()).enabled()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "", " ", "evil.example", "203.0.113.7:4711", "256.1.1.1", "203.0.113",
            "01.2.3.4", "fe80::1%eth0", "[2001:db8::1]", "2001:db8::g", "1.2.3.4;drop", "_hidden"})
    void anEntryThatIsNotAnIpLiteralKeepsTheTcpPeer(String forwardedFor) throws Exception {
        assertThat(filter(request(SECRET, forwardedFor + ", 198.51.100.20")).getRemoteAddr()).isEqualTo(PROXY);
    }

    @Test
    void aMissingForwardedForKeepsTheTcpPeer() throws Exception {
        assertThat(filter(request(SECRET, null)).getRemoteAddr()).isEqualTo(PROXY);
    }

    @Test
    void anIpv6ClientIsKeyedByItsSlash64Network() throws Exception {
        String first = filter(request(SECRET, "2001:db8:1:2:aaaa:bbbb:cccc:dddd")).getRemoteAddr();
        String sameNetwork = filter(request(SECRET, "2001:db8:1:2::42")).getRemoteAddr();
        String otherNetwork = filter(request(SECRET, "2001:db8:1:3::42")).getRemoteAddr();

        assertThat(first).isEqualTo("2001:db8:1:2:0:0:0:0/64").isEqualTo(sameNetwork);
        assertThat(otherNetwork).isEqualTo("2001:db8:1:3:0:0:0:0/64");
    }

    @Test
    void anIpv4MappedIpv6ClientIsItsIpv4Address() throws Exception {
        assertThat(filter(request(SECRET, "::ffff:203.0.113.7")).getRemoteAddr()).isEqualTo("203.0.113.7");
    }

    @Test
    void theSecretHeaderIsHiddenFromEverythingAfterTheFilter() throws Exception {
        HttpServletRequest seen = filter(request(SECRET, "203.0.113.7"));

        assertThat(seen.getHeader("X-Origin-Secret")).isNull();
        assertThat(seen.getHeader("x-origin-secret")).isNull();
        assertThat(Collections.list(seen.getHeaders("X-Origin-Secret"))).isEmpty();
        assertThat(Collections.list(seen.getHeaderNames())).doesNotContain("X-Origin-Secret")
                .contains("X-Forwarded-For");
    }

    @ParameterizedTest
    @ValueSource(strings = {"short", "\"" + SECRET + "\"", " " + SECRET, "'" + SECRET + "'"})
    void aWeakOrQuotedSecretRefusesToStartWithoutShowingIt(String secret) {
        assertThatIllegalStateException().isThrownBy(() -> new TrustedProxyClientAddressFilter(List.of(secret)))
                .withMessageContaining("APP_SECURITY_ORIGIN_SECRET")
                .withMessageNotContaining(SECRET);
    }

    // ------------------------------------------------------------------ helpers

    private static MockHttpServletRequest request(String secret, String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr(PROXY);
        request.setRemoteHost(PROXY);
        if (secret != null) {
            request.addHeader("X-Origin-Secret", secret);
        }
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }

    private HttpServletRequest filter(MockHttpServletRequest request) throws Exception {
        return filter(filter, request);
    }

    private static HttpServletRequest filter(TrustedProxyClientAddressFilter filter, MockHttpServletRequest request)
            throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return (HttpServletRequest) chain.getRequest();
    }
}
