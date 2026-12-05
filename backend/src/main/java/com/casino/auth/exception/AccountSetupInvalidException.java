package com.casino.auth.exception;

import java.util.List;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.FieldViolation;

/** A completed registration whose values break a rule that only the service can check: {@code 400 VALIDATION_FAILED}. */
public class AccountSetupInvalidException extends ApiException {

    public AccountSetupInvalidException(List<FieldViolation> violations) {
        super(violations);
    }
}
