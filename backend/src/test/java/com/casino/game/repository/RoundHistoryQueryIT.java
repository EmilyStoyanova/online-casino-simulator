package com.casino.game.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.game.model.PlayedRound;
import com.casino.game.model.RoundHistoryPage;
import com.casino.game.model.RouletteBetColor;
import com.casino.game.model.RouletteSelection.RedBlack;
import com.casino.game.model.RouletteSelection.Straight;
import com.casino.game.model.RouletteWager;
import com.casino.game.service.RouletteService;
import com.casino.wallet.WalletTestData;
import com.casino.wallet.repository.WalletRepository;
import com.casino.wallet.service.WalletService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The round history's queries against PostgreSQL (W6-1): the order and the player scope of the keyset
 * queries, the number of SQL statements per page (no N+1 for the bets), and the plan of the page query on
 * representative data (V10 index). Rounds are played through the real {@link RouletteService} and wheel,
 * except for the bulk data of the plan check, which is inserted with SQL.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RoundHistoryQueryIT {

    private static final String V10_INDEX = "ix_roulette_rounds_user_id_stake_transaction_id";

    @Autowired
    private RouletteRoundRepository rounds;

    @Autowired
    private RouletteService rouletteService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private WalletRepository wallets;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private TransactionTemplate transactions;
    private WalletTestData data;

    @BeforeEach
    void setUp() {
        transactions = new TransactionTemplate(transactionManager);
        data = new WalletTestData(jdbcTemplate, wallets, walletService, transactions);
    }

    @AfterEach
    void resetDatabase() {
        testDatabase.reset();
    }

    @Test
    void theKeysetQueriesReturnOnlyThePlayersRoundsInTheOrderTheyWerePlayed() {
        UUID alice = data.openedPlayer("alice@example.com");
        UUID bob = data.openedPlayer("bob@example.com");
        List<UUID> aliceRounds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            aliceRounds.add(play(alice).roundId());
            play(bob);
        }

        List<UUID> newestFirst = transactions.execute(status ->
                rounds.findByUserIdOrderByStakeTransactionIdDesc(alice, Limit.of(10)).stream().map(round -> round.getId()).toList());
        assertThat(newestFirst).containsExactlyElementsOf(aliceRounds.reversed());

        // The next page continues strictly before the stake entry of the last round of the previous one.
        long thirdNewestStake = stakeOf(aliceRounds.get(2));
        List<UUID> older = transactions.execute(status -> rounds
                .findByUserIdAndStakeTransactionIdLessThanOrderByStakeTransactionIdDesc(alice, thirdNewestStake, Limit.of(10))
                .stream().map(round -> round.getId()).toList());
        assertThat(older).containsExactly(aliceRounds.get(1), aliceRounds.get(0));

        // A position taken from another player's rounds still selects only this player's rounds.
        long bobsNewestStake = jdbcTemplate.queryForObject(
                "SELECT max(stake_transaction_id) FROM roulette_rounds WHERE user_id = ?", Long.class, bob);
        List<UUID> fromBobsPosition = transactions.execute(status -> rounds
                .findByUserIdAndStakeTransactionIdLessThanOrderByStakeTransactionIdDesc(alice, bobsNewestStake, Limit.of(10))
                .stream().map(round -> round.getId()).toList());
        assertThat(fromBobsPosition).isSubsetOf(aliceRounds);
    }

    @Test
    void aHistoryPageReadsItsRoundsAndAllTheirBetsWithTwoStatementsWhateverItsSize() {
        UUID alice = data.openedPlayer("alice@example.com");
        UUID bob = data.openedPlayer("bob@example.com");
        for (int i = 0; i < 105; i++) {
            play(alice);
        }
        play(bob);

        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean enabledBefore = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            for (int limit : new int[] {1, 20, 100}) {
                statistics.clear();
                RoundHistoryPage page = rouletteService.listRounds(alice, null, limit);

                assertThat(page.rounds()).hasSize(limit);
                // Every bet was really read (two per round), not left as an uninitialized proxy.
                assertThat(page.rounds()).allSatisfy(round -> assertThat(round.bets()).hasSize(2));
                // One statement for the rounds (limit + 1), one for the bets of all of them: no N+1.
                assertThat(statistics.getPrepareStatementCount()).as("statements for limit %d", limit).isEqualTo(2);
            }

            // A following page: also two statements.
            String cursor = rouletteService.listRounds(alice, null, 100).nextCursor();
            statistics.clear();
            RoundHistoryPage last = rouletteService.listRounds(alice, cursor, 100);
            assertThat(last.rounds()).hasSize(5);
            assertThat(last.nextCursor()).isNull();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);

            // An empty history: only the rounds statement.
            UUID carol = data.openedPlayer("carol@example.com");
            statistics.clear();
            assertThat(rouletteService.listRounds(carol, null, 20).rounds()).isEmpty();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        } finally {
            statistics.clear();
            statistics.setStatisticsEnabled(enabledBefore);
        }
    }

    /**
     * Representative data: 200 players who played 100 rounds each, interleaved in time (20,000 rounds and
     * bets), and one player who stopped early (30 rounds older than everyone else's). Fresh statistics,
     * and nothing is forced: no planner setting is changed.
     *
     * <p>The planner chooses by cost, so the plan depends on the data. A diagnostic run (W6-1 record in
     * {@code docs/plans/week-06.md}) showed: with many players, V10 serves the page; with only a few
     * players whose rounds are dense among the newest, a backward scan of {@code uq_roulette_rounds_stake_entry}
     * with a filter can be cheaper and is chosen; for a player whose rounds are old, V10 is chosen in every
     * case (a backward scan would have to skip everyone else's newer rounds).
     */
    @Test
    void thePageQueryUsesTheV10IndexOnRepresentativeData() {
        for (int i = 0; i < 200; i++) {
            data.openedPlayer("player" + i + "@example.com");
        }
        UUID stoppedEarly = data.openedPlayer("stopped-early@example.com");
        insertRounds("early", 30, stoppedEarly, true);
        insertRounds("round", 100, stoppedEarly, false);
        jdbcTemplate.execute("ANALYZE roulette_rounds");
        jdbcTemplate.execute("ANALYZE roulette_bets");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM roulette_rounds", Long.class)).isEqualTo(20_030);

        UUID active = jdbcTemplate.queryForObject(
                "SELECT user_id FROM roulette_rounds ORDER BY stake_transaction_id DESC LIMIT 1", UUID.class);
        long middleStake = jdbcTemplate.queryForObject("""
                SELECT stake_transaction_id FROM roulette_rounds WHERE user_id = ?
                ORDER BY stake_transaction_id DESC OFFSET 50 LIMIT 1""", Long.class, active);

        // The statements Hibernate sends for the history methods (checked in its SQL log), with literals for the parameters.
        String firstPage = plan(firstPageSql(active));
        String nextPage = plan("""
                SELECT * FROM roulette_rounds WHERE user_id = '%s' AND stake_transaction_id < %d
                ORDER BY stake_transaction_id DESC FETCH FIRST 21 ROWS ONLY""".formatted(active, middleStake));
        String oldRounds = plan(firstPageSql(stoppedEarly));
        for (String plan : List.of(firstPage, nextPage, oldRounds)) {
            // An ordered scan of V10: no sort, no sequential scan, no filtering of other players' rows.
            assertThat(plan).as(plan).contains("Index Scan using " + V10_INDEX).doesNotContain("Seq Scan", "Sort", "Filter");
        }

        // The batch query of the bets of one page ("round_id = any (?) order by id") uses V9's index that leads with round_id.
        String roundIds = jdbcTemplate.queryForList("""
                SELECT id::text FROM roulette_rounds WHERE user_id = ?
                ORDER BY stake_transaction_id DESC LIMIT 21""", String.class, active).stream()
                .collect(Collectors.joining(",", "'{", "}'"));
        String bets = plan("SELECT * FROM roulette_bets WHERE round_id = ANY(" + roundIds + "::uuid[]) ORDER BY id");
        assertThat(bets).as(bets).contains("uq_roulette_bets_selection").doesNotContain("Seq Scan");
    }

    private static String firstPageSql(UUID player) {
        return """
                SELECT * FROM roulette_rounds WHERE user_id = '%s'
                ORDER BY stake_transaction_id DESC FETCH FIRST 21 ROWS ONLY""".formatted(player);
    }

    /**
     * {@code perPlayer} rounds with one bet each, in time order round by round (round g of every player, then
     * round g + 1): only for {@code player} when {@code only} is set, otherwise for everyone else.
     */
    private void insertRounds(String key, int perPlayer, UUID player, boolean only) {
        jdbcTemplate.update("""
                WITH stakes AS (
                    INSERT INTO wallet_transactions (wallet_id, type, amount, balance_after, idempotency_key)
                    SELECT w.id, 'ROULETTE_STAKE', -1, 500, ? || ':' || g
                    FROM generate_series(1, ?) g CROSS JOIN wallets w
                    WHERE (w.user_id = ?) = ?
                    ORDER BY g, w.id
                    RETURNING id, wallet_id),
                played AS (
                    INSERT INTO roulette_rounds (id, user_id, request_id, winning_number, total_stake, total_payout,
                                                 balance_after, stake_transaction_id)
                    SELECT gen_random_uuid(), w.user_id, gen_random_uuid(), 1, 1, 0, 500, s.id
                    FROM stakes s JOIN wallets w ON w.id = s.wallet_id
                    RETURNING id)
                INSERT INTO roulette_bets (round_id, category, number, amount, payout)
                SELECT id, 'STRAIGHT', 0, 1, 0 FROM played""", key, perPlayer, player, only);
    }

    private PlayedRound play(UUID player) {
        return rouletteService.spin(player, UUID.randomUUID(),
                List.of(new RouletteWager(new Straight(7), 1), new RouletteWager(new RedBlack(RouletteBetColor.RED), 1)));
    }

    private long stakeOf(UUID roundId) {
        return jdbcTemplate.queryForObject("SELECT stake_transaction_id FROM roulette_rounds WHERE id = ?", Long.class, roundId);
    }

    /** The executed plan, without costs and timings, as one string. */
    private String plan(String sql) {
        return String.join("\n", jdbcTemplate.queryForList("EXPLAIN (ANALYZE, COSTS OFF, TIMING OFF, SUMMARY OFF) " + sql,
                String.class));
    }
}
