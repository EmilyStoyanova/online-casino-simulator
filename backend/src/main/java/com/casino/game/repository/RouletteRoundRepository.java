package com.casino.game.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.casino.game.entity.RouletteRound;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/**
 * Database access to played roulette rounds ({@code roulette_rounds}, {@code roulette_bets}). Used only by
 * the {@code game} services.
 *
 * <p>Insert and read only: there is no update or delete method, matching the append-only triggers.
 */
public interface RouletteRoundRepository extends Repository<RouletteRound, UUID> {

    /**
     * Inserts a new round together with its bets (cascade) and flushes, so a database rule fails inside the
     * caller's transaction (W4-06). The round is new by construction ({@code Persistable}), so this is a
     * plain insert, never a merge.
     */
    RouletteRound saveAndFlush(RouletteRound round);

    /**
     * The round of a player's request, with its bets in request order, for idempotent replays
     * ({@code uq_roulette_rounds_request}). W4-06 calls it while holding the player's wallet lock.
     */
    @EntityGraph(attributePaths = "bets")
    Optional<RouletteRound> findByUserIdAndRequestId(UUID userId, UUID requestId);

    /**
     * First page of a player's round history, newest first (W6-1). The order key is the round's stake
     * entry: ledger ids grow in the order in which one player's rounds were played (V10,
     * {@code ix_roulette_rounds_user_id_stake_transaction_id}). The bets are loaded lazily in one batch
     * for the whole page ({@code @BatchSize} on {@link RouletteRound#getBets()}).
     */
    List<RouletteRound> findByUserIdOrderByStakeTransactionIdDesc(UUID userId, Limit limit);

    /** Next page: rounds played before the one with the stake entry {@code beforeStakeId} (keyset pagination). */
    List<RouletteRound> findByUserIdAndStakeTransactionIdLessThanOrderByStakeTransactionIdDesc(
            UUID userId, long beforeStakeId, Limit limit);
}
