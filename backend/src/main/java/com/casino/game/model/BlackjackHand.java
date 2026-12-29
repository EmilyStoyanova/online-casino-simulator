package com.casino.game.model;

import java.util.ArrayList;
import java.util.List;

/** The cards of one side in the order they were dealt, with their value. */
public record BlackjackHand(List<Card> cards) {

    static final int BEST_TOTAL = 21;
    private static final int ACE_BONUS = 10;

    public BlackjackHand {
        cards = List.copyOf(cards);
    }

    /** The value of the hand: one ace counts 11 as long as that does not exceed 21, every other ace 1. */
    public int total() {
        return soft() ? hardTotal() + ACE_BONUS : hardTotal();
    }

    /** Whether an ace counts 11. */
    public boolean soft() {
        return cards.stream().anyMatch(card -> card.rank() == CardRank.ACE) && hardTotal() + ACE_BONUS <= BEST_TOTAL;
    }

    /** An ace and a ten-value card as the first two cards. */
    boolean isBlackjack() {
        return cards.size() == 2 && total() == BEST_TOTAL;
    }

    boolean isBust() {
        return total() > BEST_TOTAL;
    }

    BlackjackHand with(Card card) {
        List<Card> more = new ArrayList<>(cards);
        more.add(card);
        return new BlackjackHand(more);
    }

    private int hardTotal() {
        return cards.stream().mapToInt(card -> card.rank().value()).sum();
    }
}
