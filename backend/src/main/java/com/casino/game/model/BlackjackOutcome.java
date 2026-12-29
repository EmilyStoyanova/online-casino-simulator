package com.casino.game.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of a settled round (contract schema {@code BlackjackOutcome}); payouts include the stake. */
@Schema(name = "BlackjackOutcome", enumAsRef = true)
public enum BlackjackOutcome {

    /** Only the player has a blackjack: 3:2, i.e. 2.5 times the bet. */
    BLACKJACK,

    /** Twice the total stake. */
    WIN,

    /** The total stake back. */
    PUSH,

    /** Nothing. */
    LOSS,

    /** More than 21: nothing. */
    BUST;

    /** Total payout; {@code bet} is even, so 3:2 is a whole number. */
    long payout(long bet, long totalStake) {
        return switch (this) {
            case BLACKJACK -> bet / 2 * 5;
            case WIN -> 2 * totalStake;
            case PUSH -> totalStake;
            case LOSS, BUST -> 0;
        };
    }
}
