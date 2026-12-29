package com.casino.user.controller;

import static com.casino.SessionCookies.cookie;
import static com.casino.SessionCookies.sessionCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;

import com.casino.EmailFlow;
import com.casino.RealCsrfToken;
import com.casino.RecordingEmailSender;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.auth.service.EmailOutboxWorker;
import com.casino.common.exception.ProblemCode;
import com.casino.contract.OpenApiContract;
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
 * Acceptance of the Terms of Use and acknowledgement of the Privacy Policy (V13) end to end: required and
 * recorded at registration, required once from existing players before the protected features, never asked
 * again for unchanged versions; profile, deletion, sign-out and public operations stay open.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LegalAcceptanceIT {

    private static final String PASSWORD = "correct-horse-battery-5d2a";
    private static final String ACCEPT = "/api/v1/users/me/legal-acceptance";
    private static final OpenApiContract CONTRACT = OpenApiContract.load();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
    void deleteRows() {
        testDatabase.reset();
    }

    @Test
    void registrationRequiresBothSeparateConfirmationsAndRecordsTheCurrentVersions() throws Exception {
        EmailFlow flow = new EmailFlow(mockMvc, worker, mail);
        assertThat(flow.register("new@example.com", "192.0.2.90").getStatus()).isEqualTo(202);
        String token = flow.deliverToken("new@example.com");

        // Both must be true, each reported for its own field; nothing is created.
        MockHttpServletResponse missing = flow.post(EmailFlow.COMPLETE, """
                {"token":"%s","password":"%s","displayName":"Newbie","adultConfirmed":true,"termsAccepted":false}"""
                .formatted(token, PASSWORD), "192.0.2.90");
        expectProblem(missing, ProblemCode.VALIDATION_FAILED);
        assertThat(content(missing)).contains("termsAccepted", "privacyAcknowledged");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class)).isZero();

        assertThat(flow.complete(token, PASSWORD, "Newbie", "192.0.2.90").getStatus()).isEqualTo(201);
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT terms_version, terms_accepted_at, privacy_version, "
                + "privacy_acknowledged_at, created_at FROM users WHERE email = 'new@example.com'");
        assertThat(row.get("terms_version")).isEqualTo(TestAccounts.TERMS_VERSION);
        assertThat(row.get("privacy_version")).isEqualTo(TestAccounts.PRIVACY_VERSION);
        assertThat((Timestamp) row.get("terms_accepted_at")).isEqualTo((Timestamp) row.get("privacy_acknowledged_at"));
        assertThat(row.get("terms_accepted_at")).isNotNull();

        Cookie session = signIn("new@example.com");
        assertThat(json(expectOk(get("/api/v1/users/me").cookie(session))).path("legalAcceptanceRequired").asBoolean()).isFalse();
        expectOk(get("/api/v1/wallet").cookie(session));
    }

    @Test
    void anExistingPlayerMustAcceptOnceBeforeTheProtectedFeaturesWhileProfileAndSignOutStayOpen() throws Exception {
        UUID alice = accounts.activePlayerWithWallet("alice@example.com", PASSWORD, walletService);
        accounts.withoutLegalAcceptance(alice);
        Cookie session = signIn("alice@example.com");

        assertThat(json(expectOk(get("/api/v1/users/me").cookie(session))).path("legalAcceptanceRequired").asBoolean()).isTrue();
        expectProblem(perform(get("/api/v1/wallet").cookie(session)), ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);
        expectProblem(perform(get("/api/v1/wallet/transactions").cookie(session)), ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);
        expectProblem(perform(get("/api/v1/learning/quizzes").cookie(session)), ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);
        expectProblem(perform(post("/api/v1/games/roulette/spins").cookie(session).with(csrf)
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bets\":[{\"category\":\"RED_BLACK\",\"selection\":\"RED\",\"amount\":10}]}")),
                ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);
        // Still open: correcting the profile, the interest catalogue, the system status.
        expectOk(patch("/api/v1/users/me").cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Alice B\"}"));
        expectOk(get("/api/v1/interests").cookie(session));
        expectOk(get("/api/v1/system/status").cookie(session));

        // Two separate confirmations, both true.
        expectProblem(perform(post(ACCEPT).cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"termsAccepted\":true,\"privacyAcknowledged\":false}")), ProblemCode.VALIDATION_FAILED);
        expectProblem(perform(post(ACCEPT).cookie(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"termsAccepted\":true,\"privacyAcknowledged\":true}")), ProblemCode.CSRF_TOKEN_INVALID);
        JsonNode accepted = json(expectOk(accept(session)));
        assertThat(accepted.path("legalAcceptanceRequired").asBoolean()).isFalse();
        assertThat(CONTRACT.validateSchema("UserProfile", accepted.toString())).isEmpty();
        expectOk(get("/api/v1/wallet").cookie(session));

        // Unchanged versions are never asked again: repeating changes nothing, a new login needs nothing.
        Timestamp acceptedAt = acceptedAt(alice);
        expectOk(accept(session));
        assertThat(acceptedAt(alice)).isEqualTo(acceptedAt);
        Cookie later = signIn("alice@example.com");
        assertThat(json(expectOk(get("/api/v1/users/me").cookie(later))).path("legalAcceptanceRequired").asBoolean()).isFalse();
        expectOk(get("/api/v1/wallet").cookie(later));

        assertThat(perform(post("/api/v1/auth/logout").cookie(later).with(csrf)).getStatus()).isEqualTo(204);
    }

    @Test
    void anAcceptanceInOneSessionOpensTheOthersAndAnOlderVersionIsAskedAgain() throws Exception {
        UUID bob = accounts.activePlayerWithWallet("bob@example.com", PASSWORD, walletService);
        accounts.withoutLegalAcceptance(bob);
        Cookie phone = signIn("bob@example.com");
        Cookie laptop = signIn("bob@example.com");
        expectProblem(perform(get("/api/v1/wallet").cookie(laptop)), ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);

        expectOk(accept(phone));
        expectOk(get("/api/v1/wallet").cookie(laptop));

        // An acceptance of an older version does not count: the player is asked again at the next sign-in.
        jdbcTemplate.update("UPDATE users SET terms_version = '2026-01-01' WHERE id = ?", bob);
        Cookie next = signIn("bob@example.com");
        assertThat(json(expectOk(get("/api/v1/users/me").cookie(next))).path("legalAcceptanceRequired").asBoolean()).isTrue();
        expectProblem(perform(get("/api/v1/wallet").cookie(next)), ProblemCode.LEGAL_ACCEPTANCE_REQUIRED);
    }

    @Test
    void administratorsAreExempt() throws Exception {
        UUID admin = accounts.activeAdministrator("admin@example.com", PASSWORD);
        accounts.withoutLegalAcceptance(admin);
        Cookie session = signIn("admin@example.com");

        assertThat(json(expectOk(get("/api/v1/users/me").cookie(session))).path("legalAcceptanceRequired").asBoolean()).isFalse();
        // The player features answer as before for administrators: 403 ACCESS_DENIED, not a legal problem.
        expectProblem(perform(get("/api/v1/wallet").cookie(session)), ProblemCode.ACCESS_DENIED);
        assertThat(json(expectOk(accept(session))).path("legalAcceptanceRequired").asBoolean()).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT terms_version FROM users WHERE id = ?", String.class, admin)).isNull();
    }

    private MockHttpServletRequestBuilder accept(Cookie session) {
        return post(ACCEPT).cookie(session).with(csrf).contentType(MediaType.APPLICATION_JSON)
                .content("{\"termsAccepted\":true,\"privacyAcknowledged\":true}");
    }

    private Timestamp acceptedAt(UUID user) {
        return jdbcTemplate.queryForObject("SELECT terms_accepted_at FROM users WHERE id = ?", Timestamp.class, user);
    }

    private Cookie signIn(String email) throws Exception {
        MockHttpServletResponse login = perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")
                .with(csrf)
                .with(request -> {
                    request.setRemoteAddr("192.0.2.91");
                    return request;
                }));
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        return cookie(sessionCookie(login));
    }

    private MockHttpServletResponse expectOk(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = perform(request);
        assertThat(response.getStatus()).as(content(response)).isEqualTo(200);
        return response;
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static void expectProblem(MockHttpServletResponse response, ProblemCode code) throws Exception {
        String body = content(response);
        assertThat(response.getStatus()).as(body).isEqualTo(code.status().value());
        assertThat(CONTRACT.validateSchema("ProblemDetail", body)).as(body).isEmpty();
        assertThat(json(response).path("code").asText()).as(body).isEqualTo(code.name());
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }
}
