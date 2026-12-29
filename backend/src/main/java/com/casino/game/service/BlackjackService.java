package com.casino.game.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.casino.game.entity.StoredBlackjackRound;
import com.casino.game.exception.BlackjackActionNotAllowedException;
import com.casino.game.exception.BlackjackRoundActiveException;
import com.casino.game.exception.BlackjackRoundChangedException;
import com.casino.game.exception.BlackjackRoundNotFoundException;
import com.casino.game.model.BlackjackAction;
import com.casino.game.model.BlackjackHistoryPage;
import com.casino.game.model.BlackjackRound;
import com.casino.game.model.BlackjackRoundStatus;
import com.casino.game.model.PlayedBlackjackRound;
import com.casino.game.repository.BlackjackRoundRepository;
import com.casino.wallet.dto.WalletOperation;
import com.casino.wallet.dto.WalletOperationResult;
import com.casino.wallet.dto.WalletTransactionType;
import com.casino.wallet.exception.IdempotencyKeyReusedException;
import com.casino.wallet.service.WalletService;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plays blackjack rounds that last several requests ({@code docs/plans/blackjack.md} §4.3, ADR-0010). The only
 * writer of rounds.
 *
 * <p>{@link #start} and {@link #play} each run in one transaction that locks the player's wallet
 * <b>first</b> and reads the round after that. All requests of one player are therefore processed one after
 * the other and see the latest state; round, ledger entries and balance commit together or not at all.
 * Repeating a request changes nothing: a start is recognised by its request id, an action by its step.
 */
@Service
public class BlackjackService {

    /** Bet limits (contract {@code BlackjackStartRequest.bet}); the step keeps 3:2 a whole number. */
    public static final long MIN_BET = 10;
    public static final long MAX_BET = 500;
    public static final long BET_STEP = 10;

    /** Largest page of the round history (contract {@code limit.maximum}). */
    public static final int MAX_PAGE_SIZE = 100;

    private final WalletService walletService;
    private final BlackjackRoundRepository rounds;
    private final CardShuffler shuffler;
    private final Clock clock;

    public BlackjackService(WalletService walletService, BlackjackRoundRepository rounds, CardShuffler shuffler, Clock clock) {
        this.walletService = walletService;
        this.rounds = rounds;
        this.shuffler = shuffler;
        this.clock = clock;
    }

    /**
     * Debits the bet and deals a round, or returns the current state of the round that an earlier request with
     * the same id and bet started.
     *
     * @param requestId the client's {@code Idempotency-Key}
     * @throws IdempotencyKeyReusedException if the request id belongs to a round with another bet
     * @throws BlackjackRoundActiveException if another round is open
     * @throws com.casino.wallet.exception.InsufficientFundsException if the bet exceeds the balance
     */
    @Transactional
    public PlayedBlackjackRound start(UUID userId, UUID requestId, long bet) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(requestId, "requestId");
        if (bet < MIN_BET || bet > MAX_BET || bet % BET_STEP != 0) {
            throw new IllegalArgumentException("Not a valid bet");
        }

        walletService.lockWallet(userId);

        Optional<StoredBlackjackRound> earlier = rounds.findByUserIdAndRequestId(userId, requestId);
        if (earlier.isPresent()) {
            if (earlier.get().getBet() != bet) {
                throw new IdempotencyKeyReusedException();
            }
            return played(earlier.get());
        }
        if (rounds.findByUserIdAndStatus(userId, BlackjackRoundStatus.PLAYER_TURN).isPresent()) {
            throw new BlackjackRoundActiveException();
        }

        UUID roundId = UUID.randomUUID();
        WalletOperationResult stake = debit(userId, roundId, "stake", bet);
        BlackjackRound round = BlackjackRound.deal(bet, shuffler.shuffledShoe());
        WalletOperationResult payout = payOut(userId, roundId, round);

        return played(rounds.saveAndFlush(new StoredBlackjackRound(roundId, userId, requestId, round,
                latest(stake, payout).balanceAfter(), stake.transactionId(), entryId(payout), clock.instant())));
    }

    /**
     * Plays one action, and settles the round when it ends the player's turn.
     *
     * @param step the step of the round for which the player chose the action
     * @throws BlackjackRoundNotFoundException    if the player has no such round
     * @throws BlackjackRoundChangedException     if the round is at another step, unless the same action was
     *                                            already played at {@code step} (then the current round is returned)
     * @throws BlackjackActionNotAllowedException if the rules do not allow the action now
     * @throws com.casino.wallet.exception.InsufficientFundsException if a double down exceeds the balance
     */
    @Transactional
    public PlayedBlackjackRound play(UUID userId, UUID roundId, BlackjackAction action, int step) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(action, "action");

        walletService.lockWallet(userId);

        StoredBlackjackRound stored = rounds.findByIdAndUserId(roundId, userId).orElseThrow(BlackjackRoundNotFoundException::new);
        BlackjackRound round = stored.toRound();
        if (step >= 0 && step < round.step() && round.actions().get(step) == action) {
            return played(stored);
        }
        if (step != round.step()) {
            throw new BlackjackRoundChangedException();
        }
        if (!round.allowedActions().contains(action)) {
            throw new BlackjackActionNotAllowedException();
        }

        WalletOperationResult added = action == BlackjackAction.DOUBLE_DOWN ? debit(userId, roundId, "double", round.bet()) : null;
        BlackjackRound next = round.play(action);
        WalletOperationResult payout = payOut(userId, roundId, next);
        WalletOperationResult latest = latest(added, payout);

        stored.advance(next, latest == null ? stored.getBalanceAfter() : latest.balanceAfter(), entryId(added), entryId(payout),
                clock.instant());
        return played(rounds.saveAndFlush(stored));
    }

    /** The player's open round, if there is one. */
    @Transactional(readOnly = true)
    public Optional<PlayedBlackjackRound> activeRound(UUID userId) {
        return rounds.findByUserIdAndStatus(userId, BlackjackRoundStatus.PLAYER_TURN).map(BlackjackService::played);
    }

    /**
     * One round of the player, open or settled.
     *
     * @throws BlackjackRoundNotFoundException if the player has no such round
     */
    @Transactional(readOnly = true)
    public PlayedBlackjackRound round(UUID userId, UUID roundId) {
        return rounds.findByIdAndUserId(roundId, userId).map(BlackjackService::played).orElseThrow(BlackjackRoundNotFoundException::new);
    }

    /**
     * One page of the player's settled rounds, newest first; pages work like {@link RouletteService#listRounds}.
     *
     * @throws com.casino.wallet.exception.InvalidCursorException if the cursor is not well formed
     */
    @Transactional(readOnly = true)
    public BlackjackHistoryPage listRounds(UUID userId, String cursor, int limit) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("The page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        // One more than the page: it tells whether an older page exists.
        Limit fetch = Limit.of(limit + 1);
        List<StoredBlackjackRound> found = cursor == null
                ? rounds.findByUserIdAndStatusOrderByStakeTransactionIdDesc(userId, BlackjackRoundStatus.SETTLED, fetch)
                : rounds.findByUserIdAndStatusAndStakeTransactionIdLessThanOrderByStakeTransactionIdDesc(
                        userId, BlackjackRoundStatus.SETTLED, RoundCursor.decode(cursor), fetch);
        List<StoredBlackjackRound> page = found.subList(0, Math.min(limit, found.size()));
        String nextCursor = found.size() > limit ? RoundCursor.after(page.getLast().getStakeTransactionId()) : null;
        return new BlackjackHistoryPage(page.stream().map(BlackjackService::played).toList(), nextCursor);
    }

    private WalletOperationResult debit(UUID userId, UUID roundId, String part, long amount) {
        return requireNewEntry(walletService.debit(userId, operation(WalletTransactionType.BLACKJACK_STAKE, roundId, part, amount)));
    }

    /** Credits the payout of a settled round; {@code null} if the round is open or returns nothing. */
    private WalletOperationResult payOut(UUID userId, UUID roundId, BlackjackRound round) {
        if (!round.isSettled() || round.totalPayout() == 0) {
            return null;
        }
        return requireNewEntry(walletService.credit(userId,
                operation(WalletTransactionType.BLACKJACK_PAYOUT, roundId, "payout", round.totalPayout())));
    }

    private static WalletOperation operation(WalletTransactionType type, UUID roundId, String part, long amount) {
        return new WalletOperation(type, amount, "blackjack-round:" + roundId + ":" + part, roundId.toString());
    }

    /** A replayed entry would mean that this step was already paid: fails the whole transaction instead. */
    private static WalletOperationResult requireNewEntry(WalletOperationResult result) {
        if (result.replayed()) {
            throw new IllegalStateException("The ledger entry of a new blackjack step already existed");
        }
        return result;
    }

    private static WalletOperationResult latest(WalletOperationResult earlier, WalletOperationResult later) {
        return later == null ? earlier : later;
    }

    private static Long entryId(WalletOperationResult result) {
        return result == null ? null : result.transactionId();
    }

    private static PlayedBlackjackRound played(StoredBlackjackRound stored) {
        return new PlayedBlackjackRound(stored.getId(), stored.toRound(), stored.getBalanceAfter(), stored.getCreatedAt(),
                stored.getSettledAt());
    }
}
