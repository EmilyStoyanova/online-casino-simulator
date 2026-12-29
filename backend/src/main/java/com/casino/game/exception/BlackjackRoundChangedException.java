package com.casino.game.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** The action was chosen for another step of the round: {@code 409 CONCURRENT_MODIFICATION}. */
public class BlackjackRoundChangedException extends ApiException {

    public BlackjackRoundChangedException() {
        super(ProblemCode.CONCURRENT_MODIFICATION, "The round has already moved on. Reload it and try again.");
    }
}
