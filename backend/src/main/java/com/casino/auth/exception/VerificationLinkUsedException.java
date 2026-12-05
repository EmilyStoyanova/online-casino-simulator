package com.casino.auth.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** A link that was already used, or whose purpose is already fulfilled: {@code 409 VERIFICATION_LINK_USED}. */
public class VerificationLinkUsedException extends ApiException {

    public VerificationLinkUsedException() {
        super(ProblemCode.VERIFICATION_LINK_USED);
    }
}
