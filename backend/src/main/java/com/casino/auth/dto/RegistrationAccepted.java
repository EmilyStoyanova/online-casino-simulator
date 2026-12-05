package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Response of {@code POST /api/v1/auth/register}: the same for every address.
 *
 * @param email the address as normalised by the server
 */
@Schema(name = "RegistrationAccepted")
public record RegistrationAccepted(@Schema(requiredMode = REQUIRED, format = "email") String email) {
}
