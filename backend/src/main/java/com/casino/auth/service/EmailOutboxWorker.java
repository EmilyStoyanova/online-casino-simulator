package com.casino.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.casino.auth.config.RegistrationProperties;
import com.casino.auth.config.VerificationProperties;
import com.casino.auth.dto.EmailLanguage;
import com.casino.auth.repository.EmailOutboxRepository;
import com.casino.auth.repository.EmailVerificationTokenRepository;
import com.casino.auth.repository.OutboxEmail;
import com.casino.common.email.service.DeliveryResult;
import com.casino.common.email.service.EmailMessage;
import com.casino.common.email.service.EmailSender;
import com.casino.user.dto.AccountSummary;
import com.casino.user.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Delivers the queued emails of {@code email_outbox} (transactional outbox, at least once).
 *
 * <p>Each email is processed on its own, in four steps:
 * <ol>
 *   <li><b>Claim</b> (short transaction): the next due row gets a new lease token and lease
 *       ({@code FOR UPDATE SKIP LOCKED}); the attempt is counted.</li>
 *   <li><b>Prepare</b> (short transaction, under the address's advisory lock): the row must still be
 *       leased by this worker. An email that is no longer needed is skipped: a registration link for an
 *       address that has an account meanwhile or while registration is closed, a verification link for an
 *       account that is verified, disabled or changed, a notice for a missing or disabled account. For a
 *       link, a new token is created and its hash stored; at the limit of active links of the address no
 *       token is issued and the row waits until the first active link expires (no link is evicted).</li>
 *   <li><b>Send</b> (no transaction): only if enough of the lease remains for the provider's timeouts.</li>
 *   <li><b>Complete</b> (short transaction): sent, retried later or given up, each only if the row is
 *       still leased by this worker. A token whose email was certainly not sent is deleted; one whose
 *       email may have been delivered (timeout, server error) stays valid.</li>
 * </ol>
 *
 * <p>Hash-only storage means a token cannot be sent twice: a retry creates a new token. Earlier links
 * are never invalidated by a retry, so a delivered link keeps working; all active links of an address
 * are consumed together when one of them is used. A worker whose lease expired (another worker claimed
 * the row) changes nothing: its updates match no row.
 *
 * <p>Remaining race, by design: if a link is used between "prepare" and "send", the obsolete email is
 * still delivered. Its link then answers "already used"; it cannot grant access.
 */
@Service
public class EmailOutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(EmailOutboxWorker.class);
    private static final Duration[] BACKOFF = {Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15),
            Duration.ofHours(1)};

    private final EmailOutboxRepository outbox;
    private final EmailVerificationTokenRepository tokens;
    private final UserAccountService accounts;
    private final EmailSender sender;
    private final VerificationEmails emails;
    private final VerificationLinks links;
    private final VerificationProperties properties;
    private final RegistrationProperties registration;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public EmailOutboxWorker(EmailOutboxRepository outbox, EmailVerificationTokenRepository tokens,
                             UserAccountService accounts, EmailSender sender, VerificationEmails emails,
                             VerificationLinks links, VerificationProperties properties,
                             RegistrationProperties registration, PlatformTransactionManager transactionManager,
                             Clock clock) {
        this.outbox = outbox;
        this.tokens = tokens;
        this.accounts = accounts;
        this.sender = sender;
        this.emails = emails;
        this.links = links;
        this.properties = properties;
        this.registration = registration;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * Processes up to {@code batch-size} due emails, one claim each, so every lease covers only its own
     * email. Runs every {@code poll-interval}; on several instances the runs share the queue.
     *
     * @return the number of emails processed
     */
    @Scheduled(fixedDelayString = "${app.email-verification.outbox.poll-interval:5s}",
            initialDelayString = "${app.email-verification.outbox.poll-interval:5s}")
    public int processDueEmails() {
        int processed = 0;
        while (processed < properties.outbox().batchSize() && processNext()) {
            processed++;
        }
        return processed;
    }

    /** Claims and processes the next due email; {@code false} if none is due. */
    public boolean processNext() {
        Instant now = clock.instant();
        UUID lease = UUID.randomUUID();
        Instant leaseEnd = now.plus(properties.outbox().lease());
        Optional<OutboxEmail> claimed = transaction.execute(status -> outbox.claimNext(now, lease, leaseEnd));
        if (claimed == null || claimed.isEmpty()) {
            return false;
        }
        OutboxEmail email = claimed.get();
        Prepared prepared;
        try {
            prepared = transaction.execute(status -> prepare(email, lease));
        } catch (RuntimeException ex) {
            log.warn("Outbox email {} could not be prepared ({}); retrying later", email.id(), ex.getClass().getSimpleName());
            retryOrFail(email, lease, "PREPARE_ERROR");
            return true;
        }
        if (prepared == null) {
            return true;
        }
        if (clock.instant().plus(properties.outbox().minimumLeaseToSend()).isAfter(leaseEnd)) {
            // Too little of the lease is left to finish a send within it: give the email back unsent.
            log.warn("Outbox email {} was not sent: its lease is about to expire", email.id());
            discardToken(prepared);
            transaction.executeWithoutResult(status ->
                    outbox.reschedule(email.id(), lease, clock.instant(), "LEASE_SHORT", false));
            return true;
        }
        DeliveryResult result = sender.send(prepared.message());
        transaction.executeWithoutResult(status -> complete(email, lease, prepared, result));
        return true;
    }

    /**
     * Step 2: checks ownership and need, and issues the link token. Returns {@code null} when nothing is to
     * be sent (lease lost, skipped, deferred).
     */
    private Prepared prepare(OutboxEmail email, UUID lease) {
        OutboxKind kind = OutboxKind.valueOf(email.kind());
        Optional<AccountSummary> account = email.userId() == null ? Optional.empty() : accounts.findAccount(email.userId());
        String address = kind == OutboxKind.REGISTRATION_LINK ? email.email() : account.map(AccountSummary::email).orElse(null);
        if (address != null) {
            // Serialises this issue with uses of the address's links (EmailVerificationService).
            tokens.lockAddress(address);
        }
        Instant now = clock.instant();
        if (outbox.lockOwned(email.id(), lease, now).isEmpty()) {
            log.warn("Outbox email {}: lease lost before preparing; another worker owns it", email.id());
            return null;
        }
        if (kind != OutboxKind.REGISTRATION_LINK) {
            // Read again under the advisory lock: a verification may have completed meanwhile.
            account = accounts.findAccount(email.userId());
        }
        String skip = skipReason(kind, address, account);
        if (skip != null) {
            outbox.markSkipped(email.id(), lease, now, skip);
            log.info("Outbox email {} skipped ({})", email.id(), skip);
            return null;
        }
        EmailLanguage language = EmailLanguage.valueOf(email.language());
        if (kind == OutboxKind.ACCOUNT_EXISTS) {
            return new Prepared(emails.accountExists(address, language, account.get().displayName(), links.login()), null);
        }
        TokenPurpose purpose = kind == OutboxKind.REGISTRATION_LINK ? TokenPurpose.REGISTRATION : TokenPurpose.VERIFICATION;
        if (tokens.countActive(address, purpose.name(), now) >= properties.maxActiveTokens()) {
            Instant capacity = tokens.earliestActiveExpiry(address, purpose.name(), now).orElse(now);
            outbox.reschedule(email.id(), lease, capacity, "LINK_LIMIT", false);
            log.info("Outbox email {} deferred: the address has the maximum of active links", email.id());
            return null;
        }
        VerificationTokens.Generated token = VerificationTokens.generate();
        UUID tokenId = UUID.randomUUID();
        tokens.insert(tokenId, purpose.name(), address, account.map(AccountSummary::id).orElse(null), email.id(),
                token.hash(), now, now.plus(properties.tokenTtl()));
        EmailMessage message = kind == OutboxKind.REGISTRATION_LINK
                ? emails.registrationLink(address, language, links.completeRegistration(token.token()))
                : emails.verificationLink(address, language, account.get().displayName(), links.verifyEmail(token.token()));
        return new Prepared(message, tokenId);
    }

    private String skipReason(OutboxKind kind, String address, Optional<AccountSummary> account) {
        return switch (kind) {
            case REGISTRATION_LINK -> {
                if (!registration.enabled()) {
                    yield "REGISTRATION_CLOSED";
                }
                yield accounts.findAccount(address).isPresent() ? "ACCOUNT_EXISTS" : null;
            }
            case VERIFICATION_LINK -> account.filter(a -> a.active() && a.needsEmailVerification()).isPresent()
                    ? null : "NOT_NEEDED";
            case ACCOUNT_EXISTS -> account.filter(AccountSummary::active).isPresent() ? null : "NOT_NEEDED";
        };
    }

    /** Step 4. */
    private void complete(OutboxEmail email, UUID lease, Prepared prepared, DeliveryResult result) {
        Instant now = clock.instant();
        switch (result) {
            case DeliveryResult.Sent sent -> {
                if (outbox.markSent(email.id(), lease, now, sent.messageId()) == 0) {
                    log.warn("Outbox email {} was sent, but its lease had been taken over; the result was not recorded",
                            email.id());
                } else {
                    log.info("Outbox email {} sent ({})", email.id(), prepared.message().tag());
                }
            }
            case DeliveryResult.NotSent notSent -> {
                // Certainly not delivered: its link can never be used.
                discardToken(prepared);
                if (notSent.retryable()) {
                    retryOrFail(email, lease, notSent.code());
                } else {
                    record(outbox.markFailed(email.id(), lease, now, notSent.code()), email);
                    log.error("Outbox email {} failed permanently ({})", email.id(), notSent.code());
                }
            }
            case DeliveryResult.Uncertain uncertain -> retryOrFail(email, lease, uncertain.code());
        }
    }

    private void retryOrFail(OutboxEmail email, UUID lease, String code) {
        Instant now = clock.instant();
        Instant next = now.plus(BACKOFF[Math.min(Math.max(email.attempts(), 1), BACKOFF.length) - 1]);
        boolean expired = !next.isBefore(email.createdAt().plus(properties.tokenTtl()));
        if (email.attempts() >= properties.outbox().maxAttempts() || expired) {
            transaction.executeWithoutResult(status -> record(outbox.markFailed(email.id(), lease, now, code), email));
            log.error("Outbox email {} given up after {} attempts ({})", email.id(), email.attempts(), code);
        } else {
            transaction.executeWithoutResult(status -> record(outbox.reschedule(email.id(), lease, next, code, true), email));
            log.info("Outbox email {} will be retried at {} ({})", email.id(), next, code);
        }
    }

    private void discardToken(Prepared prepared) {
        if (prepared.tokenId() != null) {
            transaction.executeWithoutResult(status -> tokens.delete(prepared.tokenId()));
        }
    }

    private static void record(int updated, OutboxEmail email) {
        if (updated == 0) {
            log.warn("Outbox email {}: lease taken over by another worker; this result was not recorded", email.id());
        }
    }

    /**
     * Deletes finished outbox rows (they hold addresses) and long-expired link hashes. Hourly; on several
     * instances the runs simply overlap.
     */
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void deleteOldRows() {
        Instant now = clock.instant();
        VerificationProperties.Outbox settings = properties.outbox();
        int rows = outbox.deleteFinished(now.minus(settings.completedRetention()), now.minus(settings.failedRetention()));
        int expired = tokens.deleteExpiredBefore(now.minus(settings.tokenRetention()));
        log.debug("Deleted {} finished outbox rows and {} expired link hashes", rows, expired);
    }

    /** An email ready to send and the id of its link token ({@code null} for a notice without link). */
    private record Prepared(EmailMessage message, UUID tokenId) {
    }
}
