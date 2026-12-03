package com.casino.game.model;

import java.util.List;

/**
 * One page of a player's round history (W6-1), mapped to the contract's {@code RouletteRoundPage} by the
 * controller.
 *
 * @param rounds     at most {@code limit} stored rounds, newest first; empty when the player has not played
 * @param nextCursor opaque cursor of the next (older) page, or {@code null} on the last page
 */
public record RoundHistoryPage(List<PlayedRound> rounds, String nextCursor) {

    public RoundHistoryPage {
        rounds = List.copyOf(rounds);
    }
}
