package com.casino.user.config;

import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The current versions of the legal documents ({@code app.legal.*}). A player whose accepted Terms of Use
 * or acknowledged Privacy Policy version differs must accept again before using the protected features;
 * unchanged versions are never asked again. Each value must equal the {@code version} of the matching
 * document in the frontend ({@code features/legal}). An invalid value stops the start-up.
 *
 * @param termsVersion   version of the Terms of Use
 * @param privacyVersion version of the Privacy Policy
 */
@ConfigurationProperties(prefix = "app.legal")
@Validated
public record LegalProperties(@DefaultValue("2026-12-13") @Pattern(regexp = VERSION) String termsVersion,
                              @DefaultValue("2026-12-13") @Pattern(regexp = VERSION) String privacyVersion) {

    /** Letters, digits, dots and hyphens, at most 20 (the column size). */
    static final String VERSION = "[0-9A-Za-z.-]{1,20}";
}
