package com.casino.user.entity;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * A user account ({@code users}, migration V3) with its selected interests ({@code user_interests},
 * migration V5).
 *
 * <p>Holds only the encoded password hash ({@code {bcrypt}$2a$12$…}), never the password. The email
 * must already be normalised (trimmed, lower-cased) by the caller; the database rejects anything
 * else. New accounts are always {@link Role#PLAYER} and {@link UserStatus#ACTIVE}.
 * {@code createdAt} and {@code updatedAt} are set by the database (default and trigger).
 *
 * <p>{@code emailVerifiedAt} (migration V11) is set when a registration is completed from its emailed
 * link ({@link #markEmailVerified}) or, for accounts created before email verification, by a query of
 * the repository that, like {@code last_login_at}, does not increment {@code version}.
 *
 * <p>Only the display name, the interests, the accepted legal document versions (V13) and the deletion
 * ({@link #delete}) change through this class. Every change, also one
 * of the interests only, increments {@code version} (optimistic locking), so overlapping updates of
 * a profile fail instead of overwriting each other. An update writes only the changed columns
 * ({@link DynamicUpdate}): {@code last_login_at} is set by a query that does not increment
 * {@code version}, and a profile update loaded before that query must not write the old value back.
 *
 * <p>Never returned by controllers; services map it to DTOs.
 */
@Entity
@Table(name = "users")
@DynamicUpdate
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 30)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.PLAYER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(nullable = false)
    private Instant adultConfirmedAt;

    private Instant lastLoginAt;

    private Instant emailVerifiedAt;

    /** Accepted Terms of Use version and time (V13); {@code null} until accepted. */
    @Column(length = 20)
    private String termsVersion;

    private Instant termsAcceptedAt;

    /** Acknowledged Privacy Policy version and time (V13); {@code null} until acknowledged. */
    @Column(length = 20)
    private String privacyVersion;

    private Instant privacyAcknowledgedAt;

    @Generated(event = EventType.INSERT)
    @Column(nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    /**
     * Set by the database at every update (trigger), but read back only at insert: an update that
     * reads generated values ({@code UPDATE … RETURNING}) makes Hibernate report a version conflict
     * as a generic error instead of an optimistic-locking failure. After an update in the same
     * transaction this is the value of the last load.
     */
    @Generated(event = EventType.INSERT)
    @Column(nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    @Version
    private long version;

    /** The primary key of {@code user_interests} prevents duplicates; the limit of 8 is checked by the service. */
    @ManyToMany
    @JoinTable(name = "user_interests",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "interest_code"))
    private Set<Interest> interests = new HashSet<>();

    /** For JPA. */
    protected UserAccount() {
    }

    /**
     * @param email            normalised email (trimmed, lower-cased)
     * @param passwordHash     encoded hash from the {@code PasswordEncoder}, never the password
     * @param displayName      public name shown in the UI
     * @param adultConfirmedAt when the user confirmed being at least 18 (server clock)
     */
    public UserAccount(String email, String passwordHash, String displayName, Instant adultConfirmedAt) {
        this(email, passwordHash, displayName, adultConfirmedAt, Role.PLAYER);
    }

    /**
     * An account with an explicit role. Only the administrator bootstrap creates {@link Role#ADMIN}
     * accounts; registration always uses the {@code PLAYER} constructor above.
     */
    public UserAccount(String email, String passwordHash, String displayName, Instant adultConfirmedAt, Role role) {
        this.email = Objects.requireNonNull(email, "email");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.adultConfirmedAt = Objects.requireNonNull(adultConfirmedAt, "adultConfirmedAt");
        this.role = Objects.requireNonNull(role, "role");
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Role getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getAdultConfirmedAt() {
        return adultConfirmedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    /** When the email address was verified; {@code null} if it never was (accounts created before V11, administrators). */
    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    /**
     * Records that the address is verified, for a new account created from a verified registration
     * link. Never cleared.
     */
    public void markEmailVerified(Instant at) {
        this.emailVerifiedAt = Objects.requireNonNull(at, "at");
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    /** The selected interests, including ones that were deactivated after they were selected. */
    public Set<Interest> getInterests() {
        return Collections.unmodifiableSet(interests);
    }

    /** @param displayName new public name, already trimmed and validated */
    public void changeDisplayName(String displayName) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
    }

    /**
     * Replaces the whole selection. Interests that stay selected keep their row (and its
     * {@code created_at}); an unchanged selection changes nothing.
     *
     * @param selection the new selection, already validated (active, at most 8)
     */
    public void replaceInterests(Collection<Interest> selection) {
        Set<Interest> wanted = Set.copyOf(selection);
        interests.retainAll(wanted);
        interests.addAll(wanted);
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public String getPrivacyVersion() {
        return privacyVersion;
    }

    public Instant getPrivacyAcknowledgedAt() {
        return privacyAcknowledgedAt;
    }

    /**
     * Records that the user accepted the Terms of Use and acknowledged the Privacy Policy in these versions
     * (V13). Both are recorded together; the database requires a version and a time for each.
     */
    public void acceptLegalDocuments(String termsVersion, String privacyVersion, Instant at) {
        this.termsVersion = Objects.requireNonNull(termsVersion, "termsVersion");
        this.privacyVersion = Objects.requireNonNull(privacyVersion, "privacyVersion");
        this.termsAcceptedAt = Objects.requireNonNull(at, "at");
        this.privacyAcknowledgedAt = at;
    }

    /**
     * Deletes the account at its owner's request (V13): the address, display name and password are replaced,
     * the interests and the last login are removed, and the status becomes {@link UserStatus#DELETED}, which
     * can never sign in. The row stays, because the wallet, ledger, rounds and quiz submissions reference it.
     *
     * @param placeholderEmail     a unique, undeliverable address derived from the id only
     * @param placeholderName      a fixed display name
     * @param unusablePasswordHash the hash of a random secret nobody knows
     */
    public void delete(String placeholderEmail, String placeholderName, String unusablePasswordHash) {
        this.email = Objects.requireNonNull(placeholderEmail, "placeholderEmail");
        this.displayName = Objects.requireNonNull(placeholderName, "placeholderName");
        this.passwordHash = Objects.requireNonNull(unusablePasswordHash, "unusablePasswordHash");
        this.status = UserStatus.DELETED;
        this.lastLoginAt = null;
        this.emailVerifiedAt = null;
        this.interests.clear();
    }
}
