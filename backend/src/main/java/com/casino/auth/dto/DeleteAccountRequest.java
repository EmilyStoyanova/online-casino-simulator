package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/v1/users/me/deletion}: the player's current password and an explicit
 * confirmation that the account is to be deleted. Contract: {@code DeleteAccountRequest}.
 */
@Schema(name = "DeleteAccountRequest")
public record DeleteAccountRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        String password,

        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must be true")
        @AssertTrue(message = "must be true")
        Boolean confirmed) {

    /** Never shows the password. */
    @Override
    public String toString() {
        return "DeleteAccountRequest[confirmed=" + confirmed + "]";
    }
}
