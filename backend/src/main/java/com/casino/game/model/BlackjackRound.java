package com.casino.game.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The rules of one blackjack round ({@code docs/plans/blackjack.md} §3, §4.1): immutable, without I/O. The
 * whole state follows from the bet, the shoe (fixed before the player decides anything) and the player's
 * actions; {@link #play} returns the round after one more action.
 *
 * <ul>
 *   <li>Deal: player, dealer (face up), player, dealer (hole card). A blackjack of either side settles the
 *       round at once.</li>
 *   <li>The player's turn ends with {@code STAND}, {@code DOUBLE_DOWN}, exactly 21 or more than 21.</li>
 *   <li>The dealer then draws to 16 and stands on every 17, soft 17 included; after a player bust the dealer
 *       draws nothing.</li>
 * </ul>
 *
 * <p>{@link #visibleDealerHand} is what a player may see. {@code toString} shows neither cards nor shoe.
 */
public final class BlackjackRound {

    /** Decks in a shoe. */
    public static final int DECKS = 6;

    /** Cards in a shoe. */
    public static final int SHOE_SIZE = DECKS * 52;

    private static final int DEALER_STANDS_ON = 17;

    private final long bet;
    private final List<Card> shoe;
    private final List<BlackjackAction> actions;
    private final BlackjackHand playerHand;
    private final BlackjackHand dealerHand;
    /** {@code null} while the round is open. */
    private final BlackjackOutcome outcome;

    private BlackjackRound(long bet, List<Card> shoe, List<BlackjackAction> actions) {
        if (bet <= 0 || bet % 2 != 0) {
            throw new IllegalArgumentException("A bet is a positive even number of coins");
        }
        if (shoe.size() != SHOE_SIZE) {
            throw new IllegalArgumentException("A shoe has " + SHOE_SIZE + " cards");
        }
        this.bet = bet;
        this.shoe = shoe;
        this.actions = List.copyOf(actions);

        BlackjackHand player = new BlackjackHand(List.of(shoe.get(0), shoe.get(2)));
        BlackjackHand dealer = new BlackjackHand(List.of(shoe.get(1), shoe.get(3)));
        int next = 4;
        boolean natural = player.isBlackjack() || dealer.isBlackjack();
        boolean turnOver = natural;
        for (int step = 0; step < actions.size(); step++) {
            BlackjackAction action = actions.get(step);
            if (!allowed(turnOver, step).contains(action)) {
                throw new IllegalArgumentException("Action " + action + " is not allowed at step " + step);
            }
            if (action != BlackjackAction.STAND) {
                player = player.with(shoe.get(next++));
            }
            turnOver = action != BlackjackAction.HIT || player.total() >= BlackjackHand.BEST_TOTAL;
        }
        if (turnOver && !natural && !player.isBust()) {
            while (dealer.total() < DEALER_STANDS_ON) {
                dealer = dealer.with(shoe.get(next++));
            }
        }
        this.playerHand = player;
        this.dealerHand = dealer;
        this.outcome = turnOver ? outcomeOf(player, dealer) : null;
    }

    /**
     * Deals a new round.
     *
     * @param shoe all {@link #SHOE_SIZE} cards of {@link #DECKS} decks in shuffled order
     * @throws IllegalArgumentException if the shoe does not hold exactly those cards
     */
    public static BlackjackRound deal(long bet, List<Card> shoe) {
        var counts = shoe.stream().collect(Collectors.groupingBy(card -> card, Collectors.counting()));
        if (counts.size() != Card.deck().size() || counts.values().stream().anyMatch(count -> count != DECKS)) {
            throw new IllegalArgumentException("A shoe holds every card " + DECKS + " times");
        }
        return new BlackjackRound(bet, List.copyOf(shoe), List.of());
    }

    /** Restores a round from its stored form ({@link #shoeCode}, {@link #actionCodes}). */
    public static BlackjackRound restore(long bet, String shoeCode, String actionCodes) {
        return new BlackjackRound(bet, Card.decode(shoeCode), actionCodes.chars().mapToObj(BlackjackAction::ofCode).toList());
    }

    /**
     * The round after {@code action}.
     *
     * @throws IllegalArgumentException if the action is not one of {@link #allowedActions}
     */
    public BlackjackRound play(BlackjackAction action) {
        List<BlackjackAction> played = new ArrayList<>(actions);
        played.add(action);
        return new BlackjackRound(bet, shoe, played);
    }

    public BlackjackRoundStatus status() {
        return outcome == null ? BlackjackRoundStatus.PLAYER_TURN : BlackjackRoundStatus.SETTLED;
    }

    public boolean isSettled() {
        return outcome != null;
    }

    /** Number of actions played. */
    public int step() {
        return actions.size();
    }

    public List<BlackjackAction> actions() {
        return actions;
    }

    /** What the rules allow now; empty for a settled round. The player's balance is not considered. */
    public List<BlackjackAction> allowedActions() {
        return allowed(isSettled(), step());
    }

    public long bet() {
        return bet;
    }

    /** The bet, or twice the bet after a double down. */
    public long totalStake() {
        return actions.contains(BlackjackAction.DOUBLE_DOWN) ? 2 * bet : bet;
    }

    public BlackjackHand playerHand() {
        return playerHand;
    }

    /** The dealer's cards the player may see: only the first one while the round is open. */
    public BlackjackHand visibleDealerHand() {
        return isSettled() ? dealerHand : new BlackjackHand(List.of(dealerHand.cards().getFirst()));
    }

    /** The result, or {@code null} while the round is open. */
    public BlackjackOutcome outcome() {
        return outcome;
    }

    /** Coins returned including the stake, or {@code null} while the round is open. */
    public Long totalPayout() {
        return outcome == null ? null : outcome.payout(bet, totalStake());
    }

    /** The shoe as it is stored. Never part of a response or a log. */
    public String shoeCode() {
        return Card.encode(shoe);
    }

    /** The actions as they are stored: one letter each. */
    public String actionCodes() {
        return actions.stream().map(action -> String.valueOf(action.code())).collect(Collectors.joining());
    }

    @Override
    public String toString() {
        return "BlackjackRound[status=" + status() + ", step=" + step() + "]";
    }

    private static List<BlackjackAction> allowed(boolean turnOver, int step) {
        if (turnOver) {
            return Collections.emptyList();
        }
        return step == 0 ? Arrays.asList(BlackjackAction.values()) : List.of(BlackjackAction.HIT, BlackjackAction.STAND);
    }

    private static BlackjackOutcome outcomeOf(BlackjackHand player, BlackjackHand dealer) {
        if (player.isBust()) {
            return BlackjackOutcome.BUST;
        }
        // A blackjack is dealt, so it can only meet another blackjack or a hand of two cards.
        if (player.isBlackjack() && !dealer.isBlackjack()) {
            return BlackjackOutcome.BLACKJACK;
        }
        if (dealer.isBust() || player.total() > dealer.total()) {
            return BlackjackOutcome.WIN;
        }
        return player.total() == dealer.total() ? BlackjackOutcome.PUSH : BlackjackOutcome.LOSS;
    }
}
