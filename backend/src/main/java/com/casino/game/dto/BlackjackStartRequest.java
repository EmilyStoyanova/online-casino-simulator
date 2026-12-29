package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.casino.game.service.BlackjackService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

/** Body of {@code POST /api/v1/games/blackjack/rounds}: the bet only, a strict JSON integer ({@link StrictJson}). */
@Schema(name = "BlackjackStartRequest")
public record BlackjackStartRequest(
        @Schema(requiredMode = REQUIRED, multipleOf = BlackjackService.BET_STEP)
        @NotNull(message = "must not be null")
        @Min(BlackjackService.MIN_BET)
        @Max(BlackjackService.MAX_BET)
        @BetStep
        @JsonDeserialize(using = StrictJson.RequiredLong.class)
        Long bet) {
}
