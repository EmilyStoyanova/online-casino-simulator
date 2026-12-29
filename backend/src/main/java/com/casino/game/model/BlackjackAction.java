package com.casino.game.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** An action of the player (contract schema {@code BlackjackAction}). */
@Schema(name = "BlackjackAction", enumAsRef = true)
public enum BlackjackAction {

    /** One more card. */
    HIT('H'),

    /** No more cards; the dealer plays. */
    STAND('S'),

    /** Only as the first action: a second stake equal to the bet, exactly one card, then the dealer plays. */
    DOUBLE_DOWN('D');

    private final char code;

    BlackjackAction(char code) {
        this.code = code;
    }

    /** The letter of the action in a stored round. */
    char code() {
        return code;
    }

    static BlackjackAction ofCode(int code) {
        for (BlackjackAction action : values()) {
            if (action.code == code) {
                return action;
            }
        }
        throw new IllegalArgumentException("Unknown action code");
    }
}
