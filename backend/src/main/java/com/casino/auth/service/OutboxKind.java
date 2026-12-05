package com.casino.auth.service;

/** What an outbox email is ({@code email_outbox.kind}). */
enum OutboxKind {
    /** A link to complete a registration (no account yet). */
    REGISTRATION_LINK,
    /** A link to verify the address of an existing account. */
    VERIFICATION_LINK,
    /** A notice to an existing account that someone tried to register its address (no link). */
    ACCOUNT_EXISTS
}
