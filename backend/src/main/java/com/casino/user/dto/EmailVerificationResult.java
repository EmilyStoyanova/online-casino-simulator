package com.casino.user.dto;

/** Outcome of verifying the address of an existing account ({@code UserAccountService.verifyEmail}). */
public enum EmailVerificationResult {
    /** The address is verified now. */
    VERIFIED,
    /** The address was already verified; nothing changed. */
    ALREADY_VERIFIED,
    /** The account no longer exists, is disabled, is not a player or has another address; nothing changed. */
    NOT_ELIGIBLE,
    /** The password hash changed since it was checked; nothing changed. */
    CREDENTIALS_CHANGED
}
