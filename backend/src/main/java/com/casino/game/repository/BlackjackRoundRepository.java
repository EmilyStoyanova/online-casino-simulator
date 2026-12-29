package com.casino.game.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.casino.game.entity.StoredBlackjackRound;
import com.casino.game.model.BlackjackRoundStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.Repository;

/**
 * Database access to blackjack rounds ({@code blackjack_rounds}). Used only by the {@code game} services.
 * Every query selects by player, so a round of another player is never found.
 */
public interface BlackjackRoundRepository extends Repository<StoredBlackjackRound, UUID> {

    /** Inserts a new round or updates a loaded one, and flushes, so a database rule fails in the caller's transaction. */
    StoredBlackjackRound saveAndFlush(StoredBlackjackRound round);

    Optional<StoredBlackjackRound> findByIdAndUserId(UUID id, UUID userId);

    /** The round of an earlier start with the same {@code Idempotency-Key}. */
    Optional<StoredBlackjackRound> findByUserIdAndRequestId(UUID userId, UUID requestId);

    /** For {@code PLAYER_TURN} at most one round ({@code uq_blackjack_rounds_open}). */
    Optional<StoredBlackjackRound> findByUserIdAndStatus(UUID userId, BlackjackRoundStatus status);

    /** First history page, newest first; ordered by the stake entry like the roulette history. */
    List<StoredBlackjackRound> findByUserIdAndStatusOrderByStakeTransactionIdDesc(
            UUID userId, BlackjackRoundStatus status, Limit limit);

    /** Next history page (keyset pagination). */
    List<StoredBlackjackRound> findByUserIdAndStatusAndStakeTransactionIdLessThanOrderByStakeTransactionIdDesc(
            UUID userId, BlackjackRoundStatus status, long beforeStakeId, Limit limit);
}
