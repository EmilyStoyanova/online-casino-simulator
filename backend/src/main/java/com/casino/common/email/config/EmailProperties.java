package com.casino.common.email.config;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * How transactional emails are delivered ({@code app.email.*}).
 *
 * @param provider {@code file} (default: local development) or {@code brevo} (profile {@code render});
 *                 from {@code APP_EMAIL_PROVIDER}
 * @param brevo    Brevo REST API settings; required with {@code provider=brevo}
 * @param file     settings of the local file sender
 */
@ConfigurationProperties(prefix = "app.email")
@Validated
public record EmailProperties(@NotNull Provider provider,
                              @DefaultValue @NotNull @Valid Brevo brevo,
                              @DefaultValue @NotNull @Valid File file) {

    public enum Provider {
        /** Brevo's transactional email REST API. */
        BREVO,
        /** Files in a local directory instead of emails; refused on a public deployment. */
        FILE
    }

    /**
     * @param apiKey         restricted API key ({@code BREVO_API_KEY}); never logged
     * @param senderEmail    verified sender address ({@code BREVO_SENDER_EMAIL})
     * @param senderName     sender name ({@code BREVO_SENDER_NAME})
     * @param baseUrl        API base URL; https only
     * @param connectTimeout TCP connect timeout
     * @param readTimeout    response timeout; together with the connect timeout the longest a send can take
     */
    public record Brevo(String apiKey,
                        String senderEmail,
                        String senderName,
                        @DefaultValue("https://api.brevo.com/v3") @NotNull URI baseUrl,
                        @DefaultValue("5s") @NotNull @DurationMin(millis = 100) @DurationMax(seconds = 10) Duration connectTimeout,
                        @DefaultValue("10s") @NotNull @DurationMin(millis = 100) @DurationMax(seconds = 15) Duration readTimeout) {

        /** Never shows the key. */
        @Override
        public String toString() {
            return "Brevo[apiKey=" + (apiKey == null || apiKey.isBlank() ? "<none>" : "<redacted>")
                    + ", senderEmail=" + (senderEmail == null || senderEmail.isBlank() ? "<none>" : "<set>")
                    + ", senderName=" + senderName + ", baseUrl=" + baseUrl
                    + ", connectTimeout=" + connectTimeout + ", readTimeout=" + readTimeout + "]";
        }
    }

    /**
     * @param directory where the email files are written ({@code APP_EMAIL_FILE_DIR}); outside the repository
     * @param retention how long the files are kept (a link's lifetime)
     */
    public record File(@NotNull Path directory,
                       @DefaultValue("24h") @NotNull @DurationMin(minutes = 1) Duration retention) {
    }
}
