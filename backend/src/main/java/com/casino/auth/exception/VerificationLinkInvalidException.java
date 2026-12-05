package com.casino.auth.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** A link token that is unknown, expired, of another purpose or for an account that cannot be verified: {@code 400 VERIFICATION_LINK_INVALID}. */
public class VerificationLinkInvalidException extends ApiException {

    public VerificationLinkInvalidException() {
        super(ProblemCode.VERIFICATION_LINK_INVALID);
    }
}
