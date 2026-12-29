package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.List;

import com.casino.game.model.BlackjackHistoryPage;
import io.swagger.v3.oas.annotations.media.Schema;

/** One page of the player's settled rounds, newest first (contract schema {@code BlackjackRoundPage}). */
@Schema(name = "BlackjackRoundPage")
public record BlackjackRoundPage(
        @Schema(requiredMode = REQUIRED) List<BlackjackRoundResponse> items,
        @Schema(requiredMode = REQUIRED, nullable = true) String nextCursor) {

    public BlackjackRoundPage {
        items = List.copyOf(items);
    }

    public static BlackjackRoundPage from(BlackjackHistoryPage page) {
        return new BlackjackRoundPage(page.rounds().stream().map(BlackjackRoundResponse::from).toList(), page.nextCursor());
    }
}
