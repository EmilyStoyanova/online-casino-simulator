package com.casino.game.model;

import java.util.List;

/**
 * One page of a player's settled blackjack rounds, newest first.
 *
 * @param nextCursor opaque cursor of the next (older) page, or {@code null} on the last page
 */
public record BlackjackHistoryPage(List<PlayedBlackjackRound> rounds, String nextCursor) {

    public BlackjackHistoryPage {
        rounds = List.copyOf(rounds);
    }
}
