package com.casino.user.dto;

/**
 * Data for a new player account, passed by registration to {@code UserAccountService}.
 *
 * @param email          as entered; normalised by {@code UserAccountService}
 * @param passwordHash   encoded hash from the {@code PasswordEncoder}, never the password
 * @param displayName    public name, already trimmed
 * @param adultConfirmed the user's explicit confirmation of being at least 18; must be {@code true}
 * @param legalAccepted  the user accepted the current Terms of Use and acknowledged the current Privacy
 *                       Policy (both checked by the request validation); recorded with the current versions
 */
public record NewAccount(String email, String passwordHash, String displayName, boolean adultConfirmed,
                         boolean legalAccepted) {

    /** An account without a recorded acceptance (the administrator bootstrap; administrators are exempt). */
    public NewAccount(String email, String passwordHash, String displayName, boolean adultConfirmed) {
        this(email, passwordHash, displayName, adultConfirmed, false);
    }

    /** Never shows the hash. */
    @Override
    public String toString() {
        return "NewAccount[displayName=" + displayName + ", adultConfirmed=" + adultConfirmed
                + ", legalAccepted=" + legalAccepted + "]";
    }
}
