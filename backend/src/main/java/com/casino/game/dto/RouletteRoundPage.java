package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.List;

import com.casino.game.model.RoundHistoryPage;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One page of the player's roulette rounds, newest first (contract schema {@code RouletteRoundPage},
 * {@code GET /api/v1/games/roulette/history}). Every item is the stored round as the spin returned it.
 *
 * @param items      at most {@code limit} rounds, newest first; empty when the player has not played yet
 * @param nextCursor opaque cursor of the next (older) page; always present, {@code null} on the last page
 */
@Schema(name = "RouletteRoundPage")
public record RouletteRoundPage(
        @Schema(requiredMode = REQUIRED) List<RouletteSpinResult> items,
        @Schema(requiredMode = REQUIRED, nullable = true) String nextCursor) {

    public RouletteRoundPage {
        items = List.copyOf(items);
    }

    public static RouletteRoundPage from(RoundHistoryPage page) {
        return new RouletteRoundPage(page.rounds().stream().map(RouletteSpinResult::from).toList(), page.nextCursor());
    }
}
