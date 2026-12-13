package com.casino.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;

import com.casino.auth.config.VerificationProperties;
import com.casino.auth.dto.EmailLanguage;
import com.casino.common.email.service.EmailMessage;
import org.junit.jupiter.api.Test;

class VerificationEmailsTest {

    private static final String LINK = "https://casino.test/complete-registration#token=" + "A".repeat(43);
    private final VerificationEmails emails = new VerificationEmails(new VerificationProperties(URI.create("https://casino.test"),
            Duration.ofHours(24), 10, new VerificationProperties.Outbox(Duration.ofSeconds(5), Duration.ofMinutes(2),
            Duration.ofSeconds(30), 8, 20, Duration.ofDays(1), Duration.ofDays(7), Duration.ofDays(7))));

    @Test
    void theRegistrationLinkEmailExistsInEnglishAndBulgarianWithATextAlternative() {
        EmailMessage en = emails.registrationLink("alice@example.com", EmailLanguage.en, LINK);
        EmailMessage bg = emails.registrationLink("alice@example.com", EmailLanguage.bg, LINK);

        assertThat(en.subject()).isEqualTo("Complete your registration");
        assertThat(bg.subject()).isEqualTo("Завършете регистрацията си");
        assertThat(en.tag()).isEqualTo("registration-link");
        for (EmailMessage message : new EmailMessage[] {en, bg}) {
            assertThat(message.to()).isEqualTo("alice@example.com");
            assertThat(message.textContent()).contains(LINK, "24");
            assertThat(message.htmlContent()).contains("#e5b85c", "#12162e", "lang=\"" + (message == en ? "en" : "bg") + "\"");
            // The link is plain text only, never a hyperlink: Brevo's click tracking rewrites hyperlinks only.
            assertThat(message.htmlContent()).containsPattern("<p [^>]*>" + java.util.regex.Pattern.quote(LINK) + "</p>");
            // No images, tracking pixels or external resources.
            assertThat(message.htmlContent()).doesNotContain("<img", "src=", "<script", "{{");
            assertThat(message.htmlContent()).doesNotContain("<a ", "href=");
        }
        assertThat(bg.htmlContent()).contains("Завършете създаването на профила си");
    }

    @Test
    void theVerificationAndNoticeEmailsAddressTheAccountByItsEscapedDisplayName() {
        EmailMessage verification = emails.verificationLink("a@example.com", EmailLanguage.en, "<b>Eve & Co</b>",
                "https://casino.test/verify-email#token=" + "B".repeat(43));
        EmailMessage notice = emails.accountExists("a@example.com", EmailLanguage.bg, "Ива", "https://casino.test/login");

        assertThat(verification.htmlContent()).contains("&lt;b&gt;Eve &amp; Co&lt;/b&gt;").doesNotContain("<b>Eve");
        assertThat(verification.textContent()).contains("Hello <b>Eve & Co</b>", "current password");
        assertThat(notice.subject()).isEqualTo("Вече имате профил");
        assertThat(notice.textContent()).contains("Здравейте, Ива!", "https://casino.test/login").doesNotContain("#token=");
    }

    @Test
    void toStringNeverShowsTheLinkOrTheRecipient() {
        EmailMessage message = emails.registrationLink("alice@example.com", EmailLanguage.en, LINK);
        assertThat(message.toString()).doesNotContain(LINK, "alice").isEqualTo("EmailMessage[tag=registration-link]");
    }
}
