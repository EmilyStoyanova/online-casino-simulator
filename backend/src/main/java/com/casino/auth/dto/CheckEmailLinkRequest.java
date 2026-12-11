package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Body of {@code POST /api/v1/auth/registration/check} and {@code POST /api/v1/auth/email-verification/check}.
 * Contract: {@code EmailLinkCheckRequest}. The token travels only in the body, never in a URL.
 */
@Schema(name = "EmailLinkCheckRequest")
public record CheckEmailLinkRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        @Pattern(regexp = VerificationTokenFormat.PATTERN, message = "must be a link token")
        String token) {

    /** Never shows the token. */
    @Override
    public String toString() {
        return "CheckEmailLinkRequest[]";
    }
}
