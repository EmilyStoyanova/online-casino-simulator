package com.casino.user.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/**
 * The account of a valid session no longer exists: {@code 401 AUTHENTICATION_REQUIRED}, so the
 * client treats the user as signed out and can sign in again. A self-service deletion (V13) deletes the
 * sessions with the account, so this happens after a manual deletion in the database without deleting the
 * user's sessions ({@code docs/database.md}), or for a request that raced with the account's deletion.
 */
public class AccountNotFoundException extends ApiException {

    public AccountNotFoundException() {
        super(ProblemCode.AUTHENTICATION_REQUIRED);
    }
}
