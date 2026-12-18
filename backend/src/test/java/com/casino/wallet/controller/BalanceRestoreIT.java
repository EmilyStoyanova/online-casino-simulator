package com.casino.wallet.controller;

import static com.casino.SessionCookies.cookie;
import static com.casino.SessionCookies.sessionCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import com.casino.Concurrency;
import com.casino.ReadOnlyScripts;
import com.casino.RealCsrfToken;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.auth.service.MutableClock;
import com.casino.wallet.dto.WalletOperation;
import com.casino.wallet.dto.WalletTransactionType;
import com.casino.wallet.service.WalletService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json31;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The free balance restore ({@code POST /api/v1/wallet/restore}, V16) end to end: only for a low balance, up to
 * the starting balance with one {@code BALANCE_RESTORE} entry, once per UTC day also under concurrent requests,
 * again the next day; the wallet reconciles ({@code verify-wallets.sql}) after every test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, BalanceRestoreIT.Clocks.class})
class BalanceRestoreIT {

    private static final String RESTORE = "/api/v1/wallet/restore";
    private static final String PASSWORD = "correct-horse-battery-3a7d";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private WalletService walletService;

    @Autowired
    private MutableClock clock;

    private TestAccounts accounts;
    private RealCsrfToken csrf;
    private UUID player;
    private Cookie session;

    @BeforeEach
    void setUp() throws Exception {
        accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        csrf = RealCsrfToken.fetch(mockMvc);
        player = accounts.activePlayerWithWallet("restore@example.com", PASSWORD, walletService);
        session = signIn("restore@example.com");
    }

    @AfterEach
    void reconcileAndReset() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(ReadOnlyScripts.run(connection, "verify-wallets.sql").get(0)).as("verify-wallets.sql").isEqualTo("0,0,0,0");
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void aLowBalanceIsRestoredToTheStartingBalanceOnceADayAndAgainTheNextDay() throws Exception {
        assertThat(wallet().path("restoreAvailable").asBoolean()).isFalse();
        assertThat(restore().getStatus()).isEqualTo(409);

        spend(930);
        assertThat(wallet().path("restoreAvailable").asBoolean()).isTrue();
        MockHttpServletResponse restored = restore();
        assertThat(restored.getStatus()).as(content(restored)).isEqualTo(200);
        assertThat(json(restored).path("balance").asLong()).isEqualTo(1000);
        assertThat(json(restored).path("restoreAvailable").asBoolean()).isFalse();
        assertThat(restoreEntries()).containsExactly("930");

        // Spent again on the same day: no second restore today, with Retry-After until the next UTC day.
        spend(950);
        assertThat(wallet().path("restoreAvailable").asBoolean()).isFalse();
        MockHttpServletResponse again = restore();
        assertThat(again.getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(again.getHeader("Retry-After"))).isBetween(1L, 86_400L);
        assertThat(json(again).path("code").asText()).isEqualTo("TOO_MANY_ATTEMPTS");

        clock.advance(Duration.ofDays(1));
        // A day later the session has passed its 12-hour lifetime (the same clock): sign in again.
        session = signIn("restore@example.com");
        assertThat(wallet().path("restoreAvailable").asBoolean()).isTrue();
        assertThat(restore().getStatus()).isEqualTo(200);
        assertThat(restoreEntries()).containsExactly("930", "950");
        assertThat(wallet().path("balance").asLong()).isEqualTo(1000);
    }

    @Test
    void concurrentRestoresCreditOnce() throws Exception {
        spend(1000);

        List<Integer> statuses = Concurrency.runTogether(8, () -> restore().getStatus());

        assertThat(statuses).containsOnlyOnce(200).filteredOn(status -> status != 200).containsOnly(429);
        assertThat(restoreEntries()).containsExactly("1000");
        assertThat(walletService.getBalance(player)).isEqualTo(1000);
    }

    @Test
    void theCsrfTokenAndThePlayerRoleAreRequiredAndNothingChangesWithoutThem() throws Exception {
        spend(950);
        assertThat(mockMvc.perform(post(RESTORE).cookie(session)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(post(RESTORE).with(csrf)).andReturn().getResponse().getStatus()).isEqualTo(401);
        accounts.activeAdministrator("admin@example.com", PASSWORD);
        assertThat(mockMvc.perform(post(RESTORE).cookie(signIn("admin@example.com")).with(csrf)).andReturn().getResponse()
                .getStatus()).isEqualTo(403);
        assertThat(restoreEntries()).isEmpty();
        assertThat(walletService.getBalance(player)).isEqualTo(50);
    }

    private void spend(long amount) {
        walletService.debit(player, new WalletOperation(WalletTransactionType.ROULETTE_STAKE, amount, "stake-" + UUID.randomUUID(), null));
    }

    private List<String> restoreEntries() {
        return jdbcTemplate.queryForList("""
                SELECT t.amount::text FROM wallet_transactions t JOIN wallets w ON w.id = t.wallet_id
                 WHERE w.user_id = ? AND t.type = 'BALANCE_RESTORE' ORDER BY t.id""", String.class, player);
    }

    private MockHttpServletResponse restore() throws Exception {
        return mockMvc.perform(post(RESTORE).cookie(session).with(csrf)).andReturn().getResponse();
    }

    private JsonNode wallet() throws Exception {
        return json(mockMvc.perform(get("/api/v1/wallet").cookie(session)).andReturn().getResponse());
    }

    private Cookie signIn(String email) throws Exception {
        MockHttpServletResponse login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}").with(csrf)
                .with(request -> {
                    request.setRemoteAddr("192.0.2.140");
                    return request;
                })).andReturn().getResponse();
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        return cookie(sessionCookie(login));
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Clocks {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(Instant.now());
        }
    }
}
