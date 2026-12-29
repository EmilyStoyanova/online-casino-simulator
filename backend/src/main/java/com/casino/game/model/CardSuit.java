package com.casino.game.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** Suit of a playing card (contract schema {@code CardSuit}); it has no influence on blackjack. */
@Schema(name = "CardSuit", enumAsRef = true)
public enum CardSuit {

    SPADES('S'), HEARTS('H'), DIAMONDS('D'), CLUBS('C');

    private final char code;

    CardSuit(char code) {
        this.code = code;
    }

    /** The letter of the suit in a stored shoe. */
    char code() {
        return code;
    }
}
