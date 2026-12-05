package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/register}: the start of a registration, the email address only.
 * Properties not listed here (e.g. {@code password} or {@code role}) are ignored. Contract:
 * {@code RegisterRequest} in {@code openapi.yaml}. The email is trimmed here, so validation checks the
 * value that is used.
 */
@Schema(name = "RegisterRequest")
public record RegisterRequest(
        @Schema(requiredMode = REQUIRED, format = "email")
        @NotBlank(message = "must not be blank")
        @Size(max = 254, message = "must be at most 254 characters long")
        // ASCII only: Java and PostgreSQL lower-case some other characters differently.
        @Email(regexp = "\\p{ASCII}*", message = "must be a valid email address")
        String email,

        EmailLanguage language) {

    public RegisterRequest {
        email = email == null ? null : email.strip();
    }
}
