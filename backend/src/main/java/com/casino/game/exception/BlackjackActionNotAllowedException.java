package com.casino.game.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** The rules do not allow the action now: {@code 409 BLACKJACK_ACTION_NOT_ALLOWED}. */
public class BlackjackActionNotAllowedException extends ApiException {

    public BlackjackActionNotAllowedException() {
        super(ProblemCode.BLACKJACK_ACTION_NOT_ALLOWED);
    }
}
