package com.casino.auth.repository;

import java.time.Instant;
import java.util.UUID;

/**
 * A row of {@code email_outbox} as the worker sees it.
 *
 * @param id        outbox id
 * @param kind      {@code REGISTRATION_LINK}, {@code VERIFICATION_LINK} or {@code ACCOUNT_EXISTS}
 * @param email     recipient address of a registration link; {@code null} for the other kinds
 * @param userId    recipient account of the other kinds; {@code null} for a registration link
 * @param language  {@code en} or {@code bg}
 * @param attempts  delivery attempts so far, including the current one
 * @param createdAt when the email was requested
 * @param leaseExpiresAt end of the current worker's lease
 */
public record OutboxEmail(UUID id, String kind, String email, UUID userId, String language, int attempts,
                          Instant createdAt, Instant leaseExpiresAt) {

    /** Never shows the address. */
    @Override
    public String toString() {
        return "OutboxEmail[id=" + id + ", kind=" + kind + ", attempts=" + attempts + "]";
    }
}
