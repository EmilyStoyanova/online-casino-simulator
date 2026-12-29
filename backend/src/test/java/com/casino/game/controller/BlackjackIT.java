package com.casino.game.controller;

import static com.casino.SessionCookies.cookie;
import static com.casino.SessionCookies.sessionCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.casino.RealCsrfToken;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.common.exception.ProblemCode;
import com.casino.contract.OpenApiContract;
import com.casino.game.model.StackedShoe;
import com.casino.game.service.CardShuffler;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The Blackjack operations end to end: real sign-ins, the security filter chain, the service and PostgreSQL, with
 * stacked shoes. Every response is validated against {@code openapi.yaml}. Rules and concurrency:
 * {@code BlackjackRoundTest}, {@code BlackjackServiceIT}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BlackjackIT {

    private static final String BASE = "/api/v1/games/blackjack";
    private static final String ROUNDS = BASE + "/rounds";
    private static final String ACTIVE = ROUNDS + "/active";
    private static final String ROUND = ROUNDS + "/{roundId}";
    private static final String ACTIONS = ROUND + "/actions";
    private static final String HISTORY = BASE + "/history";
    private static final String PASSWORD = "correct-horse-battery-7c1d";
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

    @MockitoBean
    private CardShuffler shuffler;

    private TestAccounts accounts;
    private RealCsrfToken csrf;
    private Cookie alice;

    @BeforeEach
    void setUp() throws Exception {
        accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        csrf = RealCsrfToken.fetch(mockMvc);
        accounts.activePlayerWithWallet("alice@example.com", PASSWORD, walletService);
        alice = signIn("alice@example.com");
        // Player 2 + 3, dealer ten (up) + six; draws 4, 5, king.
        when(shuffler.shuffledShoe()).thenReturn(StackedShoe.of("2S TD 3S 6D 4C 5C KC"));
    }

    @AfterEach
    void deleteRows() {
        testDatabase.reset();
    }

    @Test
    void theHoleCardAndTheShoeAreInNoResponseWhileTheRoundIsOpen() throws Exception {
        MockHttpServletResponse dealt = ok(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":50,\"cards\":[\"AS\",\"KS\"],\"payout\":999}"));
        String id = json(dealt).path("roundId").asText();
        MockHttpServletResponse hit = ok(ACTIONS, "POST", act(alice, id, "HIT", 0));
        MockHttpServletResponse active = ok(ACTIVE, "GET", get(ACTIVE).cookie(alice));
        MockHttpServletResponse read = ok(ROUND, "GET", get(ROUND, id).cookie(alice));

        for (MockHttpServletResponse response : new MockHttpServletResponse[] {dealt, hit, active, read}) {
            JsonNode body = json(response);
            JsonNode round = body.has("round") ? body.path("round") : body;
            assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
            assertThat(round.path("holeCardHidden").asBoolean()).isTrue();
            assertThat(round.path("dealerHand").toString())
                    .isEqualTo("{\"cards\":[{\"rank\":\"TEN\",\"suit\":\"DIAMONDS\"}],\"total\":10,\"soft\":false}");
            // The hole card (six of diamonds) and the shoe, in any spelling.
            assertThat(content(response)).doesNotContain("SIX", "6D", "shoe", "KING");
        }
        assertThat(json(dealt).path("balance").asLong()).isEqualTo(950);
        assertThat(json(read)).isEqualTo(json(hit)).isEqualTo(json(active).path("round"));

        JsonNode settled = json(ok(ACTIONS, "POST", act(alice, id, "STAND", 1)));

        assertThat(settled.path("holeCardHidden").asBoolean()).isFalse();
        assertThat(settled.path("dealerHand").path("cards").get(1).path("rank").asText()).isEqualTo("SIX");
        assertThat(settled.path("outcome").asText()).isEqualTo("LOSS");
        assertThat(json(ok(ACTIVE, "GET", get(ACTIVE).cookie(alice))).toString()).isEqualTo("{\"round\":null}");
        JsonNode history = json(ok(HISTORY, "GET", get(HISTORY).cookie(alice)));
        assertThat(history.path("items").get(0)).isEqualTo(settled);
        assertThat(history.path("items")).hasSize(1);
    }

    @Test
    void conflictsHaveTheirDocumentedCodes() throws Exception {
        UUID key = UUID.randomUUID();
        String id = json(ok(ROUNDS, "POST", start(alice, key, "{\"bet\":500}"))).path("roundId").asText();

        problem(ROUNDS, "POST", start(alice, key, "{\"bet\":10}"), ProblemCode.IDEMPOTENCY_KEY_REUSED);
        problem(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":10}"), ProblemCode.BLACKJACK_ROUND_ACTIVE);
        ok(ACTIONS, "POST", act(alice, id, "HIT", 0));
        problem(ACTIONS, "POST", act(alice, id, "STAND", 0), ProblemCode.CONCURRENT_MODIFICATION);
        problem(ACTIONS, "POST", act(alice, id, "DOUBLE_DOWN", 1), ProblemCode.BLACKJACK_ACTION_NOT_ALLOWED);
        ok(ACTIONS, "POST", act(alice, id, "STAND", 1));
        problem(ACTIONS, "POST", act(alice, id, "HIT", 2), ProblemCode.BLACKJACK_ACTION_NOT_ALLOWED);
        // 500 coins left: the bet fits, the double down does not.
        String second = json(ok(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":500}"))).path("roundId").asText();
        problem(ACTIONS, "POST", act(alice, second, "DOUBLE_DOWN", 0), ProblemCode.INSUFFICIENT_FUNDS);
        ok(ACTIONS, "POST", act(alice, second, "STAND", 0));
        problem(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":10}"), ProblemCode.INSUFFICIENT_FUNDS);
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnythingChanges() throws Exception {
        for (String body : new String[] {"{\"bet\":0}", "{\"bet\":-10}", "{\"bet\":15}", "{\"bet\":510}", "{}"}) {
            JsonNode problem = problem(ROUNDS, "POST", start(alice, UUID.randomUUID(), body), ProblemCode.VALIDATION_FAILED);
            assertThat(problem.path("errors").get(0).path("field").asText()).as(body).isEqualTo("bet");
        }
        for (String body : new String[] {"{\"bet\":10.0}", "{\"bet\":\"10\"}", "{\"bet\":null}", "{\"bet\":1e1}", "{", ""}) {
            problem(ROUNDS, "POST", start(alice, UUID.randomUUID(), body), ProblemCode.MALFORMED_REQUEST);
        }
        problem(ROUNDS, "POST", post(ROUNDS).contentType(MediaType.APPLICATION_JSON).content("{\"bet\":10}").cookie(alice).with(csrf),
                ProblemCode.MALFORMED_REQUEST);
        problem(ROUNDS, "POST", post(ROUNDS).contentType(MediaType.APPLICATION_JSON).content("{\"bet\":10}")
                .header("Idempotency-Key", "1-1-1-1-1").cookie(alice).with(csrf), ProblemCode.MALFORMED_REQUEST);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM blackjack_rounds", Integer.class)).isZero();

        String id = json(ok(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":10}"))).path("roundId").asText();
        for (String body : new String[] {"{\"action\":\"HIT\",\"step\":-1}", "{\"action\":\"HIT\"}", "{\"step\":0}"}) {
            problem(ACTIONS, "POST", action(alice, id, body), ProblemCode.VALIDATION_FAILED);
        }
        for (String body : new String[] {"{\"action\":\"SPLIT\",\"step\":0}", "{\"action\":0,\"step\":0}", "{\"action\":\"HIT\",\"step\":\"0\"}"}) {
            problem(ACTIONS, "POST", action(alice, id, body), ProblemCode.MALFORMED_REQUEST);
        }
        problem(ROUND, "GET", get(ROUND, "1-1-1-1-1").cookie(alice), ProblemCode.MALFORMED_REQUEST);
        problem(HISTORY, "GET", get(HISTORY).param("limit", "0").cookie(alice), ProblemCode.VALIDATION_FAILED);
        problem(HISTORY, "GET", get(HISTORY).param("limit", "ten").cookie(alice), ProblemCode.MALFORMED_REQUEST);
        problem(HISTORY, "GET", get(HISTORY).param("cursor", "nope").cookie(alice), ProblemCode.VALIDATION_FAILED);
        assertThat(json(ok(ROUND, "GET", get(ROUND, id).cookie(alice))).path("step").asInt()).isZero();
    }

    @Test
    void onlyThePlayerOfTheRoundWithACsrfTokenMayPlayIt() throws Exception {
        String id = json(ok(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":10}"))).path("roundId").asText();
        accounts.activePlayerWithWallet("mallory@example.com", PASSWORD, walletService);
        accounts.activeAdministrator("admin@example.com", PASSWORD);
        Cookie mallory = signIn("mallory@example.com");
        Cookie admin = signIn("admin@example.com");

        // Another player's round answers exactly like an unknown one.
        JsonNode foreign = problem(ROUND, "GET", get(ROUND, id).cookie(mallory), ProblemCode.NOT_FOUND);
        String unknownId = UUID.randomUUID().toString();
        JsonNode unknown = problem(ROUND, "GET", get(ROUND, unknownId).cookie(mallory), ProblemCode.NOT_FOUND);
        assertThat(foreign.toString().replace(id, "id")).isEqualTo(unknown.toString().replace(unknownId, "id"));
        problem(ACTIONS, "POST", act(mallory, id, "HIT", 0), ProblemCode.NOT_FOUND);
        assertThat(content(ok(ACTIVE, "GET", get(ACTIVE).cookie(mallory)))).isEqualTo("{\"round\":null}");

        problem(ROUNDS, "POST", start(admin, UUID.randomUUID(), "{\"bet\":10}"), ProblemCode.ACCESS_DENIED);
        problem(ACTIONS, "POST", act(admin, id, "HIT", 0), ProblemCode.ACCESS_DENIED);
        problem(ACTIVE, "GET", get(ACTIVE).cookie(admin), ProblemCode.ACCESS_DENIED);
        problem(ROUND, "GET", get(ROUND, id).cookie(admin), ProblemCode.ACCESS_DENIED);
        problem(HISTORY, "GET", get(HISTORY).cookie(admin), ProblemCode.ACCESS_DENIED);

        problem(ACTIVE, "GET", get(ACTIVE), ProblemCode.AUTHENTICATION_REQUIRED);
        problem(ROUND, "GET", get(ROUND, id), ProblemCode.AUTHENTICATION_REQUIRED);
        problem(HISTORY, "GET", get(HISTORY), ProblemCode.AUTHENTICATION_REQUIRED);
        MockHttpServletRequestBuilder anonymous = post(ACTIONS, id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIT\",\"step\":0}");
        problem(ACTIONS, "POST", anonymous.with(csrf), ProblemCode.AUTHENTICATION_REQUIRED);
        problem(ACTIONS, "POST", post(ACTIONS, id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIT\",\"step\":0}").cookie(alice), ProblemCode.CSRF_TOKEN_INVALID);
        problem(ROUNDS, "POST", post(ROUNDS).contentType(MediaType.APPLICATION_JSON).content("{\"bet\":10}")
                .header("Idempotency-Key", UUID.randomUUID()).cookie(alice), ProblemCode.CSRF_TOKEN_INVALID);
        assertThat(json(ok(ROUND, "GET", get(ROUND, id).cookie(alice))).path("step").asInt()).isZero();
    }

    @Test
    void anUnexpectedFailureShowsNoDetailAndDebitsNothing() throws Exception {
        when(shuffler.shuffledShoe()).thenThrow(new IllegalStateException("shoe ASKD"));

        JsonNode problem = problem(ROUNDS, "POST", start(alice, UUID.randomUUID(), "{\"bet\":10}"), ProblemCode.INTERNAL_ERROR);

        assertThat(problem.toString()).doesNotContain("shoe", "ASKD");
        assertThat(jdbcTemplate.queryForObject("SELECT balance FROM wallets", Long.class)).isEqualTo(1000);
    }

    // ------------------------------------------------------------------ helpers

    private MockHttpServletRequestBuilder start(Cookie session, UUID key, String body) {
        return post(ROUNDS).contentType(MediaType.APPLICATION_JSON).content(body).header("Idempotency-Key", key)
                .cookie(session).with(csrf);
    }

    private MockHttpServletRequestBuilder act(Cookie session, String round, String action, int step) {
        return action(session, round, "{\"action\":\"" + action + "\",\"step\":" + step + "}");
    }

    private MockHttpServletRequestBuilder action(Cookie session, String round, String body) {
        return post(ACTIONS, round).contentType(MediaType.APPLICATION_JSON).content(body).cookie(session).with(csrf);
    }

    private MockHttpServletResponse ok(String path, String method, MockHttpServletRequestBuilder request) throws Exception {
        return exchange(path, method, request, 200);
    }

    private JsonNode problem(String path, String method, MockHttpServletRequestBuilder request, ProblemCode code) throws Exception {
        JsonNode problem = json(exchange(path, method, request, code.status().value()));
        assertThat(problem.path("code").asText()).isEqualTo(code.name());
        return problem;
    }

    private MockHttpServletResponse exchange(String path, String method, MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
        assertThat(response.getStatus()).as(content(response)).isEqualTo(status);
        assertThat(CONTRACT.validateResponse(path, method, status, response.getContentType(), content(response))).isEmpty();
        return response;
    }

    private Cookie signIn(String email) throws Exception {
        MockHttpServletResponse login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}").with(csrf)).andReturn().getResponse();
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        return cookie(sessionCookie(login));
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }
}
