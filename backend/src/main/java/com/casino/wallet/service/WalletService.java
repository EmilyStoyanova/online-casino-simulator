package com.casino.wallet.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import com.casino.wallet.config.WalletProperties;
import com.casino.wallet.dto.WalletEntryType;
import com.casino.wallet.dto.WalletOperation;
import com.casino.wallet.dto.WalletOperationResult;
import com.casino.wallet.dto.WalletResponse;
import com.casino.wallet.dto.WalletTransactionPage;
import com.casino.wallet.dto.WalletTransactionResponse;
import com.casino.wallet.dto.WalletTransactionType;
import com.casino.wallet.entity.TransactionType;
import com.casino.wallet.entity.Wallet;
import com.casino.wallet.entity.WalletTransaction;
import com.casino.wallet.exception.BalanceLimitExceededException;
import com.casino.wallet.exception.BalanceRestoreLimitException;
import com.casino.wallet.exception.BalanceRestoreNotAvailableException;
import com.casino.wallet.exception.IdempotencyKeyReusedException;
import com.casino.wallet.exception.InsufficientFundsException;
import com.casino.wallet.exception.InvalidCursorException;
import com.casino.wallet.exception.WalletBusyException;
import com.casino.wallet.exception.WalletNotFoundException;
import com.casino.wallet.repository.WalletRepository;
import com.casino.wallet.repository.WalletTransactionRepository;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public API of the {@code wallet} module: balances and their changes (ADR-0003,
 * {@code docs/plans/week-03.md} §4, §7). Internal only: no HTTP operation credits or debits a wallet;
 * other modules call {@link #credit} and {@link #debit} (ArchUnit R13 limits who may).
 *
 * <p>Every change runs in one transaction (joining the caller's, so a game round can debit, credit and
 * store its round atomically) in this order:
 * <ol>
 *   <li>validate the operation itself (type and direction, amount, key, reference);</li>
 *   <li>lock the wallet row, waiting at most {@code app.wallet.lock-timeout};</li>
 *   <li>look up the idempotency key: the same operation again returns the original result, other
 *       values with the same key are rejected;</li>
 *   <li>check the business rules (insufficient funds, the 2^53 - 1 limit, overflow);</li>
 *   <li>append exactly one ledger entry and set the balance; both commit together.</li>
 * </ol>
 * The idempotency lookup happens after the lock, so concurrent duplicates are serialized by the lock
 * (the unique constraint stays as the last line of defence). A failed operation writes nothing.
 * Exceptions carry no amounts, balances, keys or ids of the operation.
 *
 * <p>The starting balance is the only {@code STARTING_BALANCE} entry of a wallet and is credited only
 * by {@link #openWallet}, never through {@link #credit}.
 */
@Service
public class WalletService {

    /** Same pattern as {@code ck_wallet_transactions_key}. */
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[a-z0-9][a-z0-9:._-]{0,99}$");
    private static final int MAX_REFERENCE_LENGTH = 100;
    /** Largest page of the transaction history (contract: {@code limit} maximum). */
    static final int MAX_PAGE_SIZE = 100;
    /** Idempotency key of the starting entry; the same in V7 for wallets of existing accounts. */
    static final String STARTING_BALANCE_KEY = "starting-balance";

    private final WalletRepository wallets;
    private final WalletTransactionRepository entries;
    private final WalletProperties properties;
    private final Clock clock;

    public WalletService(WalletRepository wallets, WalletTransactionRepository entries, WalletProperties properties,
                         Clock clock) {
        this.wallets = wallets;
        this.entries = entries;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Current balance of a user's wallet, without a lock (the last committed value).
     *
     * @throws WalletNotFoundException if the user has no wallet (a data error; nothing is created)
     */
    @Transactional(readOnly = true)
    public long getBalance(UUID userId) {
        return find(userId).getBalance();
    }

    /**
     * Total amount of the user's ledger entries of one type created at or after {@code since}, by the entries'
     * own timestamps (e.g. today's learning rewards for a daily limit). Joins the caller's transaction; a
     * caller that holds the wallet lock ({@link #lockWallet}) gets a sum no concurrent operation can change.
     *
     * @throws WalletNotFoundException if the user has no wallet
     */
    @Transactional(readOnly = true)
    public long sumOfEntriesSince(UUID userId, WalletTransactionType type, Instant since) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(since, "since");
        return entries.sumOfAmountsSince(find(userId).getId(), storedType(type), since);
    }

    /**
     * The user's wallet for {@code GET /api/v1/wallet}: the last committed balance and its change time,
     * read without a lock. A read never creates or changes a wallet.
     *
     * @throws WalletNotFoundException if the user has no wallet (a data error, answered with
     *                                 {@code 500 INTERNAL_ERROR}, AC-2.6)
     */
    @Transactional(readOnly = true)
    public WalletResponse getWallet(UUID userId) {
        Wallet wallet = find(userId);
        return new WalletResponse(wallet.getBalance(), wallet.getUpdatedAt(), restoreAvailable(wallet, startOfToday()));
    }

    /**
     * The free balance restore (V16; implementation plan v1.1, scenario S5): refills a low balance up to the
     * starting balance with one {@code BALANCE_RESTORE} entry, at most once per wallet and UTC day. No learning
     * or other activity is required. One transaction under the wallet row lock: concurrent requests are
     * serialized, and the ledger key {@code balance-restore:<date>} (unique per wallet) allows one entry a day.
     *
     * @throws BalanceRestoreLimitException        if the wallet was already restored today
     * @throws BalanceRestoreNotAvailableException if the balance is not below {@code app.wallet.restore-below}
     * @throws WalletBusyException                 if the wallet stayed locked longer than the lock timeout
     * @throws WalletNotFoundException             if the user has no wallet
     */
    @Transactional
    public void restoreBalance(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        Wallet wallet = lock(userId);
        Instant today = startOfToday();
        if (restoredSince(wallet, today)) {
            throw new BalanceRestoreLimitException(Duration.between(clock.instant(), today.plus(Duration.ofDays(1))));
        }
        if (!lowBalance(wallet)) {
            throw new BalanceRestoreNotAvailableException();
        }
        String key = "balance-restore:" + LocalDate.ofInstant(today, ZoneOffset.UTC);
        append(wallet, TransactionType.BALANCE_RESTORE, properties.startingBalance() - wallet.getBalance(), key, null);
    }

    private boolean restoreAvailable(Wallet wallet, Instant today) {
        return lowBalance(wallet) && !restoredSince(wallet, today);
    }

    /** Below the restore threshold and below the starting balance, so the restore always adds coins. */
    private boolean lowBalance(Wallet wallet) {
        return wallet.getBalance() < Math.min(properties.restoreBelow(), properties.startingBalance());
    }

    private boolean restoredSince(Wallet wallet, Instant since) {
        return entries.sumOfAmountsSince(wallet.getId(), TransactionType.BALANCE_RESTORE, since) > 0;
    }

    private Instant startOfToday() {
        return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /**
     * One page of the user's ledger for {@code GET /api/v1/wallet/transactions}, newest first (keyset
     * pagination by id, {@code docs/plans/week-03.md} §6.3). Entries of a wallet get increasing ids in
     * commit order, so following {@code nextCursor} never repeats or skips an entry, also when entries
     * are added in between. Read-only, without a lock.
     *
     * <p>Only the session's wallet is ever queried; a cursor is a position within it. Every stored type
     * is shown under its public value ({@link WalletEntryType}, exhaustive mapping); the database
     * accepts no other type ({@code ck_wallet_transactions_type}).
     *
     * @param cursor {@code nextCursor} of the previous page, or {@code null} for the first page
     * @param limit  page size, 1 to 100 (validated by the controller as well)
     * @throws InvalidCursorException  if the cursor is not one issued by this API (checked first)
     * @throws WalletNotFoundException if the user has no wallet (a data error, {@code 500})
     */
    @Transactional(readOnly = true)
    public WalletTransactionPage listTransactions(UUID userId, String cursor, int limit) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("The page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        Long before = cursor == null ? null : TransactionCursor.decode(cursor);
        UUID walletId = find(userId).getId();

        // One more than the page: it tells whether an older page exists.
        Limit fetch = Limit.of(limit + 1);
        List<WalletTransaction> found = before == null
                ? entries.findByWalletIdOrderByIdDesc(walletId, fetch)
                : entries.findByWalletIdAndIdLessThanOrderByIdDesc(walletId, before, fetch);
        List<WalletTransaction> page = found.subList(0, Math.min(limit, found.size()));
        String nextCursor = found.size() > limit ? TransactionCursor.after(page.getLast().getId()) : null;
        return new WalletTransactionPage(page.stream().map(WalletService::toResponse).toList(), nextCursor);
    }

    private static WalletTransactionResponse toResponse(WalletTransaction entry) {
        return new WalletTransactionResponse(entry.getId(), publicType(entry.getType()), entry.getAmount(), entry.getBalanceAfter(),
                entry.getCreatedAt());
    }

    /**
     * The public value of a stored type. Exhaustive without a {@code default}: a stored type added
     * without its public value (and contract value) does not compile, so nothing is ever shown under
     * another name or skipped.
     */
    static WalletEntryType publicType(TransactionType type) {
        return switch (type) {
            case STARTING_BALANCE -> WalletEntryType.STARTING_BALANCE;
            case ROULETTE_STAKE -> WalletEntryType.ROULETTE_STAKE;
            case ROULETTE_PAYOUT -> WalletEntryType.ROULETTE_PAYOUT;
            case LEARNING_REWARD -> WalletEntryType.LEARNING_REWARD;
            case BALANCE_RESTORE -> WalletEntryType.BALANCE_RESTORE;
            case BLACKJACK_STAKE -> WalletEntryType.BLACKJACK_STAKE;
            case BLACKJACK_PAYOUT -> WalletEntryType.BLACKJACK_PAYOUT;
        };
    }

    /** The stored type of a command type; exhaustive for the same reason as {@link #publicType}. */
    static TransactionType storedType(WalletTransactionType type) {
        return switch (type) {
            case STARTING_BALANCE -> TransactionType.STARTING_BALANCE;
            case ROULETTE_STAKE -> TransactionType.ROULETTE_STAKE;
            case ROULETTE_PAYOUT -> TransactionType.ROULETTE_PAYOUT;
            case LEARNING_REWARD -> TransactionType.LEARNING_REWARD;
            case BALANCE_RESTORE -> TransactionType.BALANCE_RESTORE;
            case BLACKJACK_STAKE -> TransactionType.BLACKJACK_STAKE;
            case BLACKJACK_PAYOUT -> TransactionType.BLACKJACK_PAYOUT;
        };
    }

    private Wallet find(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        return wallets.findByUserId(userId).orElseThrow(() -> new WalletNotFoundException(userId));
    }

    /**
     * Opens the wallet of a new player: creates it with balance 0 unless it exists, then credits
     * {@code app.wallet.starting-balance} as its first ledger entry ({@code STARTING_BALANCE}, key
     * {@code starting-balance}). Joins the caller's transaction (registration), so the account, the
     * wallet and the entry commit or roll back together.
     *
     * <p>Idempotent: if the wallet already has its starting entry, nothing changes and that entry is
     * returned with {@code replayed = true}, whatever the setting is now (its amount was fixed when the
     * wallet was opened). Only for players; the caller decides that (registration publishes
     * {@code UserRegistered} for players only).
     *
     * @return the starting entry and the balance after it
     * @throws BalanceLimitExceededException if an existing wallet without a starting entry cannot take it
     * @throws IdempotencyKeyReusedException if the key {@code starting-balance} belongs to another entry
     * @throws WalletBusyException           if the wallet stayed locked longer than the lock timeout
     */
    @Transactional
    public WalletOperationResult openWallet(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        wallets.insertIfAbsent(userId);
        Wallet wallet = lock(userId);

        Optional<WalletTransaction> earlier = entries.findByWalletIdAndIdempotencyKey(wallet.getId(), STARTING_BALANCE_KEY);
        if (earlier.isPresent()) {
            if (earlier.get().getType() != TransactionType.STARTING_BALANCE) {
                throw new IdempotencyKeyReusedException();
            }
            return new WalletOperationResult(earlier.get().getId(), earlier.get().getBalanceAfter(), true);
        }
        return append(wallet, TransactionType.STARTING_BALANCE, properties.startingBalance(), STARTING_BALANCE_KEY, null);
    }

    /**
     * Locks the user's wallet row for the rest of the caller's transaction, with the same row lock and
     * bounded wait as {@link #credit}/{@link #debit} ({@code app.wallet.lock-timeout}). A caller that must
     * look something up before it changes the balance (W4-06: a roulette round's idempotency lookup) takes
     * the lock first, so concurrent requests of the same player are serialized before that lookup. Later
     * credits and debits in the same transaction re-lock the row it already holds without waiting.
     *
     * <p>Requires an active transaction ({@code MANDATORY}): outside one the lock would end immediately.
     *
     * @throws WalletNotFoundException if the user has no wallet
     * @throws WalletBusyException     if the wallet stayed locked longer than the lock timeout
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockWallet(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        lock(userId);
    }

    /**
     * Adds {@code operation.amount()} coins.
     *
     * @throws IllegalArgumentException      if the operation is invalid, its type is not a credit type or
     *                                       it is {@code STARTING_BALANCE} (only {@link #openWallet})
     * @throws BalanceLimitExceededException if the balance would exceed 2^53 - 1
     * @throws IdempotencyKeyReusedException if the key belongs to an operation with other values
     * @throws WalletBusyException           if the wallet stayed locked longer than the lock timeout
     * @throws WalletNotFoundException       if the user has no wallet
     */
    @Transactional
    public WalletOperationResult credit(UUID userId, WalletOperation operation) {
        return apply(userId, operation, true);
    }

    /**
     * Removes {@code operation.amount()} coins.
     *
     * @throws IllegalArgumentException      if the operation is invalid or its type is not a debit type
     * @throws InsufficientFundsException    if the amount is larger than the balance
     * @throws IdempotencyKeyReusedException if the key belongs to an operation with other values
     * @throws WalletBusyException           if the wallet stayed locked longer than the lock timeout
     * @throws WalletNotFoundException       if the user has no wallet
     */
    @Transactional
    public WalletOperationResult debit(UUID userId, WalletOperation operation) {
        return apply(userId, operation, false);
    }

    private WalletOperationResult apply(UUID userId, WalletOperation operation, boolean credit) {
        Objects.requireNonNull(userId, "userId");
        validate(operation, credit);
        long signedAmount = credit ? operation.amount() : -operation.amount();

        Wallet wallet = lock(userId);

        Optional<WalletTransaction> earlier = entries.findByWalletIdAndIdempotencyKey(wallet.getId(), operation.idempotencyKey());
        if (earlier.isPresent()) {
            return replay(earlier.get(), operation, signedAmount);
        }

        return append(wallet, storedType(operation.type()), signedAmount, operation.idempotencyKey(), operation.reference());
    }

    /** Checks the business rules, then appends one entry and sets the balance (the wallet is locked). */
    private WalletOperationResult append(Wallet wallet, TransactionType type, long signedAmount, String key, String reference) {
        long newBalance = newBalance(wallet.getBalance(), signedAmount);
        WalletTransaction entry = entries.save(new WalletTransaction(wallet.getId(), type, signedAmount, newBalance, key, reference));
        wallet.changeBalanceTo(newBalance);
        return new WalletOperationResult(entry.getId(), newBalance, false);
    }

    /** Programming errors of the caller: nothing is locked or written. */
    private static void validate(WalletOperation operation, boolean credit) {
        Objects.requireNonNull(operation, "operation");
        WalletTransactionType type = Objects.requireNonNull(operation.type(), "type");
        if (type == WalletTransactionType.STARTING_BALANCE) {
            throw new IllegalArgumentException("The starting balance is credited only when a wallet is opened");
        }
        if (type.isCredit() != credit) {
            throw new IllegalArgumentException(type + " is a " + (type.isCredit() ? "credit" : "debit") + " type");
        }
        if (operation.amount() <= 0) {
            throw new IllegalArgumentException("The amount must be positive");
        }
        if (operation.idempotencyKey() == null || !IDEMPOTENCY_KEY.matcher(operation.idempotencyKey()).matches()) {
            throw new IllegalArgumentException("The idempotency key must match " + IDEMPOTENCY_KEY.pattern());
        }
        if (operation.reference() != null && (operation.reference().isEmpty() || operation.reference().length() > MAX_REFERENCE_LENGTH)) {
            throw new IllegalArgumentException("The reference must have 1 to " + MAX_REFERENCE_LENGTH + " characters");
        }
    }

    private Wallet lock(UUID userId) {
        try {
            return wallets.findByUserIdForUpdate(userId, properties.lockTimeout())
                    .orElseThrow(() -> new WalletNotFoundException(userId));
        } catch (PessimisticLockingFailureException ex) {
            // PostgreSQL cancelled the lock wait (lock_timeout); the transaction is aborted and rolls back.
            throw new WalletBusyException();
        }
    }

    private static WalletOperationResult replay(WalletTransaction earlier, WalletOperation operation, long signedAmount) {
        boolean sameOperation = earlier.getType() == storedType(operation.type())
                && earlier.getAmount() == signedAmount
                && Objects.equals(earlier.getReference(), operation.reference());
        if (!sameOperation) {
            throw new IdempotencyKeyReusedException();
        }
        return new WalletOperationResult(earlier.getId(), earlier.getBalanceAfter(), true);
    }

    /**
     * Integer arithmetic only. Only a credit can overflow: the balance is at least 0 and a debit at most
     * {@code Long.MAX_VALUE}, so a debit's result is at least {@code Long.MIN_VALUE + 1} and a too large
     * debit is caught by {@code result < 0}. Overflow and the limit are the same outcome for a credit.
     */
    private static long newBalance(long balance, long signedAmount) {
        long result;
        try {
            result = Math.addExact(balance, signedAmount);
        } catch (ArithmeticException ex) {
            throw new BalanceLimitExceededException();
        }
        if (result < 0) {
            throw new InsufficientFundsException();
        }
        if (result > Wallet.MAX_BALANCE) {
            throw new BalanceLimitExceededException();
        }
        return result;
    }
}
