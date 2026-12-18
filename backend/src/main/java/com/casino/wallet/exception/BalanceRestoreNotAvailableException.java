package com.casino.wallet.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** The balance is not low enough for the free restore: {@code 409 BALANCE_RESTORE_NOT_AVAILABLE}. Nothing changed. */
public class BalanceRestoreNotAvailableException extends ApiException {

    public BalanceRestoreNotAvailableException() {
        super(ProblemCode.BALANCE_RESTORE_NOT_AVAILABLE);
    }
}
