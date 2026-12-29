package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;

/** The player's open round, or {@code null} (contract schema {@code BlackjackActiveRound}). */
@Schema(name = "BlackjackActiveRound")
public record BlackjackActiveRound(@Schema(requiredMode = REQUIRED) BlackjackRoundResponse round) {
}
