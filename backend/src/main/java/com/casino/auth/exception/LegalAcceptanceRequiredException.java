package com.casino.auth.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/**
 * A player has not accepted the current Terms of Use or acknowledged the current Privacy Policy and called
 * a protected operation: {@code 403 LEGAL_ACCEPTANCE_REQUIRED}. The profile, the acceptance itself, the
 * account deletion, sign-out and the public operations stay available.
 */
public class LegalAcceptanceRequiredException extends ApiException {

    public LegalAcceptanceRequiredException() {
        super(ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);
    }
}
