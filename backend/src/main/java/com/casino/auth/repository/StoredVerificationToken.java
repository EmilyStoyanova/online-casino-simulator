package com.casino.auth.repository;

import java.time.Instant;
import java.util.UUID;

/**
 * A row of {@code email_verification_tokens}: the hash is not included, a caller already has it.
 *
 * @param id         token id
 * @param purpose    {@code REGISTRATION} or {@code VERIFICATION}
 * @param email      the address the link was sent to
 * @param userId     the account of a verification link; {@code null} for a registration link
 * @param expiresAt  end of the link's lifetime
 * @param consumedAt when the link (or another link of the same address and purpose) was used
 */
public record StoredVerificationToken(UUID id, String purpose, String email, UUID userId, Instant expiresAt,
                                      Instant consumedAt) {

    public boolean consumed() {
        return consumedAt != null;
    }

    public boolean expiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Never shows the address. */
    @Override
    public String toString() {
        return "StoredVerificationToken[id=" + id + ", purpose=" + purpose + "]";
    }
}
