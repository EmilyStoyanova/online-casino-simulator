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
 * The transactional email outbox ({@code email_outbox}, V11), plain JDBC like the throttling counters.
 *
 * <p>Lease protocol: {@link #claimNext} gives one due row a new random {@code lease_token} (with
 * {@code FOR UPDATE SKIP LOCKED}, so concurrent workers never claim the same row). Every later change
 * of that row ({@link #lockOwned}, {@link #markSent}, {@link #reschedule}, …) matches the lease token,
 * so a worker whose lease expired and was claimed again by another worker changes nothing: its update
 * affects 0 rows and cannot overwrite the newer result.
 */
@Repository
public class EmailOutboxRepository {

    private static final String COLUMNS = "id, kind, email, user_id, language, attempts, created_at, lease_expires_at";

    private final JdbcClient jdbc;

    public EmailOutboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Queues a registration link for an address without an account; a pending one for the same address
     * is kept instead (no duplicate).
     *
     * @return whether a row was added
     */
    public boolean enqueueRegistrationLink(String email, String language, Instant now) {
        return jdbc.sql("""
                        INSERT INTO email_outbox (kind, email, language, next_attempt_at, created_at)
                        VALUES ('REGISTRATION_LINK', :email, :language, :now, :now)
                        ON CONFLICT (kind, (COALESCE(user_id::text, email))) WHERE state = 'PENDING' DO NOTHING""")
                .param("email", email).param("language", language).param("now", utc(now))
                .update() == 1;
    }

    /**
     * Queues an email to an account ({@code VERIFICATION_LINK} or {@code ACCOUNT_EXISTS}); a pending one of
     * the same kind for the account is kept instead.
     *
     * @return whether a row was added
     */
    public boolean enqueueForAccount(String kind, UUID userId, String language, Instant now) {
        return jdbc.sql("""
                        INSERT INTO email_outbox (kind, user_id, language, next_attempt_at, created_at)
                        VALUES (:kind, :userId, :language, :now, :now)
                        ON CONFLICT (kind, (COALESCE(user_id::text, email))) WHERE state = 'PENDING' DO NOTHING""")
                .param("kind", kind).param("userId", userId).param("language", language).param("now", utc(now))
                .update() == 1;
    }

    /**
     * Claims the next due row: pending, due, and not leased (or its lease expired). Counts the attempt.
     *
     * @return the claimed row, empty if none is due
     */
    public Optional<OutboxEmail> claimNext(Instant now, UUID leaseToken, Instant leaseExpiresAt) {
        return jdbc.sql("""
                        UPDATE email_outbox
                           SET lease_token = :lease, lease_expires_at = :leaseExpiresAt, attempts = attempts + 1
                         WHERE id = (SELECT id FROM email_outbox
                                      WHERE state = 'PENDING' AND next_attempt_at <= :now
                                        AND (lease_expires_at IS NULL OR lease_expires_at <= :now)
                                      ORDER BY next_attempt_at, created_at
                                      LIMIT 1
                                      FOR UPDATE SKIP LOCKED)
                        RETURNING\s""" + COLUMNS)
                .param("lease", leaseToken).param("leaseExpiresAt", utc(leaseExpiresAt)).param("now", utc(now))
                .query(EmailOutboxRepository::row)
                .optional();
    }

    /**
     * Locks the row for the rest of the transaction if it is still pending and leased by this worker with
     * a lease that has not expired.
     */
    public Optional<OutboxEmail> lockOwned(UUID id, UUID leaseToken, Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM email_outbox WHERE id = :id AND lease_token = :lease"
                        + " AND state = 'PENDING' AND lease_expires_at > :now FOR UPDATE")
                .param("id", id).param("lease", leaseToken).param("now", utc(now))
                .query(EmailOutboxRepository::row)
                .optional();
    }

    /** @return 1 if this worker still owned the row, 0 otherwise (nothing changed) */
    public int markSent(UUID id, UUID leaseToken, Instant now, String providerMessageId) {
        return finish(id, leaseToken, now, "SENT", null, providerMessageId);
    }

    /** The email is no longer needed (e.g. the address was verified meanwhile). */
    public int markSkipped(UUID id, UUID leaseToken, Instant now, String reason) {
        return finish(id, leaseToken, now, "SKIPPED", reason, null);
    }

    /** The email is given up. */
    public int markFailed(UUID id, UUID leaseToken, Instant now, String failureCode) {
        return finish(id, leaseToken, now, "FAILED", failureCode, null);
    }

    /**
     * Releases the lease and makes the row due again at {@code nextAttemptAt}.
     *
     * @param countAttempt {@code false} if this run did not try to deliver (e.g. no link capacity), so
     *                     the claim does not count as an attempt
     * @return 1 if this worker still owned the row, 0 otherwise
     */
    public int reschedule(UUID id, UUID leaseToken, Instant nextAttemptAt, String failureCode, boolean countAttempt) {
        return jdbc.sql("""
                        UPDATE email_outbox
                           SET lease_token = NULL, lease_expires_at = NULL, next_attempt_at = :next,
                               failure_code = :failure,
                               attempts = CASE WHEN :count THEN attempts ELSE GREATEST(attempts - 1, 0) END
                         WHERE id = :id AND lease_token = :lease AND state = 'PENDING'""")
                .param("next", utc(nextAttemptAt)).param("failure", failureCode).param("count", countAttempt)
                .param("id", id).param("lease", leaseToken)
                .update();
    }

    /**
     * Deletes finished rows: sent or skipped ones completed before {@code completedBefore}, failed ones
     * completed before {@code failedBefore}.
     *
     * @return the number of deleted rows
     */
    public int deleteFinished(Instant completedBefore, Instant failedBefore) {
        return jdbc.sql("""
                        DELETE FROM email_outbox
                         WHERE (state IN ('SENT', 'SKIPPED') AND completed_at < :completedBefore)
                            OR (state = 'FAILED' AND completed_at < :failedBefore)""")
                .param("completedBefore", utc(completedBefore)).param("failedBefore", utc(failedBefore))
                .update();
    }

    /**
     * Deletes every email of a deleted account, pending or finished: the rows of the account and those
     * addressed to its former address. A worker that holds a lease on one of them finds its row gone and
     * records nothing (the email may still be sent if it was already handed to the provider).
     */
    public int deleteForAccount(UUID userId, String email) {
        return jdbc.sql("DELETE FROM email_outbox WHERE user_id = :userId OR email = :email")
                .param("userId", userId).param("email", email).update();
    }

    private int finish(UUID id, UUID leaseToken, Instant now, String state, String failureCode, String messageId) {
        return jdbc.sql("""
                        UPDATE email_outbox
                           SET state = :state, completed_at = :now, lease_token = NULL, lease_expires_at = NULL,
                               failure_code = :failure, provider_message_id = :messageId
                         WHERE id = :id AND lease_token = :lease AND state = 'PENDING'""")
                .param("state", state).param("now", utc(now)).param("failure", failureCode).param("messageId", messageId)
                .param("id", id).param("lease", leaseToken)
                .update();
    }

    private static OutboxEmail row(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime lease = rs.getObject("lease_expires_at", OffsetDateTime.class);
        return new OutboxEmail(rs.getObject("id", UUID.class), rs.getString("kind"), rs.getString("email"),
                rs.getObject("user_id", UUID.class), rs.getString("language"), rs.getInt("attempts"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(), lease == null ? null : lease.toInstant());
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
