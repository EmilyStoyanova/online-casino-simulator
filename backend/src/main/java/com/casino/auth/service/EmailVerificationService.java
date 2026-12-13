package com.casino.auth.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.casino.auth.config.RegistrationProperties;
import com.casino.auth.dto.CompleteRegistrationRequest;
import com.casino.auth.dto.ConfirmEmailVerificationRequest;
import com.casino.auth.dto.EmailLanguage;
import com.casino.auth.dto.PasswordPolicyValidator;
import com.casino.auth.dto.ResendEmailVerificationRequest;
import com.casino.auth.exception.AccountSetupInvalidException;
import com.casino.auth.exception.InvalidCredentialsException;
import com.casino.auth.exception.RegistrationDisabledException;
import com.casino.auth.exception.TooManyAttemptsException;
import com.casino.auth.exception.VerificationLinkInvalidException;
import com.casino.auth.exception.VerificationLinkUsedException;
import com.casino.auth.repository.EmailOutboxRepository;
import com.casino.auth.repository.EmailVerificationTokenRepository;
import com.casino.auth.repository.StoredVerificationToken;
import com.casino.common.exception.FieldViolation;
import com.casino.user.dto.AccountSummary;
import com.casino.user.dto.EmailVerificationResult;
import com.casino.user.dto.NewAccount;
import com.casino.user.dto.UserCredentials;
import com.casino.user.dto.UserProfileResponse;
import com.casino.user.exception.EmailAlreadyRegisteredException;
import com.casino.user.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Uses of emailed links and requests for new ones. <b>No operation here creates a session</b>: only
 * login does ({@code LoginService}), so a link, used or not, never signs anyone in.
 *
 * <p>Using a link: the token is hashed and looked up; BCrypt work (hashing a new password, checking the
 * current one) happens before any lock. Then, in one transaction, under the address's advisory lock (the
 * same lock the outbox worker takes to issue a link) and with the token row locked, everything is checked
 * again: existence, purpose, consumption, expiry, the account's state and, for registrations, that
 * registration is open. Only then is the account created or verified and every active link of the
 * address consumed. Concurrent uses of the same or sibling links are therefore applied one after the
 * other: one succeeds, the others see the link as used ({@code 409}).
 */
@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    private final EmailVerificationTokenRepository tokens;
    private final EmailOutboxRepository outbox;
    private final UserAccountService accounts;
    private final PasswordEncoder passwordEncoder;
    private final AuthThrottleService throttle;
    private final ThrottleKeys throttleKeys;
    private final RegistrationProperties registration;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public EmailVerificationService(EmailVerificationTokenRepository tokens, EmailOutboxRepository outbox,
                                    UserAccountService accounts, PasswordEncoder passwordEncoder,
                                    AuthThrottleService throttle, ThrottleKeys throttleKeys,
                                    RegistrationProperties registration, PlatformTransactionManager transactionManager,
                                    Clock clock) {
        this.tokens = tokens;
        this.outbox = outbox;
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
        this.throttleKeys = throttleKeys;
        this.registration = registration;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * Completes a registration: creates the verified player account (and, through {@code UserRegistered},
     * its wallet) with the password, display name and 18+ confirmation chosen now.
     *
     * @return the address of the new account
     * @throws RegistrationDisabledException    while registration is closed
     * @throws TooManyAttemptsException         above the link-use limit of the client IP
     * @throws VerificationLinkInvalidException unknown, expired or other-purpose token
     * @throws VerificationLinkUsedException    the link was used, or the address has an account meanwhile
     * @throws AccountSetupInvalidException     the password equals the address
     */
    public String completeRegistration(CompleteRegistrationRequest request, String clientIp) {
        requireOpen();
        throttle.acquire(throttleKeys.verifyIp(clientIp));
        byte[] hash = VerificationTokens.hash(request.token());
        StoredVerificationToken token = tokens.findByHash(hash)
                .filter(found -> TokenPurpose.REGISTRATION.name().equals(found.purpose()))
                .orElseThrow(VerificationLinkInvalidException::new);
        checkUsable(token);
        if (PasswordPolicyValidator.matches(request.password(), token.email())) {
            throw new AccountSetupInvalidException(List.of(new FieldViolation("password", PasswordPolicyValidator.EQUALS_EMAIL)));
        }
        String passwordHash = passwordEncoder.encode(request.password());

        Outcome outcome;
        UserProfileResponse[] created = new UserProfileResponse[1];
        try {
            outcome = transaction.execute(status -> {
                tokens.lockAddress(token.email());
                Instant now = clock.instant();
                Optional<StoredVerificationToken> locked = tokens.findByHashForUpdate(hash);
                Outcome check = recheck(locked, TokenPurpose.REGISTRATION, now);
                if (check != Outcome.OK) {
                    return check;
                }
                if (!registration.enabled()) {
                    return Outcome.REGISTRATION_CLOSED;
                }
                if (accounts.findAccount(token.email()).isPresent()) {
                    // The address got an account meanwhile (another link or path): this link is spent.
                    tokens.consumeAll(token.email(), TokenPurpose.REGISTRATION.name(), now);
                    return Outcome.USED;
                }
                created[0] = accounts.createAccount(new NewAccount(token.email(), passwordHash, request.displayName(),
                        Boolean.TRUE.equals(request.adultConfirmed()),
                        Boolean.TRUE.equals(request.termsAccepted()) && Boolean.TRUE.equals(request.privacyAcknowledged())));
                tokens.consumeAll(token.email(), TokenPurpose.REGISTRATION.name(), now);
                return Outcome.OK;
            });
        } catch (EmailAlreadyRegisteredException ex) {
            // Created concurrently by another path; the transaction was rolled back.
            outcome = Outcome.USED;
        }
        raise(outcome);
        log.info("Registration completed: player account {} created", created[0].id());
        return created[0].email();
    }

    /**
     * Verifies the address of an existing player account with its current password.
     *
     * @throws TooManyAttemptsException         above the link-use limit or a login limit
     * @throws VerificationLinkInvalidException unknown, expired or other-purpose token, or an account that
     *                                          cannot be verified (disabled, administrator, other address)
     * @throws VerificationLinkUsedException    the link was used, or the address is verified already
     * @throws InvalidCredentialsException      wrong password (the link stays valid)
     */
    public void confirmEmail(ConfirmEmailVerificationRequest request, String clientIp) {
        throttle.acquire(throttleKeys.verifyIp(clientIp));
        byte[] hash = VerificationTokens.hash(request.token());
        StoredVerificationToken token = tokens.findByHash(hash)
                .filter(found -> TokenPurpose.VERIFICATION.name().equals(found.purpose()))
                .orElseThrow(VerificationLinkInvalidException::new);
        checkUsable(token);
        UserCredentials credentials = accounts.findCredentials(token.email())
                .filter(found -> found.id().equals(token.userId()))
                .filter(UserCredentials::active)
                .orElseThrow(VerificationLinkInvalidException::new);

        // The same counters as login: guessing the password through a link counts as failed logins.
        ThrottleKey accountIp = throttleKeys.loginAccountIp(token.email(), clientIp);
        ThrottleKey ip = throttleKeys.loginIp(clientIp);
        throttle.checkAllowed(accountIp, ip);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > LoginService.MAX_PASSWORD_BYTES
                || !passwordEncoder.matches(request.password(), credentials.passwordHash())) {
            throttle.recordFailure(accountIp, ip);
            throw new InvalidCredentialsException();
        }

        Outcome outcome = transaction.execute(status -> {
            tokens.lockAddress(token.email());
            Instant now = clock.instant();
            Outcome check = recheck(tokens.findByHashForUpdate(hash), TokenPurpose.VERIFICATION, now);
            if (check != Outcome.OK) {
                return check;
            }
            // Locks the account row: status, role, address and password hash are checked under the lock.
            EmailVerificationResult result = accounts.verifyEmail(token.userId(), token.email(), credentials.passwordHash());
            return switch (result) {
                case VERIFIED -> {
                    tokens.consumeAll(token.email(), TokenPurpose.VERIFICATION.name(), now);
                    yield Outcome.OK;
                }
                case ALREADY_VERIFIED -> {
                    tokens.consumeAll(token.email(), TokenPurpose.VERIFICATION.name(), now);
                    yield Outcome.USED;
                }
                case NOT_ELIGIBLE -> Outcome.INVALID;
                case CREDENTIALS_CHANGED -> Outcome.WRONG_PASSWORD;
            };
        });
        raise(outcome);
        throttle.reset(accountIp);
        log.info("Email address verified for account {}", token.userId());
    }

    /**
     * Whether a registration link can be used now, so that the page can show its state before the user
     * fills in the form. <b>Read-only</b>: nothing is locked, consumed or created, and no session is
     * started. The answer is a hint; {@link #completeRegistration} checks everything again under the lock.
     * Counts towards the same link-use limit per client IP as a completion.
     *
     * @throws RegistrationDisabledException    while registration is closed
     * @throws TooManyAttemptsException         above the link-use limit of the client IP
     * @throws VerificationLinkInvalidException unknown, expired or other-purpose token
     * @throws VerificationLinkUsedException    the link was used, or the address has an account meanwhile
     */
    public void checkRegistrationLink(String token, String clientIp) {
        requireOpen();
        throttle.acquire(throttleKeys.verifyIp(clientIp));
        StoredVerificationToken found = tokens.findByHash(VerificationTokens.hash(token))
                .filter(stored -> TokenPurpose.REGISTRATION.name().equals(stored.purpose()))
                .orElseThrow(VerificationLinkInvalidException::new);
        checkUsable(found);
        if (accounts.findAccount(found.email()).isPresent()) {
            throw new VerificationLinkUsedException();
        }
    }

    /**
     * Whether an email verification link can be used now (the password is checked only by
     * {@link #confirmEmail}). <b>Read-only</b>, like {@link #checkRegistrationLink}; counts towards the
     * link-use limit per client IP, not towards the login limits.
     *
     * @throws TooManyAttemptsException         above the link-use limit of the client IP
     * @throws VerificationLinkInvalidException unknown, expired or other-purpose token, or an account that
     *                                          cannot be verified (disabled, administrator, other address)
     * @throws VerificationLinkUsedException    the link was used, or the address is verified already
     */
    public void checkVerificationLink(String token, String clientIp) {
        throttle.acquire(throttleKeys.verifyIp(clientIp));
        StoredVerificationToken found = tokens.findByHash(VerificationTokens.hash(token))
                .filter(stored -> TokenPurpose.VERIFICATION.name().equals(stored.purpose()))
                .orElseThrow(VerificationLinkInvalidException::new);
        checkUsable(found);
        AccountSummary account = accounts.findAccount(found.email())
                .filter(summary -> summary.id().equals(found.userId()))
                .filter(AccountSummary::active)
                .orElseThrow(VerificationLinkInvalidException::new);
        if (!account.needsEmailVerification()) {
            // A verified player has used a link already; an administrator is never verified by a link.
            throw account.emailVerified() ? new VerificationLinkUsedException() : new VerificationLinkInvalidException();
        }
    }

    /**
     * Queues a new link when the address needs one; the same result for every address.
     *
     * @throws TooManyAttemptsException above the client IP's or the address's limit
     */
    public void resend(ResendEmailVerificationRequest request, String clientIp) {
        throttle.acquire(throttleKeys.resendIp(clientIp));
        throttle.acquire(throttleKeys.emailRecipient(request.email()));
        String email = UserAccountService.normalizeEmail(request.email());
        String language = EmailLanguage.orDefault(request.language()).name();
        Instant now = clock.instant();
        Optional<AccountSummary> account = accounts.findAccount(email);
        if (account.isEmpty()) {
            if (registration.enabled()) {
                outbox.enqueueRegistrationLink(email, language, now);
            }
        } else if (account.get().active() && account.get().needsEmailVerification()) {
            outbox.enqueueForAccount(OutboxKind.VERIFICATION_LINK.name(), account.get().id(), language, now);
        }
    }

    /** Early answer before any work; everything is checked again under the lock. */
    private void checkUsable(StoredVerificationToken token) {
        if (token.consumed()) {
            throw new VerificationLinkUsedException();
        }
        if (token.expiredAt(clock.instant())) {
            throw new VerificationLinkInvalidException();
        }
    }

    private static Outcome recheck(Optional<StoredVerificationToken> locked, TokenPurpose purpose, Instant now) {
        if (locked.isEmpty() || !purpose.name().equals(locked.get().purpose())) {
            // Deleted meanwhile (e.g. its email was certainly not sent) or another purpose.
            return Outcome.INVALID;
        }
        if (locked.get().consumed()) {
            return Outcome.USED;
        }
        return locked.get().expiredAt(now) ? Outcome.INVALID : Outcome.OK;
    }

    private static void raise(Outcome outcome) {
        switch (outcome) {
            case OK -> {
            }
            case INVALID -> throw new VerificationLinkInvalidException();
            case USED -> throw new VerificationLinkUsedException();
            case REGISTRATION_CLOSED -> throw new RegistrationDisabledException();
            case WRONG_PASSWORD -> throw new InvalidCredentialsException();
        }
    }

    private void requireOpen() {
        if (!registration.enabled()) {
            throw new RegistrationDisabledException();
        }
    }

    private enum Outcome {
        OK, INVALID, USED, REGISTRATION_CLOSED, WRONG_PASSWORD
    }
}
