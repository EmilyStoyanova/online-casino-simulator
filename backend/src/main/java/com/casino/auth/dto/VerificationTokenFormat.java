package com.casino.auth.dto;

/** The format of an emailed link token: 32 random bytes, Base64url without padding (43 characters). */
public final class VerificationTokenFormat {

    public static final String PATTERN = "^[A-Za-z0-9_-]{43}$";

    private VerificationTokenFormat() {
    }
}
