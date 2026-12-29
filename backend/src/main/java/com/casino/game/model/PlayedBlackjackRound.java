package com.casino.game.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A stored round with its state, mapped to the contract's {@code BlackjackRound} by the controller.
 *
 * @param balance   wallet balance right after the round's latest ledger entry
 * @param settledAt {@code null} while the round is open
 */
public record PlayedBlackjackRound(UUID roundId, BlackjackRound round, long balance, Instant createdAt, Instant settledAt) {
}
