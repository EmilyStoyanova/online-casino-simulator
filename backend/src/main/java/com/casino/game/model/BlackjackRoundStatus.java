package com.casino.game.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** State of a round (contract schema {@code BlackjackRoundStatus}). */
@Schema(name = "BlackjackRoundStatus", enumAsRef = true)
public enum BlackjackRoundStatus {

    /** Open: waiting for the player's action. */
    PLAYER_TURN,

    /** Finished and paid; final. */
    SETTLED
}
