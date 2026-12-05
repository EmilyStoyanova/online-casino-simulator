package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Body of {@code POST /api/v1/auth/email-verification/confirm}. Contract: {@code ConfirmEmailVerificationRequest}. */
@Schema(name = "ConfirmEmailVerificationRequest")
public record ConfirmEmailVerificationRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        @Pattern(regexp = VerificationTokenFormat.PATTERN, message = "must be a link token")
        String token,

        @Schema(requiredMode = REQUIRED)
        @NotEmpty(message = "must not be empty")
        String password) {

    /** Never shows the token or the password. */
    @Override
    public String toString() {
        return "ConfirmEmailVerificationRequest[]";
    }
}
