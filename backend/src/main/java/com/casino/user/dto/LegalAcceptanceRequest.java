package com.casino.user.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/v1/users/me/legal-acceptance}: the signed-in player accepts the current Terms of
 * Use and acknowledges the current Privacy Policy. Two separate, explicit confirmations; both must be
 * {@code true}. Contract: {@code LegalAcceptanceRequest}.
 */
@Schema(name = "LegalAcceptanceRequest")
public record LegalAcceptanceRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must be true")
        @AssertTrue(message = "must be true")
        Boolean termsAccepted,

        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must be true")
        @AssertTrue(message = "must be true")
        Boolean privacyAcknowledged) {
}
