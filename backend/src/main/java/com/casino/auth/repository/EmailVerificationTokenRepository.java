package com.casino.auth.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Hashes of emailed link tokens ({@code email_verification_tokens}, V11). Never stores or returns a token.
 *
 * <p>Issuing a link and using one are serialised per address with {@link #lockAddress} (a transaction-level
 * advisory lock), so once a link of an address has been used, no new link of it can be issued.
 */
@Repository
public class EmailVerificationTokenRepository {

    private static final String COLUMNS = "id, purpose, email, user_id, expires_at, consumed_at";

    private final JdbcClient jdbc;

    public EmailVerificationTokenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Takes the address's advisory lock until the end of the current transaction (waits for it). */
    public void lockAddress(String email) {
        jdbc.sql("SELECT 1 FROM pg_advisory_xact_lock(hashtextextended('email-verification:' || :email, 0))")
                .param("email", email)
                .query(Integer.class)
                .single();
    }

    public void insert(UUID id, String purpose, String email, UUID userId, UUID outboxId, byte[] tokenHash,
                       Instant createdAt, Instant expiresAt) {
        jdbc.sql("""
                        INSERT INTO email_verification_tokens
                               (id, purpose, email, user_id, outbox_id, token_hash, created_at, expires_at)
                        VALUES (:id, :purpose, :email, :userId, :outboxId, :hash, :createdAt, :expiresAt)""")
                .param("id", id).param("purpose", purpose).param("email", email).param("userId", userId)
                .param("outboxId", outboxId).param("hash", tokenHash)
                .param("createdAt", utc(createdAt)).param("expiresAt", utc(expiresAt))
                .update();
    }

    /** Unused links of the address and purpose that have not expired at {@code now}. */
    public int countActive(String email, String purpose, Instant now) {
        return jdbc.sql("""
                        SELECT count(*) FROM email_verification_tokens
                         WHERE email = :email AND purpose = :purpose AND consumed_at IS NULL AND expires_at > :now""")
                .param("email", email).param("purpose", purpose).param("now", utc(now))
                .query(Integer.class)
                .single();
    }

    /** When the first of the active links of the address and purpose expires. */
    public Optional<Instant> earliestActiveExpiry(String email, String purpose, Instant now) {
        return jdbc.sql("""
                        SELECT min(expires_at) FROM email_verification_tokens
                         WHERE email = :email AND purpose = :purpose AND consumed_at IS NULL AND expires_at > :now""")
                .param("email", email).param("purpose", purpose).param("now", utc(now))
                .query((rs, n) -> Optional.ofNullable(rs.getObject(1, OffsetDateTime.class)).map(OffsetDateTime::toInstant))
                .single();
    }

    public Optional<StoredVerificationToken> findByHash(byte[] tokenHash) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM email_verification_tokens WHERE token_hash = :hash")
                .param("hash", tokenHash)
                .query(EmailVerificationTokenRepository::row)
                .optional();
    }

    /** Like {@link #findByHash}, locking the row until the end of the transaction. */
    public Optional<StoredVerificationToken> findByHashForUpdate(byte[] tokenHash) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM email_verification_tokens WHERE token_hash = :hash FOR UPDATE")
                .param("hash", tokenHash)
                .query(EmailVerificationTokenRepository::row)
                .optional();
    }

    /**
     * Uses up every unused link of the address and purpose, also expired ones (one completed registration
     * or verification invalidates all its links).
     *
     * @return how many links were consumed
     */
    public int consumeAll(String email, String purpose, Instant now) {
        return jdbc.sql("""
                        UPDATE email_verification_tokens SET consumed_at = GREATEST(:now, created_at)
                         WHERE email = :email AND purpose = :purpose AND consumed_at IS NULL""")
                .param("now", utc(now)).param("email", email).param("purpose", purpose)
                .update();
    }

    /** Deletes one link, e.g. one whose email was certainly not sent. */
    public int delete(UUID id) {
        return jdbc.sql("DELETE FROM email_verification_tokens WHERE id = :id").param("id", id).update();
    }

    /** Deletes every link of a deleted account: its verification links and the registration links of its address. */
    public int deleteForAccount(UUID userId, String email) {
        return jdbc.sql("DELETE FROM email_verification_tokens WHERE user_id = :userId OR email = :email")
                .param("userId", userId).param("email", email).update();
    }

    /** Deletes the links that expired before {@code cutoff}; returns how many. */
    public int deleteExpiredBefore(Instant cutoff) {
        return jdbc.sql("DELETE FROM email_verification_tokens WHERE expires_at < :cutoff").param("cutoff", utc(cutoff)).update();
    }

    private static StoredVerificationToken row(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime consumed = rs.getObject("consumed_at", OffsetDateTime.class);
        return new StoredVerificationToken(rs.getObject("id", UUID.class), rs.getString("purpose"), rs.getString("email"),
                rs.getObject("user_id", UUID.class), rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                consumed == null ? null : consumed.toInstant());
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
