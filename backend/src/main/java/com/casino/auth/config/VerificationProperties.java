package com.casino.auth.config;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Email verification ({@code app.email-verification.*}).
 *
 * @param publicBaseUrl   origin of the frontend that the emailed links open ({@code APP_PUBLIC_BASE_URL}),
 *                        e.g. {@code http://localhost:5173}; checked by {@code VerificationLinks}
 * @param tokenTtl        lifetime of a link (24 h)
 * @param maxActiveTokens most unused, unexpired links of one address and purpose; when reached, no new
 *                        link is issued until one expires (existing links are never evicted)
 * @param outbox          the email outbox worker
 */
@ConfigurationProperties(prefix = "app.email-verification")
@Validated
public record VerificationProperties(@NotNull URI publicBaseUrl,
                                     @DefaultValue("24h") @NotNull @DurationMin(minutes = 5) @DurationMax(days = 7) Duration tokenTtl,
                                     @DefaultValue("10") @Min(1) @Max(100) int maxActiveTokens,
                                     @DefaultValue @NotNull @Valid Outbox outbox) {

    /**
     * @param pollInterval       how often the worker looks for due emails (also its initial delay)
     * @param lease              how long a claimed email belongs to one worker
     * @param minimumLeaseToSend the lease that must remain before the provider is called; longer than the
     *                           provider's connect and read timeouts together, so a send always ends
     *                           within the lease
     * @param maxAttempts        delivery attempts per email; then it is given up ({@code FAILED})
     * @param batchSize          most emails per run, each claimed separately
     * @param completedRetention how long sent or skipped rows (which hold addresses) are kept
     * @param failedRetention    how long failed rows are kept
     * @param tokenRetention     how long expired link hashes are kept (an expired link stays recognisable)
     */
    public record Outbox(@DefaultValue("5s") @NotNull @DurationMin(millis = 100) Duration pollInterval,
                         @DefaultValue("2m") @NotNull @DurationMin(seconds = 30) Duration lease,
                         @DefaultValue("30s") @NotNull @DurationMin(seconds = 20) Duration minimumLeaseToSend,
                         @DefaultValue("8") @Min(1) @Max(20) int maxAttempts,
                         @DefaultValue("20") @Min(1) @Max(100) int batchSize,
                         @DefaultValue("1d") @NotNull Duration completedRetention,
                         @DefaultValue("7d") @NotNull Duration failedRetention,
                         @DefaultValue("7d") @NotNull Duration tokenRetention) {
    }
}
