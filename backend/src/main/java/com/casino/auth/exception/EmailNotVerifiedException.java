package com.casino.auth.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** A player whose address is not verified signed in with the right password: {@code 403 EMAIL_NOT_VERIFIED}, no session. */
public class EmailNotVerifiedException extends ApiException {

    public EmailNotVerifiedException() {
        super(ProblemCode.EMAIL_NOT_VERIFIED);
    }
}
