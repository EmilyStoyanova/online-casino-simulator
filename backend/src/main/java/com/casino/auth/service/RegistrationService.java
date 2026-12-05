package com.casino.auth.service;

import java.time.Clock;
import java.util.Optional;

import com.casino.auth.config.RegistrationProperties;
import com.casino.auth.dto.EmailLanguage;
import com.casino.auth.dto.RegisterRequest;
import com.casino.auth.exception.RegistrationDisabledException;
import com.casino.auth.exception.TooManyAttemptsException;
import com.casino.auth.repository.EmailOutboxRepository;
import com.casino.user.dto.AccountSummary;
import com.casino.user.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The start of a registration (FR-1 with email verification): throttling and the email to the address.
 * No account, wallet or session is created here; the address owner completes the registration from the
 * emailed link ({@code EmailVerificationService#completeRegistration}).
 *
 * <p>Every registration request is first counted with {@link #countAttempt}, before its body is read
 * and validated (by {@code auth.controller.RegistrationAttemptInterceptor}), then handled by
 * {@link #register}. Both reject the request while registration is closed by configuration
 * ({@link RegistrationProperties}).
 *
 * <p>The answer is the same for every address. What is queued differs, and only the address owner sees
 * it: a registration link for an address without an account, a notice for an active account, nothing for
 * a disabled one. No password is involved, so the work (and the response time) is the same in all cases.
 */
@Service
public class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

    private final AuthThrottleService throttle;
    private final ThrottleKeys throttleKeys;
    private final UserAccountService accounts;
    private final EmailOutboxRepository outbox;
    private final Clock clock;
    private final boolean enabled;

    public RegistrationService(AuthThrottleService throttle, ThrottleKeys throttleKeys, UserAccountService accounts,
                               EmailOutboxRepository outbox, RegistrationProperties properties, Clock clock) {
        this.throttle = throttle;
        this.throttleKeys = throttleKeys;
        this.accounts = accounts;
        this.outbox = outbox;
        this.clock = clock;
        this.enabled = properties.enabled();
        if (!enabled) {
            log.info("Registration is closed (APP_REGISTRATION_ENABLED=false): POST /api/v1/auth/register answers 403");
        }
    }

    /**
     * Counts one registration attempt of {@code clientIp} and rejects it above the limit (AC-1.8).
     * Atomic, so the limit is exact for concurrent requests. Every attempt counts, whether it ends in
     * {@code 202} or {@code 400}. While registration is closed, nothing is counted.
     *
     * @param clientIp {@code request.getRemoteAddr()}: the TCP peer, or the client named by a trusted
     *                 proxy (week-02.md §7.8); never a forwarded header read by the application
     * @throws RegistrationDisabledException if registration is closed
     * @throws TooManyAttemptsException if the client exceeded the registration limit
     */
    public void countAttempt(String clientIp) {
        requireOpen();
        throttle.acquire(throttleKeys.registerIp(clientIp));
    }

    /**
     * Queues the email for a valid request (Bean Validation has passed, and the attempt was counted).
     *
     * @return the normalised address, for the response
     * @throws RegistrationDisabledException if registration is closed
     * @throws TooManyAttemptsException if the address exceeded its limit (counted for every address)
     */
    @Transactional
    public String register(RegisterRequest request) {
        requireOpen();
        throttle.acquire(throttleKeys.emailRecipient(request.email()));
        String email = UserAccountService.normalizeEmail(request.email());
        String language = EmailLanguage.orDefault(request.language()).name();
        Optional<AccountSummary> account = accounts.findAccount(email);
        if (account.isEmpty()) {
            outbox.enqueueRegistrationLink(email, language, clock.instant());
        } else if (account.get().active()) {
            outbox.enqueueForAccount(OutboxKind.ACCOUNT_EXISTS.name(), account.get().id(), language, clock.instant());
        }
        return email;
    }

    private void requireOpen() {
        if (!enabled) {
            throw new RegistrationDisabledException();
        }
    }
}
