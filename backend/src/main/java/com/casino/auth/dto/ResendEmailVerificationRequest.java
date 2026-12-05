package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/email-verification/resend}. Contract: {@code ResendEmailVerificationRequest}. */
@Schema(name = "ResendEmailVerificationRequest")
public record ResendEmailVerificationRequest(
        @Schema(requiredMode = REQUIRED, format = "email")
        @NotBlank(message = "must not be blank")
        @Size(max = 254, message = "must be at most 254 characters long")
        @Email(regexp = "\\p{ASCII}*", message = "must be a valid email address")
        String email,

        EmailLanguage language) {

    public ResendEmailVerificationRequest {
        email = email == null ? null : email.strip();
    }
}
