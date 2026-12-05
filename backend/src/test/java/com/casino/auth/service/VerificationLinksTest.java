package com.casino.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.net.URI;
import java.time.Duration;

import com.casino.auth.config.SecurityProperties;
import com.casino.auth.config.VerificationProperties;
import org.junit.jupiter.api.Test;

class VerificationLinksTest {

    private static final String TOKEN = "A".repeat(43);

    @Test
    void linksPutTheTokenInTheFragmentOfTheFrontendOrigin() {
        VerificationLinks links = links("http://localhost:5173", false);

        assertThat(links.completeRegistration(TOKEN)).isEqualTo("http://localhost:5173/complete-registration#token=" + TOKEN);
        assertThat(links.verifyEmail(TOKEN)).isEqualTo("http://localhost:5173/verify-email#token=" + TOKEN);
        assertThat(links.login()).isEqualTo("http://localhost:5173/login");
        assertThat(links("https://casino.example/", true).login()).isEqualTo("https://casino.example/login");
    }

    @Test
    void onlyAnHttpOriginWithoutPathQueryOrFragmentIsAccepted() {
        for (String invalid : new String[] {"ftp://casino.example", "casino.example", "https://casino.example/app",
                "https://casino.example?x=1", "https://casino.example#x", "https://user@casino.example", "javascript:alert(1)"}) {
            assertThatIllegalStateException().as(invalid).isThrownBy(() -> links(invalid, false))
                    .withMessageStartingWith("APP_PUBLIC_BASE_URL");
        }
    }

    @Test
    void aPublicDeploymentRequiresHttps() {
        assertThatIllegalStateException().isThrownBy(() -> links("http://casino.example", true))
                .withMessageContaining("https");
    }

    private static VerificationLinks links(String base, boolean httpsOnly) {
        VerificationProperties properties = new VerificationProperties(URI.create(base), Duration.ofHours(24), 10,
                new VerificationProperties.Outbox(Duration.ofSeconds(5), Duration.ofMinutes(2), Duration.ofSeconds(30), 8, 20,
                        Duration.ofDays(1), Duration.ofDays(7), Duration.ofDays(7)));
        return new VerificationLinks(properties, new SecurityProperties(12, new SecurityProperties.Session(Duration.ofHours(12)),
                httpsOnly));
    }
}
