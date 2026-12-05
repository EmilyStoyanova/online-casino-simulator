package com.casino.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.casino.auth.config.RegistrationProperties;
import com.casino.auth.config.ThrottleProperties;
import com.casino.auth.config.ThrottleProperties.Limit;
import com.casino.auth.dto.EmailLanguage;
import com.casino.auth.dto.RegisterRequest;
import com.casino.auth.exception.RegistrationDisabledException;
import com.casino.auth.exception.TooManyAttemptsException;
import com.casino.auth.repository.EmailOutboxRepository;
import com.casino.common.exception.ProblemCode;
import com.casino.user.dto.AccountSummary;
import com.casino.user.dto.UserRole;
import com.casino.user.service.UserAccountService;
import org.junit.jupiter.api.Test;

/** The start of a registration: what is queued for each kind of address, and throttling. */
class RegistrationServiceTest {

    private static final String IP = "203.0.113.7";
    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final RegisterRequest REQUEST = new RegisterRequest("  Alice@Example.com ", EmailLanguage.bg);

    private final AuthThrottleService throttle = mock(AuthThrottleService.class);
    private final ThrottleKeys keys = new ThrottleKeys(new ThrottleProperties(new Limit(5, Duration.ofMinutes(15)),
            new Limit(50, Duration.ofMinutes(15)), new Limit(10, Duration.ofHours(1)), new Limit(5, Duration.ofHours(1)),
            new Limit(20, Duration.ofHours(1)), new Limit(30, Duration.ofHours(1)), null, true));
    private final UserAccountService accounts = mock(UserAccountService.class);
    private final EmailOutboxRepository outbox = mock(EmailOutboxRepository.class);
    private final RegistrationService service = new RegistrationService(throttle, keys, accounts, outbox,
            new RegistrationProperties(true), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void anAttemptIsCountedForTheRegisterScopeOfTheClientIp() {
        service.countAttempt(IP);

        verify(throttle).acquire(keys.registerIp(IP));
        verifyNoInteractions(accounts, outbox);
    }

    @Test
    void aThrottledAttemptIsRejected() {
        doThrow(new TooManyAttemptsException(Duration.ofMinutes(5))).when(throttle).acquire(keys.registerIp(IP));

        assertThatThrownBy(() -> service.countAttempt(IP)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void aNewAddressGetsARegistrationLinkAndNoAccount() {
        when(accounts.findAccount("alice@example.com")).thenReturn(Optional.empty());

        assertThat(service.register(REQUEST)).isEqualTo("alice@example.com");

        verify(throttle).acquire(keys.emailRecipient("alice@example.com"));
        verify(outbox).enqueueRegistrationLink("alice@example.com", "bg", NOW);
        verify(accounts, never()).createAccount(any());
    }

    @Test
    void anActiveAccountGetsANoticeAndTheSameAnswer() {
        UUID id = UUID.randomUUID();
        when(accounts.findAccount("alice@example.com"))
                .thenReturn(Optional.of(new AccountSummary(id, "alice@example.com", "Alice", UserRole.PLAYER, true, true)));

        assertThat(service.register(REQUEST)).isEqualTo("alice@example.com");

        verify(outbox).enqueueForAccount("ACCOUNT_EXISTS", id, "bg", NOW);
        verify(outbox, never()).enqueueRegistrationLink(anyString(), anyString(), any());
    }

    @Test
    void aDisabledAccountGetsNothingButTheSameAnswer() {
        when(accounts.findAccount("alice@example.com")).thenReturn(Optional.of(
                new AccountSummary(UUID.randomUUID(), "alice@example.com", "Alice", UserRole.PLAYER, false, true)));

        assertThat(service.register(REQUEST)).isEqualTo("alice@example.com");

        verifyNoInteractions(outbox);
    }

    @Test
    void englishIsTheDefaultLanguage() {
        when(accounts.findAccount("bob@example.com")).thenReturn(Optional.empty());

        service.register(new RegisterRequest("bob@example.com", null));

        verify(outbox).enqueueRegistrationLink("bob@example.com", "en", NOW);
    }

    @Test
    void theAddressLimitIsCheckedBeforeAnythingIsQueued() {
        doThrow(new TooManyAttemptsException(Duration.ofMinutes(30))).when(throttle)
                .acquire(eq(keys.emailRecipient("alice@example.com")));

        assertThatThrownBy(() -> service.register(REQUEST)).isInstanceOf(TooManyAttemptsException.class);
        verifyNoInteractions(accounts, outbox);
    }

    @Test
    void closedRegistrationRejectsBeforeCountingOrQueueingAnything() {
        RegistrationService closed = new RegistrationService(throttle, keys, accounts, outbox,
                new RegistrationProperties(false), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> closed.countAttempt(IP)).isInstanceOf(RegistrationDisabledException.class)
                .extracting(error -> ((RegistrationDisabledException) error).code())
                .isEqualTo(ProblemCode.REGISTRATION_DISABLED);
        assertThatThrownBy(() -> closed.register(REQUEST)).isInstanceOf(RegistrationDisabledException.class);
        verifyNoInteractions(throttle, accounts, outbox);
    }
}
