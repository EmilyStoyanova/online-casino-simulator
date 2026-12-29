package com.casino.game.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** A new round was requested while another one is open: {@code 409 BLACKJACK_ROUND_ACTIVE}. */
public class BlackjackRoundActiveException extends ApiException {

    public BlackjackRoundActiveException() {
        super(ProblemCode.BLACKJACK_ROUND_ACTIVE);
    }
}
