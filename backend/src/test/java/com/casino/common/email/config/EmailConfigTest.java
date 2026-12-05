package com.casino.common.email.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;

import com.casino.common.email.service.BrevoEmailSender;
import com.casino.common.email.service.EmailSender;
import com.casino.common.email.service.FileEmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Provider selection and fail-fast configuration, without a network: no email is sent here. */
class EmailConfigTest {

    private static final String FAKE_KEY = "xkeysib-test-placeholder-not-a-real-key";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(EmailConfig.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withPropertyValues("app.email.file.directory=" + System.getProperty("java.io.tmpdir") + "/casino-email-config-test");

    @Test
    void theFileProviderIsTheLocalDefault() {
        runner.withPropertyValues("app.email.provider=file")
                .run(context -> assertThat(context).hasSingleBean(EmailSender.class).getBean(EmailSender.class)
                        .isInstanceOf(FileEmailSender.class));
    }

    @Test
    void theFileProviderIsRefusedOnAPublicDeployment() {
        runner.withPropertyValues("app.email.provider=file", "app.security.https-only=true")
                .run(context -> assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("local development only"));
        runner.withPropertyValues("app.email.provider=file").withInitializer(context -> context.getEnvironment().setActiveProfiles("render"))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void brevoNeedsItsSettingsAndNamesTheMissingOneWithoutAnyValue() {
        runner.withPropertyValues("app.email.provider=brevo", "app.email.brevo.sender-email=s@example.com",
                        "app.email.brevo.sender-name=Casino")
                .run(context -> assertThat(context).hasFailed().getFailure().rootCause().hasMessage("APP_EMAIL_PROVIDER=brevo requires BREVO_API_KEY"));
        runner.withPropertyValues("app.email.provider=brevo", "app.email.brevo.api-key=" + FAKE_KEY, "app.email.brevo.sender-name=Casino")
                .run(context -> assertThat(context).hasFailed().getFailure().rootCause()
                        .hasMessage("APP_EMAIL_PROVIDER=brevo requires BREVO_SENDER_EMAIL").message().doesNotContain(FAKE_KEY));
        // A value from .env keeps its quotes (it is imported as a properties file).
        org.assertj.core.api.Assertions.assertThatIllegalStateException()
                .isThrownBy(() -> EmailConfig.require("\"" + FAKE_KEY + "\"", "BREVO_API_KEY"))
                .withMessage("BREVO_API_KEY is enclosed in quotes; remove them");
        runner.withPropertyValues("app.email.provider=brevo", "app.email.brevo.api-key=" + FAKE_KEY,
                        "app.email.brevo.sender-email=s@example.com", "app.email.brevo.sender-name=Casino",
                        "app.email.brevo.base-url=http://api.brevo.com/v3")
                .run(context -> assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("https"));
    }

    @Test
    void brevoIsCreatedWithCompleteSettingsButSendsNothingAtStartUp() {
        runner.withPropertyValues("app.email.provider=brevo", "app.email.brevo.api-key=" + FAKE_KEY,
                        "app.email.brevo.sender-email=s@example.com", "app.email.brevo.sender-name=Casino")
                .run(context -> assertThat(context).hasSingleBean(EmailSender.class).getBean(EmailSender.class)
                        .isInstanceOf(BrevoEmailSender.class));
    }

    @Test
    void anExistingSenderTakesPrecedence() {
        EmailSender recorder = message -> null;
        runner.withPropertyValues("app.email.provider=brevo", "app.email.brevo.api-key=" + FAKE_KEY,
                        "app.email.brevo.sender-email=s@example.com", "app.email.brevo.sender-name=Casino")
                .withBean("recordingEmailSender", EmailSender.class, () -> recorder)
                .run(context -> assertThat(context.getBean(EmailSender.class)).isSameAs(recorder));
    }

    @Test
    void propertiesNeverShowTheKey() {
        EmailProperties.Brevo brevo = new EmailProperties.Brevo(FAKE_KEY, "s@example.com", "Casino",
                java.net.URI.create("https://api.brevo.com/v3"), java.time.Duration.ofSeconds(5), java.time.Duration.ofSeconds(10));
        assertThat(brevo.toString()).doesNotContain(FAKE_KEY, "s@example.com").contains("apiKey=<redacted>");
    }
}
