package com.casino.game.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Repeats the house edge of {@code docs/analysis/blackjack-house-edge.md} with the real {@link BlackjackRound}.
 * Opt-in, because it plays millions of rounds: {@code ./mvnw test -Dtest=BlackjackHouseEdgeTest -Dhouse-edge=true}.
 *
 * <p>The player follows the published basic strategy for six decks and a dealer who stands on soft 17, without
 * split. It decides by total only, so it can be slightly worse than optimal play (−0.97 %). The seeds are
 * fixed, so the result is the same on every run.
 */
@EnabledIfSystemProperty(named = "house-edge", matches = "true")
class BlackjackHouseEdgeTest {

    private static final int TASKS = 8;
    private static final int ROUNDS_PER_TASK = 1_000_000;
    private static final int BET = 10;

    @Test
    void theEngineHasTheCalculatedHouseEdgeOfAboutOnePercent() {
        double[][] sums = IntStream.range(0, TASKS).parallel().mapToObj(BlackjackHouseEdgeTest::simulate).toArray(double[][]::new);
        double rounds = (double) TASKS * ROUNDS_PER_TASK;
        double net = 0;
        double squares = 0;
        double stake = 0;
        for (double[] sum : sums) {
            net += sum[0];
            squares += sum[1];
            stake += sum[2];
        }
        double mean = net / rounds;
        double standardError = Math.sqrt((squares / rounds - mean * mean) / rounds);
        System.out.printf("House edge with the engine: %.4f %% ± %.4f %% (standard error), average stake %.4f, %.0f rounds%n",
                100 * mean, 100 * standardError, stake / rounds, rounds);

        // Four standard errors around the calculated value, plus 0.05 % for the simpler strategy.
        assertThat(mean).isBetween(-0.009714 - 4 * standardError - 0.0005, -0.009714 + 4 * standardError);
        assertThat(stake / rounds).isBetween(1.08, 1.11);
    }

    private static double[] simulate(int task) {
        RandomGenerator random = new SplittableRandom(20261229L + task);
        List<Card> shoe = new ArrayList<>();
        for (int deck = 0; deck < BlackjackRound.DECKS; deck++) {
            shoe.addAll(Card.deck());
        }
        double net = 0;
        double squares = 0;
        double stake = 0;
        for (int i = 0; i < ROUNDS_PER_TASK; i++) {
            Collections.shuffle(shoe, random);
            BlackjackRound round = BlackjackRound.deal(BET, shoe);
            while (!round.isSettled()) {
                round = round.play(decide(round));
            }
            double result = (double) (round.totalPayout() - round.totalStake()) / BET;
            net += result;
            squares += result * result;
            stake += (double) round.totalStake() / BET;
        }
        return new double[] {net, squares, stake};
    }

    private static BlackjackAction decide(BlackjackRound round) {
        int total = round.playerHand().total();
        int dealer = round.visibleDealerHand().total(); // 2 to 11
        boolean first = round.step() == 0;
        if (round.playerHand().soft()) {
            int weakest = switch (total) {
                case 13, 14 -> 5;
                case 15, 16 -> 4;
                case 17, 18 -> 3;
                default -> 7;
            };
            if (first && dealer >= weakest && dealer <= 6) {
                return BlackjackAction.DOUBLE_DOWN;
            }
            return total >= 19 || total == 18 && dealer <= 8 ? BlackjackAction.STAND : BlackjackAction.HIT;
        }
        if (first && (total == 11 && dealer <= 10 || total == 10 && dealer <= 9 || total == 9 && dealer >= 3 && dealer <= 6)) {
            return BlackjackAction.DOUBLE_DOWN;
        }
        boolean stand = total >= 17 || total >= 13 && dealer <= 6 || total == 12 && dealer >= 4 && dealer <= 6;
        return stand ? BlackjackAction.STAND : BlackjackAction.HIT;
    }
}
