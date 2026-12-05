package com.casino.user.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.casino.user.entity.UserAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access to user accounts ({@code users}). Used only by the {@code user} services. */
public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    /** @param email normalised email (trimmed, lower-cased), as stored */
    Optional<UserAccount> findByEmail(String email);

    /** @param email normalised email (trimmed, lower-cased), as stored */
    boolean existsByEmail(String email);

    /**
     * Sets {@code last_login_at} without incrementing {@code version}: concurrent logins of the same
     * user (e.g. two browsers) must not fail with an optimistic-locking conflict.
     *
     * @return the number of updated rows (0 if the account no longer exists)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount a SET a.lastLoginAt = :at WHERE a.id = :id")
    int updateLastLoginAt(@Param("id") UUID id, @Param("at") Instant at);

    /**
     * The account, locked for update ({@code SELECT … FOR UPDATE}) until the end of the transaction:
     * email verification checks status, role, address and password hash under this lock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM UserAccount a WHERE a.id = :id")
    Optional<UserAccount> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Sets {@code email_verified_at} once, without incrementing {@code version} (like
     * {@link #updateLastLoginAt}).
     *
     * @return 1 if the address was verified now, 0 if it already was or the account no longer exists
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount a SET a.emailVerifiedAt = :at WHERE a.id = :id AND a.emailVerifiedAt IS NULL")
    int markEmailVerified(@Param("id") UUID id, @Param("at") Instant at);
}
