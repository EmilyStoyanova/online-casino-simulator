package com.casino.auth.controller;

import static com.casino.SessionCookies.cookie;
import static com.casino.SessionCookies.sessionCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import com.casino.Concurrency;
import com.casino.EmailFlow;
import com.casino.RealCsrfToken;
import com.casino.RecordingEmailSender;
import com.casino.ReadOnlyScripts;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.auth.service.EmailOutboxWorker;
import com.casino.common.exception.ProblemCode;
import com.casino.contract.OpenApiContract;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Self-service account deletion (V13, {@code POST /api/v1/users/me/deletion}) end to end: confirmation,
 * current password and CSRF token; personal data replaced or removed, every session ended, no sign-in
 * possible; the wallet and its ledger unchanged and consistent ({@code verify-wallets.sql} after every
 * test), also under concurrent requests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AccountDeletionIT {

    private static final String DELETION = "/api/v1/users/me/deletion";
    private static final String PASSWORD = "correct-horse-battery-7f3b";
    private static final String DELETE_BODY = "{\"password\":\"" + PASSWORD + "\",\"confirmed\":true}";
    private static final OpenApiContract CONTRACT = OpenApiContract.load();
    private static final AtomicInteger CLIENT = new AtomicInteger(10);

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
    private EmailOutboxWorker worker;

    @Autowired
    private RecordingEmailSender mail;

    private TestAccounts accounts;
    private RealCsrfToken csrf;

    @BeforeEach
    void setUp() throws Exception {
        accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        csrf = RealCsrfToken.fetch(mockMvc);
        mail.reset();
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
    void aPlayerDeletesTheAccountPersonalDataGoesEverySessionEndsAndTheLedgerStays() throws Exception {
        new EmailFlow(mockMvc, worker, mail).registerPlayer("alice@example.com", PASSWORD, "Alice", "192.0.2.100");
        UUID alice = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'alice@example.com'", UUID.class);
        Cookie phone = signIn("alice@example.com");
        Cookie laptop = signIn("alice@example.com");
        expectStatus(patch("/api/v1/users/me").cookie(phone).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"interests\":[\"PROBABILITY\"]}"), 200);
        expectStatus(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/users/me/preferences")
                .cookie(phone).with(csrf).contentType(MediaType.APPLICATION_JSON).content("{\"reducedMotion\":\"ON\",\"soundEnabled\":true}"), 200);
        walletService.debit(alice, new WalletOperation(WalletTransactionType.ROULETTE_STAKE, 25, "stake-1", null));
        String ledgerBefore = ledger(alice);
        assertThat(count("SELECT count(*) FROM email_outbox WHERE email = 'alice@example.com'")).isPositive();
        assertThat(count("SELECT count(*) FROM email_verification_tokens WHERE email = 'alice@example.com'")).isPositive();

        MockHttpServletResponse deleted = perform(post(DELETION).cookie(phone).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content(DELETE_BODY).with(fromClient()));
        assertThat(deleted.getStatus()).as(content(deleted)).isEqualTo(204);
        // The current session's cookie is deleted, as at sign-out.
        assertThat(deleted.getHeaders("Set-Cookie")).anySatisfy(header -> assertThat(header).contains("Max-Age=0"));

        // Every session on every device has ended.
        expectProblem(perform(get("/api/v1/users/me").cookie(phone)), 401);
        expectProblem(perform(get("/api/v1/users/me").cookie(laptop)), 401);
        assertThat(count("SELECT count(*) FROM spring_session WHERE principal_name = '" + alice + "'")).isZero();
        // No sign-in is possible, neither with the former address nor with the placeholder.
        for (String email : List.of("alice@example.com", "deleted-" + alice + "@deleted.invalid")) {
            MockHttpServletResponse login = perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}").with(csrf).with(fromClient()));
            assertThat(json(login).path("code").asText()).as(email).isEqualTo(ProblemCode.INVALID_CREDENTIALS.name());
        }

        // Personal data replaced or removed; the row stays for the ledger.
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT email, display_name, password_hash, status, last_login_at, "
                + "email_verified_at FROM users WHERE id = ?", alice);
        assertThat(row.get("email")).isEqualTo("deleted-" + alice + "@deleted.invalid");
        assertThat(row.get("display_name")).isEqualTo("Deleted player");
        assertThat(passwordEncoder.matches(PASSWORD, (String) row.get("password_hash"))).isFalse();
        assertThat(row.get("status")).isEqualTo("DELETED");
        assertThat(row.get("last_login_at")).isNull();
        assertThat(row.get("email_verified_at")).isNull();
        assertThat(count("SELECT count(*) FROM user_interests WHERE user_id = '" + alice + "'")).isZero();
        assertThat(count("SELECT count(*) FROM user_preferences WHERE user_id = '" + alice + "'")).isZero();
        assertThat(count("SELECT count(*) FROM email_outbox WHERE email = 'alice@example.com' OR user_id = '" + alice + "'")).isZero();
        assertThat(count("SELECT count(*) FROM email_verification_tokens WHERE email = 'alice@example.com' OR user_id = '"
                + alice + "'")).isZero();
        assertThat(count("SELECT count(*) FROM users WHERE email LIKE '%alice%' OR display_name = 'Alice'")).isZero();
        // The wallet and its ledger are unchanged (verify-wallets.sql after the test).
        assertThat(ledger(alice)).isEqualTo(ledgerBefore);

        // The address is free again: a new account can use it.
        accounts.activePlayerWithWallet("alice@example.com", PASSWORD, walletService);
    }

    @Test
    void theDeletionNeedsTheConfirmationThePasswordTheCsrfTokenAndAPlayer() throws Exception {
        UUID bob = accounts.activePlayerWithWallet("bob@example.com", PASSWORD, walletService);
        Cookie session = signIn("bob@example.com");

        expectProblem(perform(post(DELETION).cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + PASSWORD + "\",\"confirmed\":false}")), 400);
        expectProblem(perform(post(DELETION).cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmed\":true}")), 400);
        MockHttpServletResponse wrong = perform(post(DELETION).cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"not-the-password-123\",\"confirmed\":true}").with(fromClient()));
        expectProblem(wrong, 401);
        assertThat(json(wrong).path("code").asText()).isEqualTo(ProblemCode.INVALID_CREDENTIALS.name());
        MockHttpServletResponse noCsrf = perform(post(DELETION).cookie(session).contentType(MediaType.APPLICATION_JSON)
                .content(DELETE_BODY));
        expectProblem(noCsrf, 403);
        assertThat(json(noCsrf).path("code").asText()).isEqualTo(ProblemCode.CSRF_TOKEN_INVALID.name());
        expectProblem(perform(post(DELETION).with(csrf).contentType(MediaType.APPLICATION_JSON).content(DELETE_BODY)), 401);

        // Nothing changed, the session still works.
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, bob)).isEqualTo("ACTIVE");
        expectStatus(get("/api/v1/users/me").cookie(session), 200);

        // Administrators cannot delete themselves here.
        accounts.activeAdministrator("admin@example.com", PASSWORD);
        MockHttpServletResponse admin = perform(post(DELETION).cookie(signIn("admin@example.com")).with(csrf)
                .contentType(MediaType.APPLICATION_JSON).content(DELETE_BODY));
        expectProblem(admin, 403);
        assertThat(json(admin).path("code").asText()).isEqualTo(ProblemCode.ACCESS_DENIED.name());
    }

    @Test
    void aPlayerWhoHasNotAcceptedTheTermsCanStillDeleteTheAccount() throws Exception {
        UUID carol = accounts.activePlayerWithWallet("carol@example.com", PASSWORD, walletService);
        accounts.withoutLegalAcceptance(carol);
        Cookie session = signIn("carol@example.com");

        expectStatus(post(DELETION).cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON).content(DELETE_BODY)
                .with(fromClient()), 204);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, carol)).isEqualTo("DELETED");
    }

    @Test
    void concurrentDeletionsDeleteOnceAndConcurrentWalletChangesStayConsistent() throws Exception {
        UUID dave = accounts.activePlayerWithWallet("dave@example.com", PASSWORD, walletService);
        List<Cookie> sessions = List.of(signIn("dave@example.com"), signIn("dave@example.com"), signIn("dave@example.com"));
        AtomicInteger next = new AtomicInteger();

        // Three deletions from three devices and wallet debits at the same moment.
        List<Concurrency.Outcome<Integer>> outcomes = Concurrency.outcomes(6, () -> {
            int run = next.getAndIncrement();
            if (run < 3) {
                return perform(post(DELETION).cookie(sessions.get(run)).with(csrf).contentType(MediaType.APPLICATION_JSON)
                        .content(DELETE_BODY).with(fromClient())).getStatus();
            }
            walletService.debit(dave, new WalletOperation(WalletTransactionType.ROULETTE_STAKE, 10, "stake-" + run, null));
            return 0;
        });

        assertThat(outcomes).allSatisfy(outcome -> assertThat(outcome.failure()).isNull());
        List<Integer> statuses = outcomes.stream().map(Concurrency.Outcome::result).filter(status -> status != 0).toList();
        assertThat(statuses).containsOnlyOnce(204).doesNotContain(500);
        assertThat(statuses).filteredOn(status -> status != 204).allSatisfy(status -> assertThat(status).isEqualTo(401));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, dave)).isEqualTo("DELETED");
        // All three debits were applied (the wallet does not depend on the account row), and it reconciles.
        assertThat(count("SELECT count(*) FROM wallet_transactions t JOIN wallets w ON w.id = t.wallet_id "
                + "WHERE w.user_id = '" + dave + "' AND t.type = 'ROULETTE_STAKE'")).isEqualTo(3);
    }

    private String ledger(UUID user) {
        return String.join(";", jdbcTemplate.queryForList("""
                SELECT t.type || ':' || t.amount || ':' || t.balance_after FROM wallet_transactions t
                  JOIN wallets w ON w.id = t.wallet_id WHERE w.user_id = ? ORDER BY t.id""", String.class, user)
                + "|" + jdbcTemplate.queryForObject("SELECT balance FROM wallets WHERE user_id = ?", Long.class, user));
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class);
    }

    /** A distinct documentation address per request, so the login counters of one test never block another. */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor fromClient() {
        String address = "198.51.100." + (CLIENT.incrementAndGet() % 250 + 1);
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private Cookie signIn(String email) throws Exception {
        MockHttpServletResponse login = perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}").with(csrf).with(fromClient()));
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        return cookie(sessionCookie(login));
    }

    private void expectStatus(MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse response = perform(request);
        assertThat(response.getStatus()).as(content(response)).isEqualTo(status);
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static void expectProblem(MockHttpServletResponse response, int status) throws Exception {
        String body = content(response);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        assertThat(CONTRACT.validateSchema("ProblemDetail", body)).as(body).isEmpty();
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }
}
