package com.casino.game.service;

import static com.casino.game.model.BlackjackAction.DOUBLE_DOWN;
import static com.casino.game.model.BlackjackAction.HIT;
import static com.casino.game.model.BlackjackAction.STAND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import com.casino.Concurrency;
import com.casino.Concurrency.Outcome;
import com.casino.ReadOnlyScripts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.game.exception.BlackjackActionNotAllowedException;
import com.casino.game.exception.BlackjackRoundActiveException;
import com.casino.game.exception.BlackjackRoundChangedException;
import com.casino.game.exception.BlackjackRoundNotFoundException;
import com.casino.game.model.BlackjackHistoryPage;
import com.casino.game.model.BlackjackOutcome;
import com.casino.game.model.PlayedBlackjackRound;
import com.casino.game.model.StackedShoe;
import com.casino.wallet.WalletTestData;
import com.casino.wallet.entity.Wallet;
import com.casino.wallet.exception.BalanceLimitExceededException;
import com.casino.wallet.exception.IdempotencyKeyReusedException;
import com.casino.wallet.exception.InsufficientFundsException;
import com.casino.wallet.exception.InvalidCursorException;
import com.casino.wallet.repository.WalletRepository;
import com.casino.wallet.service.WalletService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@link BlackjackService} on PostgreSQL with stacked shoes: the start and action tables of
 * {@code docs/plans/blackjack.md} §4.3, the ledger, retries and concurrent requests. After every test the rounds
 * are reconciled with the ledger ({@code verify-blackjack.sql}) and the wallet invariants are checked.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BlackjackServiceIT {

    /** Player 5, dealer 16 (10 up): small draws, so several hits are possible. */
    private static final String LOW = "2S TD 3S 6D 2C 2H 3C";
    /** Player 11, dealer 18; the next card makes 20. */
    private static final String ELEVEN = "6S TD 5S 8D 9C";
    private static final String NATURAL = "AS 9D KS 8D";

    @Autowired
    private BlackjackService blackjack;

    @Autowired
    private WalletService walletService;

    @Autowired
    private WalletRepository wallets;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private CardShuffler shuffler;

    private WalletTestData data;
    private UUID player;

    @BeforeEach
    void setUp() {
        data = new WalletTestData(jdbcTemplate, wallets, walletService, new TransactionTemplate(transactionManager));
        player = data.openedPlayer("alice@example.com");
    }

    @AfterEach
    void reconcileAndReset() throws SQLException {
        try {
            assertThat(reconciliation()).as("verify-blackjack.sql").isEqualTo("0,0,0,0,0,0,0,0");
            assertThat(data.ledgerViolations()).allSatisfy((name, count) -> assertThat(count).as(name).isZero());
        } finally {
            testDatabase.reset();
        }
    }

    // ------------------------------------------------------------------ playing

    @Test
    void aRoundIsDebitedAtTheStartAndPaidWhenThePlayerStands() {
        stack("TS TD QS 9D");

        PlayedBlackjackRound dealt = start(50);
        assertThat(dealt.round().isSettled()).isFalse();
        assertThat(dealt.balance()).isEqualTo(950);
        assertThat(dealt.settledAt()).isNull();
        assertThat(blackjack.activeRound(player)).hasValueSatisfying(open -> assertSame(open, dealt));

        PlayedBlackjackRound won = blackjack.play(player, dealt.roundId(), STAND, 0);

        assertThat(won.round().outcome()).isEqualTo(BlackjackOutcome.WIN);
        assertThat(won.balance()).isEqualTo(1050);
        assertThat(won.createdAt()).isEqualTo(dealt.createdAt());
        assertThat(won.settledAt()).isNotNull();
        assertThat(blackjack.activeRound(player)).isEmpty();
        assertSame(blackjack.round(player, dealt.roundId()), won);
        assertThat(ledger()).containsExactly("BLACKJACK_STAKE -50 blackjack-round:" + dealt.roundId() + ":stake",
                "BLACKJACK_PAYOUT 100 blackjack-round:" + dealt.roundId() + ":payout");
    }

    @Test
    void aBlackjackIsPaidAtOnceAndTheNextRoundCanStart() {
        stack(NATURAL);

        PlayedBlackjackRound natural = start(30);

        assertThat(natural.round().outcome()).isEqualTo(BlackjackOutcome.BLACKJACK);
        assertThat(natural.balance()).isEqualTo(1045);
        assertThat(natural.settledAt()).isNotNull();
        assertThat(start(30).balance()).isEqualTo(1090);
    }

    @Test
    void doubleDownDebitsTheBetAgain() {
        stack(ELEVEN);
        UUID round = start(100).roundId();

        PlayedBlackjackRound won = blackjack.play(player, round, DOUBLE_DOWN, 0);

        assertThat(won.round().outcome()).isEqualTo(BlackjackOutcome.WIN);
        assertThat(won.balance()).isEqualTo(1200);
        assertThat(ledger()).containsExactly("BLACKJACK_STAKE -100 blackjack-round:" + round + ":stake",
                "BLACKJACK_STAKE -100 blackjack-round:" + round + ":double", "BLACKJACK_PAYOUT 400 blackjack-round:" + round + ":payout");
    }

    @Test
    void doubleDownWithoutEnoughCoinsLeavesTheRoundOpen() {
        UUID bob = data.playerWithBalance("bob@example.com", 150);
        stack(ELEVEN);
        UUID round = blackjack.start(bob, UUID.randomUUID(), 100).roundId();

        assertThatExceptionOfType(InsufficientFundsException.class).isThrownBy(() -> blackjack.play(bob, round, DOUBLE_DOWN, 0));

        assertThat(blackjack.round(bob, round).round().step()).isZero();
        assertThat(data.balance(bob)).isEqualTo(50);
        assertThat(blackjack.play(bob, round, HIT, 0).round().playerHand().total()).isEqualTo(20);
    }

    // ------------------------------------------------------------------ start: retries and conflicts

    @Test
    void aRepeatedStartReturnsTheCurrentStateOfItsRoundAndDebitsNothing() {
        stack(LOW);
        UUID key = UUID.randomUUID();
        PlayedBlackjackRound dealt = blackjack.start(player, key, 20);
        assertSame(blackjack.start(player, key, 20), dealt);

        PlayedBlackjackRound hit = blackjack.play(player, dealt.roundId(), HIT, 0);
        assertSame(blackjack.start(player, key, 20), hit);
        PlayedBlackjackRound settled = blackjack.play(player, dealt.roundId(), STAND, 1);
        UUID open = start(10).roundId();

        // Also while another round is open.
        assertSame(blackjack.start(player, key, 20), settled);
        assertThatExceptionOfType(IdempotencyKeyReusedException.class).isThrownBy(() -> blackjack.start(player, key, 30));
        assertThat(blackjack.activeRound(player).orElseThrow().roundId()).isEqualTo(open);
        verify(shuffler, times(2)).shuffledShoe();
        assertThat(count("SELECT count(*) FROM blackjack_rounds")).isEqualTo(2);
    }

    @Test
    void aSecondRoundIsRejectedWhileOneIsOpenAndTheKeyStaysUsable() {
        stack(LOW);
        UUID first = start(20).roundId();
        UUID key = UUID.randomUUID();

        assertThatExceptionOfType(BlackjackRoundActiveException.class).isThrownBy(() -> blackjack.start(player, key, 20));
        assertThat(data.balance(player)).isEqualTo(980);

        blackjack.play(player, first, STAND, 0);
        assertThat(blackjack.start(player, key, 20).roundId()).isNotEqualTo(first);
    }

    @Test
    void aStartWithoutEnoughCoinsOrWithAnInvalidBetStoresNothing() {
        UUID poor = data.playerWithBalance("poor@example.com", 40);

        assertThatExceptionOfType(InsufficientFundsException.class).isThrownBy(() -> blackjack.start(poor, UUID.randomUUID(), 50));
        for (long bet : new long[] {0, -10, 5, 15, 510}) {
            assertThatIllegalArgumentException().isThrownBy(() -> blackjack.start(poor, UUID.randomUUID(), bet));
        }

        verify(shuffler, never()).shuffledShoe();
        assertThat(data.balance(poor)).isEqualTo(40);
        assertThat(count("SELECT count(*) FROM blackjack_rounds")).isZero();
    }

    // ------------------------------------------------------------------ actions: retries and conflicts

    @Test
    void aRepeatedActionReturnsTheCurrentRoundAndAnotherOneAtAPastStepIsRejected() {
        stack(LOW);
        UUID round = start(20).roundId();
        PlayedBlackjackRound first = blackjack.play(player, round, HIT, 0);
        assertSame(blackjack.play(player, round, HIT, 0), first);

        PlayedBlackjackRound second = blackjack.play(player, round, HIT, 1);
        assertThat(second.round().playerHand().cards()).hasSize(4);
        // A late duplicate of the first hit.
        assertSame(blackjack.play(player, round, HIT, 0), second);
        // Another tab stands on the hand it saw before.
        assertThatExceptionOfType(BlackjackRoundChangedException.class).isThrownBy(() -> blackjack.play(player, round, STAND, 1));
        assertThatExceptionOfType(BlackjackRoundChangedException.class).isThrownBy(() -> blackjack.play(player, round, HIT, 3));
        assertThatExceptionOfType(BlackjackRoundChangedException.class).isThrownBy(() -> blackjack.play(player, round, HIT, -1));
        assertThatExceptionOfType(BlackjackActionNotAllowedException.class)
                .isThrownBy(() -> blackjack.play(player, round, DOUBLE_DOWN, 2));

        assertSame(blackjack.round(player, round), second);
    }

    @Test
    void aSettledRoundIsNeverPaidAgain() {
        stack(ELEVEN);
        UUID round = start(100).roundId();
        PlayedBlackjackRound settled = blackjack.play(player, round, DOUBLE_DOWN, 0);

        assertSame(blackjack.play(player, round, DOUBLE_DOWN, 0), settled);
        assertThatExceptionOfType(BlackjackRoundChangedException.class).isThrownBy(() -> blackjack.play(player, round, STAND, 0));
        assertThatExceptionOfType(BlackjackActionNotAllowedException.class).isThrownBy(() -> blackjack.play(player, round, HIT, 1));

        assertThat(data.balance(player)).isEqualTo(1200);
        assertThat(ledger()).hasSize(3);
    }

    @Test
    void aRoundOfAnotherPlayerIsUnknown() {
        stack(LOW);
        UUID round = start(20).roundId();
        UUID mallory = data.openedPlayer("mallory@example.com");

        assertThatExceptionOfType(BlackjackRoundNotFoundException.class).isThrownBy(() -> blackjack.round(mallory, round));
        assertThatExceptionOfType(BlackjackRoundNotFoundException.class).isThrownBy(() -> blackjack.play(mallory, round, HIT, 0));
        assertThatExceptionOfType(BlackjackRoundNotFoundException.class)
                .isThrownBy(() -> blackjack.play(player, UUID.randomUUID(), HIT, 0));
        assertThat(blackjack.activeRound(mallory)).isEmpty();
        assertThat(blackjack.listRounds(mallory, null, 20).rounds()).isEmpty();
        assertThat(blackjack.round(player, round).round().step()).isZero();
    }

    @Test
    void aPayoutBeyondTheBalanceLimitRollsTheWholeActionBack() {
        UUID rich = data.playerWithBalance("rich@example.com", Wallet.MAX_BALANCE);
        stack(ELEVEN);
        UUID round = blackjack.start(rich, UUID.randomUUID(), 100).roundId();

        assertThatExceptionOfType(BalanceLimitExceededException.class).isThrownBy(() -> blackjack.play(rich, round, DOUBLE_DOWN, 0));

        assertThat(blackjack.round(rich, round).round().isSettled()).isFalse();
        assertThat(data.balance(rich)).isEqualTo(Wallet.MAX_BALANCE - 100);
        assertThat(count("SELECT count(*) FROM wallet_transactions WHERE type = 'BLACKJACK_STAKE'")).isOne();
    }

    // ------------------------------------------------------------------ concurrent requests

    @Test
    void parallelCopiesOfOneStartDealOneRound() throws InterruptedException {
        stack(LOW);
        UUID key = UUID.randomUUID();

        List<PlayedBlackjackRound> results = Concurrency.runTogether(10, () -> blackjack.start(player, key, 50));

        assertThat(results).extracting(PlayedBlackjackRound::roundId).containsOnly(results.getFirst().roundId());
        assertThat(data.balance(player)).isEqualTo(950);
        verify(shuffler, times(1)).shuffledShoe();
    }

    @Test
    void parallelStartsWithDifferentKeysOpenOneRound() throws InterruptedException {
        stack(LOW);

        List<Outcome<PlayedBlackjackRound>> outcomes = Concurrency.outcomes(10, () -> blackjack.start(player, UUID.randomUUID(), 50));

        assertThat(outcomes).filteredOn(outcome -> outcome.failure() == null).hasSize(1);
        assertThat(outcomes).filteredOn(outcome -> outcome.failure() != null)
                .allSatisfy(outcome -> assertThat(outcome.failure()).isInstanceOf(BlackjackRoundActiveException.class));
        assertThat(data.balance(player)).isEqualTo(950);
    }

    @Test
    void parallelCopiesOfOneActionPlayItOnce() throws InterruptedException {
        stack(ELEVEN);
        UUID round = start(100).roundId();

        List<PlayedBlackjackRound> results = Concurrency.runTogether(10, () -> blackjack.play(player, round, DOUBLE_DOWN, 0));

        assertThat(results).allSatisfy(result -> assertSame(result, results.getFirst()));
        assertThat(data.balance(player)).isEqualTo(1200);
        assertThat(ledger()).hasSize(3);
    }

    @Test
    void ofTwoDifferentActionsOnTheSameHandExactlyOneIsPlayed() throws InterruptedException {
        stack(LOW);
        UUID round = start(50).roundId();
        AtomicInteger next = new AtomicInteger();

        List<Outcome<PlayedBlackjackRound>> outcomes = Concurrency.outcomes(2,
                () -> blackjack.play(player, round, next.getAndIncrement() == 0 ? HIT : STAND, 0));

        assertThat(outcomes).filteredOn(outcome -> outcome.failure() == null).hasSize(1);
        assertThat(outcomes).filteredOn(outcome -> outcome.failure() != null).singleElement()
                .satisfies(outcome -> assertThat(outcome.failure()).isInstanceOf(BlackjackRoundChangedException.class));
        assertThat(blackjack.round(player, round).round().step()).isOne();
    }

    // ------------------------------------------------------------------ history and reconciliation

    @Test
    void theHistoryListsSettledRoundsNewestFirstInPages() {
        stack(NATURAL);
        UUID first = start(10).roundId();
        UUID second = start(20).roundId();
        UUID third = start(30).roundId();
        stack(LOW);
        start(10);

        BlackjackHistoryPage page = blackjack.listRounds(player, null, 2);
        BlackjackHistoryPage last = blackjack.listRounds(player, page.nextCursor(), 2);

        assertThat(page.rounds()).extracting(PlayedBlackjackRound::roundId).containsExactly(third, second);
        assertThat(page.rounds()).extracting(PlayedBlackjackRound::balance).containsExactly(1090L, 1045L);
        assertThat(last.rounds()).extracting(PlayedBlackjackRound::roundId).containsExactly(first);
        assertThat(last.nextCursor()).isNull();
        assertThatExceptionOfType(InvalidCursorException.class).isThrownBy(() -> blackjack.listRounds(player, "nope", 2));
        assertThatIllegalArgumentException().isThrownBy(() -> blackjack.listRounds(player, null, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> blackjack.listRounds(player, null, 101));
    }

    @Test
    void theReconciliationFindsForeignAndUnusedEntries() throws SQLException {
        // Directly inserted rows that every CHECK accepts: a round whose stake entry belongs to another player,
        // has another amount, reference and balance, and a stake entry without a round.
        UUID bob = data.openedPlayer("bob@example.com");
        stack(LOW);
        blackjack.start(bob, UUID.randomUUID(), 50);
        jdbcTemplate.update("""
                INSERT INTO wallet_transactions (wallet_id, type, amount, balance_after, idempotency_key)
                SELECT id, 'BLACKJACK_STAKE', -20, 930, 'other-1' FROM wallets WHERE user_id = ?""", bob);
        jdbcTemplate.update("""
                INSERT INTO wallet_transactions (wallet_id, type, amount, balance_after, idempotency_key)
                SELECT id, 'BLACKJACK_STAKE', -20, 910, 'other-2' FROM wallets WHERE user_id = ?""", bob);
        jdbcTemplate.update("""
                INSERT INTO blackjack_rounds (id, user_id, request_id, status, bet, shoe, total_stake, balance_after,
                                              stake_transaction_id, created_at)
                SELECT gen_random_uuid(), ?, gen_random_uuid(), 'PLAYER_TURN', 10, shoe, 10, 500,
                       (SELECT id FROM wallet_transactions WHERE idempotency_key = 'other-1'), now()
                FROM blackjack_rounds""", player);

        // missing, other player, type, amount, reference, order, balance, unused entry
        assertThat(reconciliation()).isEqualTo("0,1,0,1,1,0,1,1");
        testDatabase.reset();
    }

    // ------------------------------------------------------------------ helpers

    private void stack(String cards) {
        when(shuffler.shuffledShoe()).thenReturn(StackedShoe.of(cards));
    }

    private PlayedBlackjackRound start(long bet) {
        return blackjack.start(player, UUID.randomUUID(), bet);
    }

    private static void assertSame(PlayedBlackjackRound actual, PlayedBlackjackRound expected) {
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private String reconciliation() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            return ReadOnlyScripts.run(connection, "verify-blackjack.sql").getFirst();
        }
    }

    /** The player's blackjack entries in order: type, amount, key. */
    private List<String> ledger() {
        return jdbcTemplate.queryForList("""
                SELECT t.type || ' ' || t.amount || ' ' || t.idempotency_key FROM wallet_transactions t
                JOIN wallets w ON w.id = t.wallet_id WHERE w.user_id = ? AND t.type LIKE 'BLACKJACK%' ORDER BY t.id""",
                String.class, player);
    }

    private long count(String sql) {
        return jdbcTemplate.queryForObject(sql, Long.class);
    }
}
