package com.casino.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import com.casino.EmailFlow;
import com.casino.RealCsrfToken;
import com.casino.RecordingEmailSender;
import com.casino.auth.service.EmailOutboxWorker;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.common.exception.ProblemCode;
import com.casino.learning.LearningTestData;
import com.casino.wallet.service.WalletService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json31;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Verifies that the running application implements {@code openapi.yaml}:
 * <ol>
 *   <li>the specification springdoc generates from the controllers is structurally identical to
 *       the contract for all {@code /api/**} paths;</li>
 *   <li>every documented operation responds with a documented status, media type and body;</li>
 *   <li>the contract is served for Swagger UI.</li>
 * </ol>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiContractIT {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String COMPLETE = EmailFlow.COMPLETE;
    private static final String CONFIRM = EmailFlow.CONFIRM;
    private static final String RESEND = EmailFlow.RESEND;
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String LOGOUT = "/api/v1/auth/logout";
    private static final String PROFILE = "/api/v1/users/me";
    private static final String WALLET = "/api/v1/wallet";
    private static final String TRANSACTIONS = "/api/v1/wallet/transactions";
    private static final String SPIN = "/api/v1/games/roulette/spins";
    private static final String HISTORY = "/api/v1/games/roulette/history";

    private final OpenApiContract contract = OpenApiContract.load();

    @LocalServerPort
    private int port;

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
    private RecordingEmailSender mail;

    @Autowired
    private WalletService walletService;

    @Test
    void implementationMatchesContractForAllApiPaths() throws Exception {
        String generated = perform(get("/v3/api-docs")).getContentAsString(StandardCharsets.UTF_8);

        assertThat(contract.differencesTo(OpenApiContract.fromJson(generated), path -> path.startsWith("/api/")))
                .as("Differences between openapi.yaml (contract) and the implementation")
                .isEmpty();
    }

    @Test
    void theDocumentationShowsExactlyTheProductionLedgerTypes() throws Exception {
        // W3-08: the published type is WalletEntryType (contract values only). W4-03: the roulette types
        // are implemented and the retired test-only types appear nowhere.
        String generated = perform(get("/v3/api-docs")).getContentAsString(StandardCharsets.UTF_8);
        String contractFile = perform(get("/openapi.yaml")).getContentAsString(StandardCharsets.UTF_8);

        for (String documentation : new String[] {generated, contractFile}) {
            assertThat(documentation).contains("STARTING_BALANCE", "ROULETTE_STAKE", "ROULETTE_PAYOUT")
                    .doesNotContain("TEST_CREDIT", "TEST_DEBIT");
        }
        assertThat(OpenApiContract.fromJson(generated).spec().getComponents().getSchemas().get("WalletTransactionType").getEnum())
                .map(String::valueOf).containsExactly("STARTING_BALANCE", "ROULETTE_STAKE", "ROULETTE_PAYOUT", "LEARNING_REWARD", "BALANCE_RESTORE", "BLACKJACK_STAKE", "BLACKJACK_PAYOUT");
    }

    @Test
    void everyDocumentedOperationIsVerifiedByThisTest() {
        // A newly implemented operation must also get a runtime check below.
        assertThat(contract.implementedOperations()).containsExactlyInAnyOrder(
                "GET /api/v1/system/status",
                "GET /api/v1/auth/csrf",
                "POST /api/v1/auth/register",
                "POST /api/v1/auth/registration/complete",
                "POST /api/v1/auth/email-verification/confirm",
                "POST /api/v1/auth/email-verification/resend",
                "POST /api/v1/auth/registration/check",
                "POST /api/v1/auth/email-verification/check",
                "POST /api/v1/auth/login",
                "POST /api/v1/auth/logout",
                "GET /api/v1/interests",
                "GET /api/v1/users/me",
                "PATCH /api/v1/users/me",
                "POST /api/v1/users/me/legal-acceptance",
                "POST /api/v1/users/me/deletion",
                "GET /api/v1/users/me/preferences",
                "PUT /api/v1/users/me/preferences",
                "GET /api/v1/wallet",
                "GET /api/v1/wallet/transactions",
                "POST /api/v1/wallet/restore",
                "POST /api/v1/games/roulette/spins",
                "GET /api/v1/games/roulette/history",
                // Runtime checks with every documented status except 503: BlackjackIT.
                "POST /api/v1/games/blackjack/rounds",
                "GET /api/v1/games/blackjack/rounds/active",
                "GET /api/v1/games/blackjack/rounds/{roundId}",
                "POST /api/v1/games/blackjack/rounds/{roundId}/actions",
                "GET /api/v1/games/blackjack/history",
                "GET /api/v1/learning/quizzes",
                "GET /api/v1/learning/quizzes/{quizId}",
                "POST /api/v1/learning/quizzes/{quizId}/submissions",
                "GET /actuator/health",
                "GET /actuator/health/liveness",
                "GET /actuator/health/readiness",
                "GET /actuator/info");
        // Planned operations cannot be verified at runtime (validateResponse rejects them). When one is
        // implemented, its marker is removed and it moves to the list above with a runtime check.
        // The spin designed in W4-02 is implemented in W4-07 (week-04.md §11): none is left.
        assertThat(contract.plannedOperations()).isEmpty();
    }

    @Test
    void profileRespondsAccordingToContract() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO users (email, password_hash, display_name, adult_confirmed_at, email_verified_at)
                VALUES ('profile@example.com', ?, 'Profile', now(), now())""", passwordEncoder.encode("correct-horse-battery"));
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            Cookie session = new Cookie("SESSION", perform(jsonPost(LOGIN,
                    "{\"email\":\"profile@example.com\",\"password\":\"correct-horse-battery\"}", "192.0.2.40").with(csrf))
                    .getCookie("SESSION").getValue());

            assertConformsToContract(PROFILE, get(PROFILE), 401);
            assertConformsToContract(PROFILE, get(PROFILE).cookie(session), 200);
            assertConformsToContract(PROFILE, "PATCH", profilePatch("{\"displayName\":\"Profile B.\"}").cookie(session), 403);
            assertConformsToContract(PROFILE, "PATCH", profilePatch("{\"displayName\":\"Profile B.\"}").with(csrf), 401);
            assertConformsToContract(PROFILE, "PATCH", profilePatch("""
                    {"displayName":"Profile B.","interests":["STATISTICS","PROBABILITY"]}""").cookie(session).with(csrf), 200);
            assertConformsToContract(PROFILE, "PATCH", profilePatch("{\"interests\":[\"ASTROLOGY\"]}").cookie(session).with(csrf), 400);
            assertConformsToContract(PROFILE, "PATCH", profilePatch("{\"displayName\":").cookie(session).with(csrf), 400);
            // 409 CONCURRENT_MODIFICATION: UserProfileControllerTest (contract) and UserProfileServiceIT (detection).

            assertThat(perform(post(LOGOUT).cookie(session).with(csrf)).getStatus()).isEqualTo(204);
            assertConformsToContract(PROFILE, get(PROFILE).cookie(session), 401);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void legalAcceptanceAndAccountDeletionRespondAccordingToContract() throws Exception {
        String accept = "/api/v1/users/me/legal-acceptance";
        String deletion = "/api/v1/users/me/deletion";
        String yes = "{\"termsAccepted\":true,\"privacyAcknowledged\":true}";
        String delete = "{\"password\":\"correct-horse-battery\",\"confirmed\":true}";
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        accounts.withoutLegalAcceptance(accounts.activePlayerWithWallet("legal@example.com", "correct-horse-battery", walletService));
        accounts.activeAdministrator("legal-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            Cookie player = signIn("legal@example.com", csrf);
            // Before the acceptance: the protected operations answer the documented 403.
            assertConformsToContract(WALLET, get(WALLET).cookie(player), 403);
            assertConformsToContract(accept, "POST", jsonPost(accept, yes, "192.0.2.51").with(csrf), 401);
            assertConformsToContract(accept, "POST", jsonPost(accept, yes, "192.0.2.51").cookie(player), 403);
            assertConformsToContract(accept, "POST", jsonPost(accept, "{\"termsAccepted\":true}", "192.0.2.51").cookie(player).with(csrf), 400);
            assertConformsToContract(accept, "POST", jsonPost(accept, yes, "192.0.2.51").cookie(player).with(csrf), 200);

            assertConformsToContract(deletion, "POST", jsonPost(deletion, delete, "192.0.2.52").with(csrf), 401);
            assertConformsToContract(deletion, "POST", jsonPost(deletion, delete, "192.0.2.52").cookie(player), 403);
            assertConformsToContract(deletion, "POST", jsonPost(deletion, "{\"password\":\"x\",\"confirmed\":false}", "192.0.2.52")
                    .cookie(player).with(csrf), 400);
            assertConformsToContract(deletion, "POST", jsonPost(deletion, "{\"password\":\"wrong-password-123\",\"confirmed\":true}",
                    "192.0.2.52").cookie(player).with(csrf), 401);
            assertConformsToContract(deletion, "POST", jsonPost(deletion, delete, "192.0.2.52")
                    .cookie(signIn("legal-admin@example.com", csrf)).with(csrf), 403);
            assertConformsToContract(deletion, "POST", jsonPost(deletion, delete, "192.0.2.52").cookie(player).with(csrf), 204);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void preferencesRespondAccordingToContract() throws Exception {
        String preferences = "/api/v1/users/me/preferences";
        new TestAccounts(jdbcTemplate, passwordEncoder).activePlayerWithWallet("prefs@example.com", "correct-horse-battery", walletService);
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            Cookie player = signIn("prefs@example.com", csrf);
            assertConformsToContract(preferences, get(preferences), 401);
            assertConformsToContract(preferences, get(preferences).cookie(player), 200);
            assertConformsToContract(preferences, "PUT", put(preferences).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reducedMotion\":\"ON\",\"soundEnabled\":true}").cookie(player), 403);
            assertConformsToContract(preferences, "PUT", put(preferences).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reducedMotion\":\"ON\",\"soundEnabled\":true}").with(csrf), 401);
            assertConformsToContract(preferences, "PUT", put(preferences).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reducedMotion\":\"FAST\"}").cookie(player).with(csrf), 400);
            assertConformsToContract(preferences, "PUT", put(preferences).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reducedMotion\":\"ON\",\"soundEnabled\":true}").cookie(player).with(csrf), 200);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void balanceRestoreRespondsAccordingToContract() throws Exception {
        String restore = "/api/v1/wallet/restore";
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        java.util.UUID player = accounts.activePlayerWithWallet("restore@example.com", "correct-horse-battery", walletService);
        accounts.activeAdministrator("restore-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            Cookie session = signIn("restore@example.com", csrf);
            assertConformsToContract(restore, "POST", post(restore).with(csrf), 401);
            assertConformsToContract(restore, "POST", post(restore).cookie(session), 403);
            assertConformsToContract(restore, "POST", post(restore).cookie(signIn("restore-admin@example.com", csrf)).with(csrf), 403);
            assertConformsToContract(restore, "POST", post(restore).cookie(session).with(csrf), 409);
            walletService.debit(player, new com.casino.wallet.dto.WalletOperation(
                    com.casino.wallet.dto.WalletTransactionType.ROULETTE_STAKE, 950, "contract-stake", null));
            assertConformsToContract(restore, "POST", post(restore).cookie(session).with(csrf), 200);
            assertConformsToContract(restore, "POST", post(restore).cookie(session).with(csrf), 429);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void walletRespondsAccordingToContract() throws Exception {
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        accounts.activePlayerWithWallet("wallet@example.com", "correct-horse-battery", walletService);
        accounts.active("no-wallet@example.com", "correct-horse-battery");
        accounts.activeAdministrator("wallet-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            assertConformsToContract(WALLET, get(WALLET), 401);
            MockHttpServletResponse wallet = assertConformsToContract(WALLET, get(WALLET).cookie(signIn("wallet@example.com", csrf)), 200);
            assertThat(wallet.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
            assertConformsToContract(WALLET, get(WALLET).cookie(signIn("wallet-admin@example.com", csrf)), 403);
            // A player without a wallet: a data error, never a wallet created by the read (AC-2.6).
            assertConformsToContract(WALLET, get(WALLET).cookie(signIn("no-wallet@example.com", csrf)), 500);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void rouletteSpinRespondsAccordingToContract() throws Exception {
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        accounts.activePlayerWithWallet("spin@example.com", "correct-horse-battery", walletService);
        accounts.activeAdministrator("spin-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        String bets = "{\"bets\":[{\"category\":\"STRAIGHT\",\"number\":17,\"amount\":10},{\"category\":\"RED_BLACK\",\"color\":\"RED\",\"amount\":20}]}";
        String key = "3f2b8c4e-9d1a-4e7b-8c2f-5a6d7e8f9a0b";
        try {
            Cookie player = signIn("spin@example.com", csrf);
            MockHttpServletResponse played = assertConformsToContract(SPIN, "POST", spin(bets, key).cookie(player).with(csrf), 200);
            assertThat(played.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
            // The replay is the same documented 200.
            assertThat(assertConformsToContract(SPIN, "POST", spin(bets, key).cookie(player).with(csrf), 200)
                    .getContentAsString(StandardCharsets.UTF_8)).isEqualTo(played.getContentAsString(StandardCharsets.UTF_8));
            assertConformsToContract(SPIN, "POST", spin("{\"bets\":[{\"category\":\"STRAIGHT\",\"number\":17,\"amount\":1001}]}",
                    UUID.randomUUID().toString()).cookie(player).with(csrf), 400);
            assertConformsToContract(SPIN, "POST", spin(bets, "1-1-1-1-1").cookie(player).with(csrf), 400);
            assertConformsToContract(SPIN, "POST", spin("{\"bets\":[{\"category\":\"STRAIGHT\",\"number\":17,\"amount\":10.5}]}",
                    UUID.randomUUID().toString()).cookie(player).with(csrf), 400);
            assertConformsToContract(SPIN, "POST", spin(bets, key).with(csrf), 401);
            assertConformsToContract(SPIN, "POST", spin(bets, UUID.randomUUID().toString()).cookie(player), 403);
            assertConformsToContract(SPIN, "POST", spin(bets, UUID.randomUUID().toString())
                    .cookie(signIn("spin-admin@example.com", csrf)).with(csrf), 403);
            // 409: other bets with the used key, and more coins than the wallet holds.
            assertConformsToContract(SPIN, "POST", spin("{\"bets\":[{\"category\":\"STRAIGHT\",\"number\":18,\"amount\":10}]}", key)
                    .cookie(player).with(csrf), 409);
            StringBuilder tenThousand = new StringBuilder("{\"bets\":[");
            for (int n = 1; n <= 10; n++) {
                tenThousand.append(n > 1 ? "," : "").append("{\"category\":\"STRAIGHT\",\"number\":").append(n).append(",\"amount\":1000}");
            }
            assertConformsToContract(SPIN, "POST", spin(tenThousand.append("]}").toString(), UUID.randomUUID().toString())
                    .cookie(player).with(csrf), 409);
            // 503 (lock timeout) and 500: RouletteServiceIT and RouletteControllerTest.
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void learningRespondsAccordingToContract() throws Exception {
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        accounts.activePlayerWithWallet("learner@example.com", "correct-horse-battery", walletService);
        accounts.activeAdministrator("learning-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        String list = "/api/v1/learning/quizzes";
        String one = "/api/v1/learning/quizzes/{quizId}";
        String submissions = "/api/v1/learning/quizzes/{quizId}/submissions";
        try {
            UUID quizId = LearningTestData.insertQuiz(jdbcTemplate, "contract-quiz", 10);
            Cookie player = signIn("learner@example.com", csrf);
            Cookie admin = signIn("learning-admin@example.com", csrf);

            assertConformsToContract(list, get(list).cookie(player), 200);
            assertConformsToContract(list, get(list), 401);
            assertConformsToContract(list, get(list).cookie(admin), 403);

            String quiz = list + "/" + quizId;
            MockHttpServletResponse shown = assertConformsToContract(one, get(quiz).cookie(player), 200);
            assertThat(shown.getContentAsString(StandardCharsets.UTF_8)).doesNotContain("correct");
            assertConformsToContract(one, get(list + "/not-a-uuid").cookie(player), 400);
            assertConformsToContract(one, get(list + "/" + UUID.randomUUID()).cookie(player), 404);
            assertConformsToContract(one, get(quiz), 401);
            assertConformsToContract(one, get(quiz).cookie(admin), 403);

            String body = LearningTestData.answersJson(LearningTestData.answers(jdbcTemplate, quizId, 10));
            String key = UUID.randomUUID().toString();
            MockHttpServletResponse graded = assertConformsToContract(submissions, "POST", answer(quizId, body, key).cookie(player).with(csrf), 200);
            assertThat(graded.getContentAsString(StandardCharsets.UTF_8)).contains("\"rewardStatus\":\"GRANTED\"");
            assertConformsToContract(submissions, "POST", answer(quizId, body, key).cookie(player).with(csrf), 200);
            String other = LearningTestData.answersJson(LearningTestData.answers(jdbcTemplate, quizId, 2));
            assertConformsToContract(submissions, "POST", answer(quizId, other, key).cookie(player).with(csrf), 409);
            assertConformsToContract(submissions, "POST", answer(quizId, "{\"answers\":[]}", UUID.randomUUID().toString())
                    .cookie(player).with(csrf), 400);
            assertConformsToContract(submissions, "POST", answer(quizId, body, "not-a-key").cookie(player).with(csrf), 400);
            assertConformsToContract(submissions, "POST", answer(UUID.randomUUID(), body, UUID.randomUUID().toString())
                    .cookie(player).with(csrf), 404);
            assertConformsToContract(submissions, "POST", answer(quizId, body, UUID.randomUUID().toString()).with(csrf), 401);
            assertConformsToContract(submissions, "POST", answer(quizId, body, UUID.randomUUID().toString()).cookie(player), 403);
            assertConformsToContract(submissions, "POST", answer(quizId, body, UUID.randomUUID().toString())
                    .cookie(admin).with(csrf), 403);
            // Two more submissions use today's three; the fourth is 429 with Retry-After.
            for (int i = 0; i < 2; i++) {
                assertConformsToContract(submissions, "POST", answer(quizId, body, UUID.randomUUID().toString())
                        .cookie(player).with(csrf), 200);
            }
            MockHttpServletResponse limited = assertConformsToContract(submissions, "POST",
                    answer(quizId, body, UUID.randomUUID().toString()).cookie(player).with(csrf), 429);
            assertThat(limited.getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
            // 503 (lock timeout) and 500: covered by the wallet tests; BALANCE_LIMIT_EXCEEDED by WalletService.
        } finally {
            testDatabase.reset();
        }
    }

    private static MockHttpServletRequestBuilder answer(UUID quizId, String body, String idempotencyKey) {
        return post("/api/v1/learning/quizzes/" + quizId + "/submissions").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Idempotency-Key", idempotencyKey);
    }

    private static MockHttpServletRequestBuilder spin(String body, String idempotencyKey) {
        return post(SPIN).contentType(MediaType.APPLICATION_JSON).content(body).header("Idempotency-Key", idempotencyKey);
    }

    @Test
    void rouletteHistoryRespondsAccordingToContract() throws Exception {
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        accounts.activePlayerWithWallet("rounds@example.com", "correct-horse-battery", walletService);
        accounts.activeAdministrator("rounds-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            Cookie player = signIn("rounds@example.com", csrf);
            assertConformsToContract(HISTORY, get(HISTORY), 401);
            MockHttpServletResponse empty = assertConformsToContract(HISTORY, get(HISTORY).cookie(player), 200);
            assertThat(empty.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
            for (int i = 0; i < 2; i++) {
                assertConformsToContract(SPIN, "POST", spin("{\"bets\":[{\"category\":\"RED_BLACK\",\"color\":\"RED\",\"amount\":10}]}",
                        UUID.randomUUID().toString()).cookie(player).with(csrf), 200);
            }
            MockHttpServletResponse first = assertConformsToContract(HISTORY, get(HISTORY).param("limit", "1").cookie(player), 200);
            String cursor = Json31.mapper().readTree(first.getContentAsString(StandardCharsets.UTF_8)).path("nextCursor").asText();
            assertConformsToContract(HISTORY, get(HISTORY).param("limit", "1").param("cursor", cursor).cookie(player), 200);
            assertConformsToContract(HISTORY, get(HISTORY).param("limit", "101").cookie(player), 400);
            assertConformsToContract(HISTORY, get(HISTORY).param("limit", "ten").cookie(player), 400);
            assertConformsToContract(HISTORY, get(HISTORY).param("cursor", "not-a-cursor").cookie(player), 400);
            assertConformsToContract(HISTORY, get(HISTORY).cookie(signIn("rounds-admin@example.com", csrf)), 403);
            // 500: RouletteHistoryControllerTest.
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void walletTransactionsRespondAccordingToContract() throws Exception {
        TestAccounts accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        accounts.activePlayerWithWallet("history@example.com", "correct-horse-battery", walletService);
        accounts.active("no-history@example.com", "correct-horse-battery");
        accounts.activeAdministrator("history-admin@example.com", "correct-horse-battery");
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            Cookie player = signIn("history@example.com", csrf);
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS), 401);
            MockHttpServletResponse page = assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).cookie(player), 200);
            assertThat(page.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).param("limit", "1").cookie(player), 200);
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).param("limit", "101").cookie(player), 400);
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).param("limit", "ten").cookie(player), 400);
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).param("cursor", "not-a-cursor").cookie(player), 400);
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).cookie(signIn("history-admin@example.com", csrf)), 403);
            assertConformsToContract(TRANSACTIONS, get(TRANSACTIONS).cookie(signIn("no-history@example.com", csrf)), 500);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void interestsRespondAccordingToContract() throws Exception {
        // Public: the same documented response without and with a signed-in user.
        assertConformsToContract("/api/v1/interests", get("/api/v1/interests"), 200);
        assertConformsToContract("/api/v1/interests", get("/api/v1/interests").with(user("player")), 200);
    }

    @Test
    void systemStatusRespondsAccordingToContract() throws Exception {
        assertConformsToContract("/api/v1/system/status", get("/api/v1/system/status"), 200);
    }

    @Test
    void csrfTokenRespondsAccordingToContract() throws Exception {
        MockHttpServletResponse response = assertConformsToContract("/api/v1/auth/csrf", get("/api/v1/auth/csrf"), 204);

        assertThat(response.getCookie("XSRF-TOKEN")).isNotNull();
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    }

    @Test
    void registrationRespondsAccordingToContract() throws Exception {
        String valid = "{\"email\":\"contract@example.com\",\"language\":\"bg\"}";
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            assertConformsToContract(REGISTER, "POST", register(valid, "192.0.2.10").with(csrf), 202);
            assertConformsToContract(REGISTER, "POST", register("{\"email\":\"not-an-email\"}", "192.0.2.10").with(csrf), 400);
            assertConformsToContract(REGISTER, "POST", register("{\"email\":", "192.0.2.10").with(csrf), 400);
            assertConformsToContract(REGISTER, "POST", register(valid, "192.0.2.10"), 403);
            // 10 attempts per IP and hour: the 3 above (202, 400, 400; the 403 is not counted) and 7 more, then 429.
            for (int i = 0; i < 7; i++) {
                assertThat(perform(register("{\"email\":\"c" + i + "@example.com\"}", "192.0.2.10").with(csrf)).getStatus())
                        .isEqualTo(202);
            }
            MockHttpServletResponse throttled =
                    assertConformsToContract(REGISTER, "POST", register(valid, "192.0.2.10").with(csrf), 429);
            assertThat(throttled.getHeader(HttpHeaders.RETRY_AFTER)).matches("[1-9][0-9]*");
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void registrationCompletionRespondsAccordingToContract() throws Exception {
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        EmailFlow flow = new EmailFlow(mockMvc, worker, mail);
        try {
            flow.register("complete@example.com", "192.0.2.11");
            String token = flow.deliverToken("complete@example.com");
            assertConformsToContract(COMPLETE, "POST", jsonPost(COMPLETE, EmailFlow.completeBody(token, "short", "C", false),
                    "192.0.2.11").with(csrf), 400);
            assertConformsToContract(COMPLETE, "POST", jsonPost(COMPLETE,
                    EmailFlow.completeBody("A".repeat(43), "correct-horse-battery", "Contract", true), "192.0.2.11").with(csrf), 400);
            assertConformsToContract(COMPLETE, "POST", jsonPost(COMPLETE,
                    EmailFlow.completeBody(token, "correct-horse-battery", "Contract", true), "192.0.2.11"), 403);
            assertConformsToContract(COMPLETE, "POST", jsonPost(COMPLETE,
                    EmailFlow.completeBody(token, "correct-horse-battery", "Contract", true), "192.0.2.11").with(csrf), 201);
            assertConformsToContract(COMPLETE, "POST", jsonPost(COMPLETE,
                    EmailFlow.completeBody(token, "correct-horse-battery", "Contract", true), "192.0.2.11").with(csrf), 409);
            // 30 link uses per IP and hour: the 3 above that reached the service (400, 201, 409) and 27 more, then 429.
            for (int i = 0; i < 27; i++) {
                perform(jsonPost(COMPLETE, EmailFlow.completeBody("B".repeat(43), "correct-horse-battery", "C" + i + "xx", true),
                        "192.0.2.11").with(csrf));
            }
            assertConformsToContract(COMPLETE, "POST", jsonPost(COMPLETE,
                    EmailFlow.completeBody("B".repeat(43), "correct-horse-battery", "Contract", true), "192.0.2.11").with(csrf), 429);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void linkChecksRespondAccordingToContract() throws Exception {
        String password = "correct-horse-battery";
        new TestAccounts(jdbcTemplate, passwordEncoder).unverified("checked@example.com", password);
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        EmailFlow flow = new EmailFlow(mockMvc, worker, mail);
        try {
            flow.register("newcomer@example.com", "192.0.2.14");
            String registration = flow.deliverToken("newcomer@example.com");
            flow.resend("checked@example.com", "192.0.2.14");
            String verification = flow.deliverToken("checked@example.com");
            String[][] links = {{EmailFlow.CHECK_REGISTRATION, registration}, {EmailFlow.CHECK_VERIFICATION, verification}};
            for (String[] link : links) {
                String body = "{\"token\":\"" + link[1] + "\"}";
                assertConformsToContract(link[0], "POST", jsonPost(link[0], body, "192.0.2.14").with(csrf), 204);
                assertConformsToContract(link[0], "POST", jsonPost(link[0], "{\"token\":\"x\"}", "192.0.2.14").with(csrf), 400);
                assertConformsToContract(link[0], "POST", jsonPost(link[0], "{\"token\":\"" + "D".repeat(43) + "\"}",
                        "192.0.2.14").with(csrf), 400);
                assertConformsToContract(link[0], "POST", jsonPost(link[0], body, "192.0.2.14"), 403);
            }
            assertThat(flow.complete(registration, password, "Newcomer", "192.0.2.15").getStatus()).isEqualTo(201);
            assertThat(flow.confirm(verification, password, "192.0.2.15").getStatus()).isEqualTo(204);
            for (String[] link : links) {
                assertConformsToContract(link[0], "POST", jsonPost(link[0], "{\"token\":\"" + link[1] + "\"}", "192.0.2.14")
                        .with(csrf), 409);
            }
            // Checks count towards the 30 link uses per IP and hour: 30 from a fresh address, then 429.
            for (int i = 0; i < 30; i++) {
                perform(jsonPost(EmailFlow.CHECK_VERIFICATION, "{\"token\":\"" + "E".repeat(43) + "\"}", "192.0.2.16").with(csrf));
            }
            for (String[] link : links) {
                assertConformsToContract(link[0], "POST", jsonPost(link[0], "{\"token\":\"" + "E".repeat(43) + "\"}", "192.0.2.16")
                        .with(csrf), 429);
            }
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void emailVerificationRespondsAccordingToContract() throws Exception {
        String password = "correct-horse-battery";
        new TestAccounts(jdbcTemplate, passwordEncoder).unverified("legacy@example.com", password);
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        EmailFlow flow = new EmailFlow(mockMvc, worker, mail);
        try {
            // Login of the unverified player: 403 EMAIL_NOT_VERIFIED.
            assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN,
                    "{\"email\":\"legacy@example.com\",\"password\":\"" + password + "\"}", "192.0.2.12").with(csrf), 403);
            String resend = "{\"email\":\"legacy@example.com\"}";
            assertConformsToContract(RESEND, "POST", jsonPost(RESEND, resend, "192.0.2.12").with(csrf), 202);
            assertConformsToContract(RESEND, "POST", jsonPost(RESEND, "{\"email\":\"x\"}", "192.0.2.12").with(csrf), 400);
            assertConformsToContract(RESEND, "POST", jsonPost(RESEND, resend, "192.0.2.12"), 403);
            String token = flow.deliverToken("legacy@example.com");
            String confirm = "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}";
            assertConformsToContract(CONFIRM, "POST", jsonPost(CONFIRM, "{\"token\":\"x\",\"password\":\"\"}", "192.0.2.12")
                    .with(csrf), 400);
            assertConformsToContract(CONFIRM, "POST", jsonPost(CONFIRM,
                    "{\"token\":\"" + token + "\",\"password\":\"wrong-password-1\"}", "192.0.2.12").with(csrf), 401);
            assertConformsToContract(CONFIRM, "POST", jsonPost(CONFIRM, confirm, "192.0.2.12"), 403);
            assertConformsToContract(CONFIRM, "POST", jsonPost(CONFIRM, confirm, "192.0.2.12").with(csrf), 204);
            assertConformsToContract(CONFIRM, "POST", jsonPost(CONFIRM, confirm, "192.0.2.12").with(csrf), 409);
            // 30 link uses per IP and hour: 401, 204 and 409 above and 27 more, then 429.
            for (int i = 0; i < 27; i++) {
                perform(jsonPost(CONFIRM, "{\"token\":\"" + "C".repeat(43) + "\",\"password\":\"p\"}", "192.0.2.12").with(csrf));
            }
            assertConformsToContract(CONFIRM, "POST", jsonPost(CONFIRM, confirm, "192.0.2.12").with(csrf), 429);
            // 5 requests per address and hour (this address: 1 above), then 429.
            for (int i = 0; i < 4; i++) {
                perform(jsonPost(RESEND, resend, "192.0.2.13").with(csrf));
            }
            assertConformsToContract(RESEND, "POST", jsonPost(RESEND, resend, "192.0.2.13").with(csrf), 429);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void loginAndLogoutRespondAccordingToContract() throws Exception {
        String password = "correct-horse-battery";
        jdbcTemplate.update("""
                INSERT INTO users (email, password_hash, display_name, adult_confirmed_at, email_verified_at)
                VALUES ('login@example.com', ?, 'Login', now(), now())""", passwordEncoder.encode(password));
        String valid = "{\"email\":\"login@example.com\",\"password\":\"" + password + "\"}";
        String wrong = "{\"email\":\"login@example.com\",\"password\":\"wrong-password-123\"}";
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        try {
            MockHttpServletResponse signedIn = assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN, valid, "192.0.2.20").with(csrf), 200);
            Cookie session = new Cookie("SESSION", signedIn.getCookie("SESSION").getValue());
            assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN, "{\"email\":\"\",\"password\":\"\"}", "192.0.2.20").with(csrf), 400);
            assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN, "{\"email\":", "192.0.2.20").with(csrf), 400);
            assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN, valid, "192.0.2.20"), 403);
            // 5 failed logins of the account from one IP, then 429.
            for (int i = 0; i < 5; i++) {
                assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN, wrong, "192.0.2.20").with(csrf), 401);
            }
            MockHttpServletResponse throttled = assertConformsToContract(LOGIN, "POST", jsonPost(LOGIN, valid, "192.0.2.20").with(csrf), 429);
            assertThat(throttled.getHeader(HttpHeaders.RETRY_AFTER)).matches("[1-9][0-9]*");

            assertConformsToContract(LOGOUT, "POST", post(LOGOUT).cookie(session), 403);
            assertConformsToContract(LOGOUT, "POST", post(LOGOUT).cookie(session).with(csrf), 204);
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void actuatorEndpointsRespondAccordingToContract() throws Exception {
        for (String path : new String[] {"/actuator/health", "/actuator/health/liveness",
                "/actuator/health/readiness", "/actuator/info"}) {
            assertConformsToContract(path, get(path).accept(MediaType.APPLICATION_JSON), 200);
        }
    }

    @Test
    void requestsOutsideTheContractReturnProblemDetails() throws Exception {
        // The errors that info.description documents for every operation.
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        Map<ProblemCode, MockHttpServletRequestBuilder> requests = Map.of(
                ProblemCode.AUTHENTICATION_REQUIRED, get("/api/v1/system/unknown"),
                ProblemCode.NOT_FOUND, get("/api/v1/system/unknown").with(user("player")),
                ProblemCode.CSRF_TOKEN_INVALID, post("/api/v1/system/status"),
                ProblemCode.METHOD_NOT_ALLOWED, post("/api/v1/system/status").with(csrf),
                ProblemCode.NOT_ACCEPTABLE, get("/api/v1/system/status").accept(MediaType.APPLICATION_XML));

        for (Map.Entry<ProblemCode, MockHttpServletRequestBuilder> entry : requests.entrySet()) {
            MockHttpServletResponse response = perform(entry.getValue());
            String body = response.getContentAsString(StandardCharsets.UTF_8);

            assertThat(response.getStatus()).as(body).isEqualTo(entry.getKey().status().value());
            assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            assertThat(Json31.mapper().readTree(body).path("code").asText()).isEqualTo(entry.getKey().name());
            assertThat(contract.validateSchema("ProblemDetail", body)).as(body).isEmpty();
        }
    }

    @Test
    void contractIsServedAndSelectedByDefaultInSwaggerUi() throws Exception {
        // Real HTTP request: media-type mappings are applied by the embedded Tomcat, not by MockMvc.
        HttpResponse<String> yaml = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/openapi.yaml")).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(yaml.statusCode()).isEqualTo(200);
        assertThat(yaml.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/yaml"));
        assertThat(OpenApiContract.fromYaml(yaml.body()).differencesTo(contract, path -> true)).isEmpty();

        JsonNode swaggerConfig = Json31.mapper().readTree(
                perform(get("/v3/api-docs/swagger-config")).getContentAsString(StandardCharsets.UTF_8));
        assertThat(swaggerConfig.path("urls.primaryName").asText()).isEqualTo("Contract (openapi.yaml)");
        Set<String> urls = new TreeSet<>();
        swaggerConfig.path("urls").forEach(entry -> urls.add(entry.path("url").asText()));
        assertThat(urls).containsExactlyInAnyOrder("/openapi.yaml", "/v3/api-docs");
    }

    private MockHttpServletResponse assertConformsToContract(String path, MockHttpServletRequestBuilder request,
                                                             int expectedStatus) throws Exception {
        return assertConformsToContract(path, "GET", request, expectedStatus);
    }

    private MockHttpServletResponse assertConformsToContract(String path, String method, MockHttpServletRequestBuilder request,
                                                             int expectedStatus) throws Exception {
        MockHttpServletResponse response = perform(request);
        String body = response.getContentAsString(StandardCharsets.UTF_8);

        assertThat(response.getStatus()).as("%s %s status: %s", method, path, body).isEqualTo(expectedStatus);
        assertThat(contract.validateResponse(path, method, response.getStatus(), response.getHeader(HttpHeaders.CONTENT_TYPE), body))
                .as("%s %s %d response vs contract", method, path, expectedStatus)
                .isEmpty();
        return response;
    }

    private static MockHttpServletRequestBuilder profilePatch(String body) {
        return patch(PROFILE).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    /** A registration from {@code clientIp}, so the throttle counter belongs to this test only. */
    private static MockHttpServletRequestBuilder register(String body, String clientIp) {
        return jsonPost(REGISTER, body, clientIp);
    }

    /** A JSON {@code POST} from {@code clientIp}, so the throttle counters belong to this test only. */
    private static MockHttpServletRequestBuilder jsonPost(String path, String body, String clientIp) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(body)
                .with(request -> {
                    request.setRemoteAddr(clientIp);
                    return request;
                });
    }

    /** Signs in from this test's client address and returns the session cookie. */
    private Cookie signIn(String email, RealCsrfToken csrf) throws Exception {
        MockHttpServletResponse login = perform(jsonPost(LOGIN, "{\"email\":\"" + email + "\",\"password\":\"correct-horse-battery\"}", "192.0.2.50")
                .with(csrf));
        assertThat(login.getStatus()).as(login.getContentAsString(StandardCharsets.UTF_8)).isEqualTo(200);
        return new Cookie("SESSION", login.getCookie("SESSION").getValue());
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }
}
