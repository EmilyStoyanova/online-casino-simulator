package com.casino.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import com.casino.auth.exception.InvalidCredentialsException;
import com.casino.auth.exception.TooManyAttemptsException;
import com.casino.auth.repository.EmailOutboxRepository;
import com.casino.auth.repository.EmailVerificationTokenRepository;
import com.casino.auth.repository.UserSessionRepository;
import com.casino.user.dto.AccountSummary;
import com.casino.user.dto.UserCredentials;
import com.casino.user.dto.UserRole;
import com.casino.user.exception.AccountNotFoundException;
import com.casino.user.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Self-service deletion of a player's account (V13, {@code POST /api/v1/users/me/deletion}).
 *
 * <ol>
 *   <li>The current password is checked first, with the login counters (account + IP, IP): guessing it here
 *       counts as failed logins, and a wrong password is {@code 401 INVALID_CREDENTIALS}.</li>
 *   <li>One transaction locks the account row and replaces its address, display name and password, removes
 *       its interests and last login, sets status {@code DELETED}, deletes its email links and outbox rows
 *       (also those addressed to the former address) and every stored session of the user on every
 *       device. A concurrent second deletion finds the account deleted ({@code 401}).</li>
 *   <li>The caller then ends the current session and deletes its cookies.</li>
 * </ol>
 *
 * <p>The wallet, its ledger, the roulette rounds and the quiz submissions are kept unchanged (append-only,
 * referenced with {@code ON DELETE RESTRICT}): they stay linked to the account id. That is
 * pseudonymisation, not anonymisation; see {@code docs/plans/legal-compliance.md}.
 */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAccountService accounts;
    private final PasswordEncoder passwordEncoder;
    private final AuthThrottleService throttle;
    private final ThrottleKeys throttleKeys;
    private final EmailVerificationTokenRepository tokens;
    private final EmailOutboxRepository outbox;
    private final UserSessionRepository sessions;
    private final TransactionTemplate transaction;

    public AccountDeletionService(UserAccountService accounts, PasswordEncoder passwordEncoder, AuthThrottleService throttle,
                                  ThrottleKeys throttleKeys, EmailVerificationTokenRepository tokens,
                                  EmailOutboxRepository outbox, UserSessionRepository sessions,
                                  PlatformTransactionManager transactionManager) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
        this.throttleKeys = throttleKeys;
        this.tokens = tokens;
        this.outbox = outbox;
        this.sessions = sessions;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Deletes the signed-in player's account.
     *
     * @param userId   the session's user id
     * @param password the current password, as entered
     * @param clientIp the client address used for throttling ({@code request.getRemoteAddr()})
     * @throws TooManyAttemptsException    if the login counters of the account or the IP are exhausted
     * @throws InvalidCredentialsException if the password is wrong
     * @throws AccountNotFoundException    if the account does not exist, is not an active player, was deleted
     *                                     or its password changed meanwhile
     */
    public void deleteAccount(UUID userId, String password, String clientIp) {
        AccountSummary account = accounts.findAccount(userId).filter(AccountSummary::active)
                .filter(found -> found.role() == UserRole.PLAYER).orElseThrow(AccountNotFoundException::new);
        UserCredentials credentials = accounts.findCredentials(userId).orElseThrow(AccountNotFoundException::new);

        ThrottleKey accountIp = throttleKeys.loginAccountIp(account.email(), clientIp);
        ThrottleKey ip = throttleKeys.loginIp(clientIp);
        throttle.checkAllowed(accountIp, ip);
        if (password.getBytes(StandardCharsets.UTF_8).length > LoginService.MAX_PASSWORD_BYTES
                || !passwordEncoder.matches(password, credentials.passwordHash())) {
            throttle.recordFailure(accountIp, ip);
            throw new InvalidCredentialsException();
        }
        String unusableHash = passwordEncoder.encode(randomSecret());

        Optional<String> deleted = transaction.execute(status -> {
            Optional<String> formerEmail = accounts.deleteAccount(userId, credentials.passwordHash(), unusableHash);
            formerEmail.ifPresent(email -> {
                tokens.deleteForAccount(userId, email);
                outbox.deleteForAccount(userId, email);
                sessions.deleteAll(userId);
            });
            return formerEmail;
        });
        if (deleted == null || deleted.isEmpty()) {
            throw new AccountNotFoundException();
        }
        throttle.reset(accountIp);
        log.info("Account {} deleted by its owner", userId);
    }

    /** 32 random bytes: the stored hash belongs to a secret nobody knows, so no password can match it. */
    private static String randomSecret() {
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        return Base64.getEncoder().encodeToString(secret);
    }
}
