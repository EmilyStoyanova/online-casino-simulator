package com.casino.game.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** Rank of a playing card with its blackjack value (contract schema {@code CardRank}). */
@Schema(name = "CardRank", enumAsRef = true)
public enum CardRank {

    ACE('A', 1), TWO('2', 2), THREE('3', 3), FOUR('4', 4), FIVE('5', 5), SIX('6', 6), SEVEN('7', 7),
    EIGHT('8', 8), NINE('9', 9), TEN('T', 10), JACK('J', 10), QUEEN('Q', 10), KING('K', 10);

    private final char code;
    private final int value;

    CardRank(char code, int value) {
        this.code = code;
        this.value = value;
    }

    /** The character of the rank in a stored shoe. */
    char code() {
        return code;
    }

    /** Value in blackjack; an ace counts 1 here, {@link BlackjackHand} decides whether it counts 11. */
    int value() {
        return value;
    }
}
