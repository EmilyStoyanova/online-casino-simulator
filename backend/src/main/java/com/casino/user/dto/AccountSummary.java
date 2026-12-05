package com.casino.user.dto;

import java.util.UUID;

/**
 * What registration and email verification need to know about an account: never the password hash.
 *
 * @param id            user id
 * @param email         normalised address
 * @param displayName   public name (used in emails)
 * @param role          role of the account
 * @param active        {@code false} for a disabled account
 * @param emailVerified whether the address was verified ({@code false} for accounts created before
 *                      email verification and for administrators, who are exempt)
 */
public record AccountSummary(UUID id, String email, String displayName, UserRole role, boolean active,
                             boolean emailVerified) {

    /** Whether the account must verify its address before it can sign in (players only). */
    public boolean needsEmailVerification() {
        return role == UserRole.PLAYER && !emailVerified;
    }
}
