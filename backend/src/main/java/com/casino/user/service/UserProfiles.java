package com.casino.user.service;

import java.util.Comparator;

import com.casino.user.config.LegalProperties;
import com.casino.user.dto.UserProfileResponse;
import com.casino.user.dto.UserRole;
import com.casino.user.entity.Interest;
import com.casino.user.entity.Role;
import com.casino.user.entity.UserAccount;

/** Maps accounts to the API profile; shared by registration, login and the profile operations. */
final class UserProfiles {

    /** The order of {@code GET /api/v1/interests}. */
    private static final Comparator<Interest> CATALOGUE_ORDER =
            Comparator.comparing(Interest::getSortOrder).thenComparing(Interest::getCode);

    private UserProfiles() {
    }

    /**
     * The profile of {@code account}. Must run inside the transaction that loaded the account, which
     * loads the interests. Only active interests are listed, in catalogue order, so a client can
     * send the listed selection back unchanged.
     */
    static UserProfileResponse of(UserAccount account, LegalProperties legal) {
        return new UserProfileResponse(account.getId(), account.getEmail(), account.getDisplayName(),
                role(account),
                account.getInterests().stream().filter(Interest::isActive).sorted(CATALOGUE_ORDER).map(Interest::getCode).toList(),
                account.getAdultConfirmedAt(), account.getCreatedAt(), legalAcceptanceRequired(account, legal));
    }

    /**
     * Whether a player still has to accept the current Terms of Use or acknowledge the current Privacy Policy.
     * Administrators are exempt (as from email verification): they operate the application.
     */
    static boolean legalAcceptanceRequired(UserAccount account, LegalProperties legal) {
        return account.getRole() == Role.PLAYER
                && !(legal.termsVersion().equals(account.getTermsVersion()) && legal.privacyVersion().equals(account.getPrivacyVersion()));
    }

    static UserRole role(UserAccount account) {
        return UserRole.valueOf(account.getRole().name());
    }
}
