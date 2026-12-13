package com.casino.user.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.casino.user.config.LegalProperties;
import com.casino.user.dto.AccountSummary;
import com.casino.user.dto.EmailVerificationResult;
import com.casino.user.dto.NewAccount;
import com.casino.user.dto.UserCredentials;
import com.casino.user.dto.UserProfileResponse;
import com.casino.user.dto.UserRegistered;
import com.casino.user.entity.Role;
import com.casino.user.entity.UserAccount;
import com.casino.user.entity.UserStatus;
import com.casino.user.exception.EmailAlreadyRegisteredException;
import com.casino.user.repository.UserAccountRepository;
import com.casino.user.repository.UserPreferencesRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User accounts: creation (registration, administrator bootstrap), credentials and last login
 * (login), email verification, and the normalisation of email addresses.
 *
 * <p>The email is normalised here, once for every caller: trimmed and lower-cased, as the database
 * requires ({@code ck_users_email_normalized}), so case variants can never become a second account.
 */
@Service
public class UserAccountService {

    /** Unique constraint of {@code users.email} (V3). */
    static final String EMAIL_UNIQUE_CONSTRAINT = "uq_users_email";

    /** Display name of a deleted account (V13). */
    static final String DELETED_DISPLAY_NAME = "Deleted player";

    private final UserAccountRepository repository;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final LegalProperties legal;
    private final UserPreferencesRepository preferences;

    public UserAccountService(UserAccountRepository repository, ApplicationEventPublisher events, Clock clock,
                              LegalProperties legal, UserPreferencesRepository preferences) {
        this.repository = repository;
        this.events = events;
        this.clock = clock;
        this.legal = legal;
        this.preferences = preferences;
    }

    /** The undeliverable placeholder address of a deleted account: derived from its id only, unique. */
    public static String deletedEmail(UUID userId) {
        return "deleted-" + userId + "@deleted.invalid";
    }

    /** The stored form of an email address: trimmed and lower-cased (locale-independent). */
    public static String normalizeEmail(String email) {
        return Objects.requireNonNull(email, "email").strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Creates a {@code PLAYER} account in status {@code ACTIVE} with a verified email address and
     * publishes {@link UserRegistered}. Called only when a registration is completed from its emailed
     * link, so the address has just proved control. The 18+ confirmation and verification times come
     * from the server clock. Joins the caller's transaction.
     *
     * @throws EmailAlreadyRegisteredException if the email already has an account, also when another
     *                                         request registers it at the same moment
     * @throws IllegalArgumentException        if the user did not confirm being at least 18
     */
    @Transactional
    public UserProfileResponse createAccount(NewAccount account) {
        UserAccount saved = save(account, Role.PLAYER, true);
        events.publishEvent(new UserRegistered(saved.getId()));
        return UserProfiles.of(saved, legal);
    }

    /**
     * Creates an {@code ADMIN} account in status {@code ACTIVE}, for the administrator bootstrap only
     * (AC-9.4). No {@link UserRegistered} event: that event stands for a player's registration.
     *
     * @throws EmailAlreadyRegisteredException if the email already has an account; that account is
     *                                         never changed (never promoted)
     * @throws IllegalArgumentException        if the 18+ confirmation is missing
     */
    @Transactional
    public UserProfileResponse createAdministrator(NewAccount account) {
        return UserProfiles.of(save(account, Role.ADMIN, false), legal);
    }

    private UserAccount save(NewAccount account, Role role, boolean emailVerified) {
        if (!account.adultConfirmed()) {
            throw new IllegalArgumentException("An account requires the confirmation of being at least 18");
        }
        String email = normalizeEmail(account.email());
        if (repository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        try {
            // Flushed here, so a concurrent registration of the same email fails inside this method.
            // Microseconds, as PostgreSQL stores them, so the response shows the stored value.
            Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
            UserAccount created = new UserAccount(email, account.passwordHash(), account.displayName(), now, role);
            if (emailVerified) {
                created.markEmailVerified(now);
            }
            if (account.legalAccepted()) {
                created.acceptLegalDocuments(legal.termsVersion(), legal.privacyVersion(), now);
            }
            return repository.saveAndFlush(created);
        } catch (DataIntegrityViolationException ex) {
            if (violates(ex, EMAIL_UNIQUE_CONSTRAINT)) {
                throw new EmailAlreadyRegisteredException();
            }
            throw ex;
        }
    }

    /**
     * The credentials of the account with this email, for login. The email is normalised first.
     *
     * @return empty if no account has this email
     */
    @Transactional(readOnly = true)
    public Optional<UserCredentials> findCredentials(String email) {
        return repository.findByEmail(normalizeEmail(email)).map(account -> new UserCredentials(account.getId(),
                account.getPasswordHash(), UserProfiles.role(account), account.getStatus() == UserStatus.ACTIVE));
    }

    /**
     * The account with this email (normalised first), without its password hash.
     *
     * @return empty if no account has this email
     */
    @Transactional(readOnly = true)
    public Optional<AccountSummary> findAccount(String email) {
        return repository.findByEmail(normalizeEmail(email)).map(UserAccountService::summary);
    }

    /** @return the account, empty if it does not exist */
    @Transactional(readOnly = true)
    public Optional<AccountSummary> findAccount(UUID userId) {
        return repository.findById(userId).map(UserAccountService::summary);
    }

    /**
     * Verifies the address of an existing account, for a verification link used with the account's
     * current password. Joins the caller's transaction and locks the account row until it ends, so the
     * checks below and the update cannot interleave with a status, address or password change.
     *
     * @param expectedEmail        the address the link was sent to
     * @param expectedPasswordHash the hash the password was checked against, before this call
     */
    @Transactional
    public EmailVerificationResult verifyEmail(UUID userId, String expectedEmail, String expectedPasswordHash) {
        Optional<UserAccount> locked = repository.findByIdForUpdate(userId);
        if (locked.isEmpty()) {
            return EmailVerificationResult.NOT_ELIGIBLE;
        }
        UserAccount account = locked.get();
        if (account.getStatus() != UserStatus.ACTIVE || account.getRole() != Role.PLAYER
                || !account.getEmail().equals(normalizeEmail(expectedEmail))) {
            return EmailVerificationResult.NOT_ELIGIBLE;
        }
        if (!account.getPasswordHash().equals(expectedPasswordHash)) {
            return EmailVerificationResult.CREDENTIALS_CHANGED;
        }
        if (account.getEmailVerifiedAt() != null) {
            return EmailVerificationResult.ALREADY_VERIFIED;
        }
        repository.markEmailVerified(userId, clock.instant().truncatedTo(ChronoUnit.MICROS));
        return EmailVerificationResult.VERIFIED;
    }

    /**
     * Records a successful login ({@code last_login_at}, server clock) and returns the profile.
     *
     * @throws IllegalStateException if the account no longer exists
     */
    @Transactional
    public UserProfileResponse recordLogin(UUID userId) {
        repository.updateLastLoginAt(userId, clock.instant().truncatedTo(ChronoUnit.MICROS));
        return UserProfiles.of(repository.findById(userId).orElseThrow(() -> new IllegalStateException("The account no longer exists")), legal);
    }

    /**
     * The credentials of the account with this id, for a password check of a signed-in user.
     *
     * @return empty if no account has this id
     */
    @Transactional(readOnly = true)
    public Optional<UserCredentials> findCredentials(UUID userId) {
        return repository.findById(userId).map(account -> new UserCredentials(account.getId(), account.getPasswordHash(),
                UserProfiles.role(account), account.getStatus() == UserStatus.ACTIVE));
    }

    /** The current Terms of Use and Privacy Policy versions as one value, e.g. for a per-session cache. */
    public String currentLegalVersions() {
        return legal.termsVersion() + "|" + legal.privacyVersion();
    }

    /**
     * Whether the user must accept the current Terms of Use or acknowledge the current Privacy Policy before
     * using the protected features (players only; {@code false} for an unknown account, which other checks
     * reject).
     */
    @Transactional(readOnly = true)
    public boolean legalAcceptanceRequired(UUID userId) {
        return repository.findById(userId).map(account -> UserProfiles.legalAcceptanceRequired(account, legal)).orElse(false);
    }

    /**
     * Deletes a player's own account (V13). Joins the caller's transaction and locks the account row until it
     * ends, so a concurrent deletion, login record or profile change cannot interleave: the second of two
     * deletions finds the account deleted.
     *
     * @param expectedPasswordHash the hash the password was checked against, before this call
     * @param unusablePasswordHash the hash of a random secret nobody knows, stored instead
     * @return the former address (to remove the email data sent to it), or empty if the account does not
     *         exist, is not an active player, or its password changed after the check
     */
    @Transactional
    public Optional<String> deleteAccount(UUID userId, String expectedPasswordHash, String unusablePasswordHash) {
        Optional<UserAccount> locked = repository.findByIdForUpdate(userId);
        if (locked.isEmpty()) {
            return Optional.empty();
        }
        UserAccount account = locked.get();
        if (account.getStatus() != UserStatus.ACTIVE || account.getRole() != Role.PLAYER
                || !account.getPasswordHash().equals(expectedPasswordHash)) {
            return Optional.empty();
        }
        String formerEmail = account.getEmail();
        account.delete(deletedEmail(userId), DELETED_DISPLAY_NAME, unusablePasswordHash);
        preferences.delete(userId);
        repository.flush();
        return Optional.of(formerEmail);
    }

    private static AccountSummary summary(UserAccount account) {
        return new AccountSummary(account.getId(), account.getEmail(), account.getDisplayName(), UserProfiles.role(account),
                account.getStatus() == UserStatus.ACTIVE, account.getEmailVerifiedAt() != null);
    }

    private static boolean violates(DataIntegrityViolationException ex, String constraint) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return constraint.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }
}
