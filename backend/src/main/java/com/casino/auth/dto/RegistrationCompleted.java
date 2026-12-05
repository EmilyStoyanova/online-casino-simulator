package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Response of {@code POST /api/v1/auth/registration/complete}.
 *
 * @param email the verified address of the new account, for the sign-in form
 */
@Schema(name = "RegistrationCompleted")
public record RegistrationCompleted(@Schema(requiredMode = REQUIRED, format = "email") String email) {
}
