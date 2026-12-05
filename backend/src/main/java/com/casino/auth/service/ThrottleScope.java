package com.casino.auth.service;

/** What a throttling counter limits (week-02.md §7.7); the limits are in {@code app.security.throttle.*}. */
public enum ThrottleScope {

    /** Failed logins for one account from one client IP; only that source is blocked (no account lockout). */
    LOGIN_ACCOUNT_IP,

    /** Failed logins from one client IP for any accounts. */
    LOGIN_IP,

    /** Registration attempts from one client IP, whatever their outcome. */
    REGISTER_IP,

    /**
     * Registration and resend requests for one email address, counted for every address (with or without
     * an account), so the limit reveals nothing; limits the emails one address can receive.
     */
    EMAIL_RECIPIENT,

    /** Resend requests from one client IP. */
    RESEND_IP,

    /** Uses of emailed links (registration completion, email verification) from one client IP. */
    VERIFY_IP
}
