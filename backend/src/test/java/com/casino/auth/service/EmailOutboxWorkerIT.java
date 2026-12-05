package com.casino.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.casino.Concurrency;
import com.casino.EmailFlow;
import com.casino.RecordingEmailSender;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.auth.repository.EmailOutboxRepository;
import com.casino.auth.repository.OutboxEmail;
import com.casino.common.email.service.DeliveryResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The transactional outbox (V11) against PostgreSQL: retries and what they do to links, leases and
 * ownership, the link limit, emails that became unnecessary, concurrent workers and cleanup.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EmailOutboxWorkerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailOutboxWorker worker;

    @Autowired
    private EmailOutboxRepository outbox;

    @Autowired
    private RecordingEmailSender mail;

    private EmailFlow flow;

    @BeforeEach
    void setUp() {
        flow = new EmailFlow(mockMvc, worker, mail);
        mail.reset();
    }

    @AfterEach
    void deleteRows() {
        testDatabase.reset();
        mail.reset();
    }

    @Test
    void anEmailThatWasCertainlyNotSentLeavesNoUsableLinkAndIsRetriedLater() throws Exception {
        flow.register("alice@example.com", "192.0.2.70");
        mail.respondWith(message -> new DeliveryResult.NotSent("HTTP_429", true));

        assertThat(worker.processDueEmails()).isOne();

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM email_outbox");
        assertThat(row).containsEntry("state", "PENDING").containsEntry("attempts", 1).containsEntry("failure_code", "HTTP_429")
                .containsEntry("lease_token", null).containsEntry("lease_expires_at", null);
        assertThat(((java.sql.Timestamp) row.get("next_attempt_at")).toInstant())
                .isAfter(Instant.now().plus(Duration.ofSeconds(50)));
        // Its token was deleted: never delivered, never usable.
        assertThat(count("email_verification_tokens")).isZero();
        // Not due yet.
        assertThat(worker.processDueEmails()).isZero();

        mail.reset();
        makeDue();
        assertThat(worker.processDueEmails()).isOne();
        assertThat(jdbcTemplate.queryForMap("SELECT state, attempts, failure_code FROM email_outbox"))
                .containsEntry("state", "SENT").containsEntry("attempts", 2).containsEntry("failure_code", null);
        assertThat(count("email_verification_tokens")).isOne();
    }

    @Test
    void aRetryAfterAnUncertainSendKeepsTheFirstLinkValid() throws Exception {
        flow.register("alice@example.com", "192.0.2.71");
        mail.respondWith(message -> new DeliveryResult.Uncertain("TIMEOUT"));
        worker.processDueEmails();
        String first = mail.latestToken("alice@example.com").orElseThrow();

        mail.respondWith(message -> new DeliveryResult.Sent("ok"));
        makeDue();
        worker.processDueEmails();
        String second = mail.latestToken("alice@example.com").orElseThrow();

        // At least once: two emails, two links; the retry did not invalidate the possibly delivered one.
        assertThat(second).isNotEqualTo(first);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_verification_tokens WHERE consumed_at IS NULL",
                Integer.class)).isEqualTo(2);
        assertThat(flow.complete(first, "correct-horse-battery-1", "Alice", "192.0.2.71").getStatus()).isEqualTo(201);
        // Using one consumed both.
        assertThat(flow.complete(second, "correct-horse-battery-1", "Alice", "192.0.2.71").getStatus()).isEqualTo(409);
    }

    @Test
    void aPermanentRejectionGivesUpAtOnce() throws Exception {
        flow.register("alice@example.com", "192.0.2.72");
        mail.respondWith(message -> new DeliveryResult.NotSent("HTTP_400", false));

        worker.processDueEmails();

        assertThat(jdbcTemplate.queryForMap("SELECT state, failure_code, completed_at IS NOT NULL AS done FROM email_outbox"))
                .containsEntry("state", "FAILED").containsEntry("failure_code", "HTTP_400").containsEntry("done", true);
        assertThat(count("email_verification_tokens")).isZero();
    }

    @Test
    void anEmailIsGivenUpAfterTheMaximumNumberOfAttempts() throws Exception {
        flow.register("alice@example.com", "192.0.2.73");
        mail.respondWith(message -> new DeliveryResult.Uncertain("HTTP_503"));

        for (int i = 0; i < 8; i++) {
            makeDue();
            worker.processDueEmails();
        }

        assertThat(jdbcTemplate.queryForMap("SELECT state, attempts FROM email_outbox"))
                .containsEntry("state", "FAILED").containsEntry("attempts", 8);
        makeDue();
        assertThat(worker.processDueEmails()).isZero();
        assertThat(mail.attempts()).isEqualTo(8);
    }

    @Test
    void anEmailThatBecameUnnecessaryIsSkipped() throws Exception {
        // Verification link requested, then the address is verified before the worker runs.
        UUID legacy = new TestAccounts(jdbcTemplate, passwordEncoder).unverified("legacy@example.com", "correct-horse-battery-2");
        flow.resend("legacy@example.com", "192.0.2.74");
        jdbcTemplate.update("UPDATE users SET email_verified_at = now() WHERE id = ?", legacy);
        // Registration link requested, then the address gets an account.
        flow.register("taken@example.com", "192.0.2.74");
        new TestAccounts(jdbcTemplate, passwordEncoder).active("taken@example.com", "correct-horse-battery-2");

        assertThat(worker.processDueEmails()).isEqualTo(2);

        assertThat(jdbcTemplate.queryForList("SELECT state || ':' || failure_code FROM email_outbox ORDER BY kind", String.class))
                .containsExactly("SKIPPED:ACCOUNT_EXISTS", "SKIPPED:NOT_NEEDED");
        assertThat(mail.attempts()).isZero();
        assertThat(count("email_verification_tokens")).isZero();
    }

    @Test
    void atTheLinkLimitNoLinkIsEvictedAndTheEmailWaitsForCapacity() throws Exception {
        for (int i = 0; i < 10; i++) {
            insertActiveToken("alice@example.com", Instant.now().plus(Duration.ofHours(1 + i)));
        }
        flow.register("alice@example.com", "192.0.2.75");

        assertThat(worker.processDueEmails()).isOne();

        assertThat(mail.attempts()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_verification_tokens WHERE consumed_at IS NULL",
                Integer.class)).isEqualTo(10);
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT state, attempts, failure_code, next_attempt_at FROM email_outbox");
        // Deferred, not counted as an attempt, until the first active link expires.
        assertThat(row).containsEntry("state", "PENDING").containsEntry("attempts", 0).containsEntry("failure_code", "LINK_LIMIT");
        assertThat(((java.sql.Timestamp) row.get("next_attempt_at")).toInstant())
                .isCloseTo(Instant.now().plus(Duration.ofHours(1)), org.assertj.core.api.Assertions.within(5, java.time.temporal.ChronoUnit.MINUTES));
    }

    @Test
    void aWorkerWhoseLeaseWasTakenOverChangesNothing() {
        jdbcTemplate.update("INSERT INTO email_outbox (kind, email, language, next_attempt_at, created_at) "
                + "VALUES ('REGISTRATION_LINK', 'alice@example.com', 'en', now(), now())");
        UUID staleLease = UUID.randomUUID();
        Instant now = Instant.now();
        OutboxEmail claimed = outbox.claimNext(now, staleLease, now.plusSeconds(1)).orElseThrow();
        // The lease expires; another worker claims the row and finishes it.
        UUID newLease = UUID.randomUUID();
        Instant later = now.plusSeconds(5);
        assertThat(outbox.claimNext(later, newLease, later.plusSeconds(120))).isPresent();
        assertThat(outbox.markSent(claimed.id(), newLease, later, "new-result")).isOne();

        // Every late update of the first worker matches no row.
        assertThat(outbox.markFailed(claimed.id(), staleLease, later, "LATE")).isZero();
        assertThat(outbox.reschedule(claimed.id(), staleLease, later, "LATE", true)).isZero();
        assertThat(outbox.markSkipped(claimed.id(), staleLease, later, "LATE")).isZero();
        assertThat(outbox.lockOwned(claimed.id(), staleLease, later)).isEmpty();
        assertThat(jdbcTemplate.queryForMap("SELECT state, provider_message_id, attempts FROM email_outbox"))
                .containsEntry("state", "SENT").containsEntry("provider_message_id", "new-result").containsEntry("attempts", 2);
    }

    @Test
    void aLeasedRowIsNotClaimedAgainBeforeItsLeaseExpires() {
        jdbcTemplate.update("INSERT INTO email_outbox (kind, email, language, next_attempt_at, created_at) "
                + "VALUES ('REGISTRATION_LINK', 'alice@example.com', 'en', now(), now())");
        Instant now = Instant.now();
        assertThat(outbox.claimNext(now, UUID.randomUUID(), now.plusSeconds(120))).isPresent();

        assertThat(outbox.claimNext(now.plusSeconds(60), UUID.randomUUID(), now.plusSeconds(180))).isEmpty();
        assertThat(outbox.claimNext(now.plusSeconds(121), UUID.randomUUID(), now.plusSeconds(241))).isPresent();
    }

    @Test
    void concurrentWorkersClaimEachEmailOnce() throws Exception {
        for (int i = 0; i < 12; i++) {
            jdbcTemplate.update("INSERT INTO email_outbox (kind, email, language, next_attempt_at, created_at) "
                    + "VALUES ('REGISTRATION_LINK', ?, 'en', now(), now())", "user" + i + "@example.com");
        }

        List<Integer> processed = Concurrency.runTogether(4, worker::processDueEmails);

        assertThat(processed.stream().mapToInt(Integer::intValue).sum()).isEqualTo(12);
        assertThat(mail.attempts()).isEqualTo(12);
        assertThat(jdbcTemplate.queryForObject("SELECT count(DISTINCT email) FROM email_verification_tokens", Integer.class))
                .isEqualTo(12);
        assertThat(count("email_verification_tokens")).isEqualTo(12);
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT state FROM email_outbox", String.class)).containsExactly("SENT");
    }

    @Test
    void aLinkUsedWhileItsEmailIsBeingSentCannotGrantAnythingNew() throws Exception {
        // The documented race: the email of a second request is prepared, then the first link is used,
        // then the second email is sent. Its link answers "already used".
        flow.register("alice@example.com", "192.0.2.76");
        String first = flow.deliverToken("alice@example.com");
        flow.register("alice@example.com", "192.0.2.76");
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        mail.respondWith(message -> {
            sending.countDown();
            try {
                completed.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return new DeliveryResult.Sent("late");
        });
        Thread worker2 = Thread.ofVirtual().start(worker::processDueEmails);
        assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();

        assertThat(flow.complete(first, "correct-horse-battery-3", "Alice", "192.0.2.76").getStatus()).isEqualTo(201);
        completed.countDown();
        worker2.join(10_000);

        String late = mail.latestToken("alice@example.com").orElseThrow();
        assertThat(late).isNotEqualTo(first);
        assertThat(flow.complete(late, "another-password-77", "Mallory", "192.0.2.76").getStatus()).isEqualTo(409);
        assertThat(jdbcTemplate.queryForList("SELECT display_name FROM users", String.class)).containsExactly("Alice");
    }

    @Test
    void cleanupDeletesFinishedRowsAndLongExpiredLinksOnly() {
        jdbcTemplate.update("""
                INSERT INTO email_outbox (kind, email, language, state, next_attempt_at, created_at, completed_at) VALUES
                ('REGISTRATION_LINK', 'old-sent@example.com', 'en', 'SENT', now(), now() - interval '3 days', now() - interval '2 days'),
                ('REGISTRATION_LINK', 'new-sent@example.com', 'en', 'SENT', now(), now(), now()),
                ('REGISTRATION_LINK', 'old-failed@example.com', 'en', 'FAILED', now(), now() - interval '9 days', now() - interval '8 days'),
                ('REGISTRATION_LINK', 'recent-failed@example.com', 'en', 'FAILED', now(), now() - interval '3 days', now() - interval '2 days')""");
        jdbcTemplate.update("INSERT INTO email_outbox (kind, email, language, next_attempt_at, created_at) "
                + "VALUES ('REGISTRATION_LINK', 'pending@example.com', 'en', now(), now() - interval '30 days')");
        insertActiveToken("old@example.com", Instant.now().minus(Duration.ofDays(8)));
        insertActiveToken("recent@example.com", Instant.now().minus(Duration.ofDays(1)));

        worker.deleteOldRows();

        assertThat(jdbcTemplate.queryForList("SELECT email FROM email_outbox ORDER BY email", String.class))
                .containsExactly("new-sent@example.com", "pending@example.com", "recent-failed@example.com");
        assertThat(jdbcTemplate.queryForList("SELECT email FROM email_verification_tokens", String.class))
                .containsExactly("recent@example.com");
    }

    // ------------------------------------------------------------------ helpers

    private void makeDue() {
        jdbcTemplate.update("UPDATE email_outbox SET next_attempt_at = now() - interval '1 second' WHERE state = 'PENDING'");
    }

    private void insertActiveToken(String email, Instant expiresAt) {
        byte[] hash = new byte[32];
        new java.security.SecureRandom().nextBytes(hash);
        jdbcTemplate.update("INSERT INTO email_verification_tokens (purpose, email, outbox_id, token_hash, created_at, expires_at) "
                + "VALUES ('REGISTRATION', ?, gen_random_uuid(), ?, ?, ?)", email, hash,
                java.sql.Timestamp.from(expiresAt.minus(Duration.ofDays(1))), java.sql.Timestamp.from(expiresAt));
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
