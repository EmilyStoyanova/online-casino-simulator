package com.casino.game.controller;

import static com.casino.SessionCookies.cookie;
import static com.casino.SessionCookies.sessionCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.casino.RealCsrfToken;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.common.exception.ProblemCode;
import com.casino.contract.OpenApiContract;
import com.casino.game.service.RouletteWheel;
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
 * {@code GET /api/v1/games/roulette/history} end to end (W6-1): real sign-ins, Spring Session JDBC, the
 * security filter chain, the round service and PostgreSQL, with a deterministic wheel. Rounds are played
 * through {@code POST /api/v1/games/roulette/spins}; every history response is validated against
 * {@code openapi.yaml}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RouletteHistoryIT {

    private static final String HISTORY = "/api/v1/games/roulette/history";
    private static final String SPINS = "/api/v1/games/roulette/spins";
    private static final String PASSWORD = "correct-horse-battery-5d2a";
    private static final OpenApiContract CONTRACT = OpenApiContract.load();
    private static final String LOSING_BET = "{\"category\":\"STRAIGHT\",\"number\":0,\"amount\":1}";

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
    private RouletteWheel wheel;

    private TestAccounts accounts;
    private RealCsrfToken csrf;

    @BeforeEach
    void setUp() throws Exception {
        accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        csrf = RealCsrfToken.fetch(mockMvc);
    }

    @AfterEach
    void deleteRows() {
        testDatabase.reset();
    }

    @Test
    void everyItemIsTheSpinResultOfItsRoundWithTheBalanceAfterThatRound() throws Exception {
        accounts.activePlayerWithWallet("alice@example.com", PASSWORD, walletService);
        Cookie alice = signIn("alice@example.com");
        String firstKey = UUID.randomUUID().toString();
        String firstBets = bets("{\"category\":\"STRAIGHT\",\"number\":17,\"amount\":10}",
                "{\"category\":\"RED_BLACK\",\"color\":\"RED\",\"amount\":20}");
        List<JsonNode> spins = new ArrayList<>();
        when(wheel.spin()).thenReturn(17, 8, 0);
        spins.add(spin(alice, firstKey, firstBets));
        spins.add(spin(alice, UUID.randomUUID().toString(), bets("{\"category\":\"DOZEN\",\"dozen\":\"THIRD\",\"amount\":50}")));
        spins.add(spin(alice, UUID.randomUUID().toString(), bets("{\"category\":\"STRAIGHT\",\"number\":0,\"amount\":5}",
                "{\"category\":\"EVEN_ODD\",\"parity\":\"EVEN\",\"amount\":10}")));
        // A replay returns the stored round and adds nothing to the history.
        spin(alice, firstKey, firstBets);

        JsonNode page = page(alice, HISTORY);

        assertThat(page.path("nextCursor").isNull()).isTrue();
        List<JsonNode> items = items(page);
        assertThat(items).hasSize(3);
        // Newest first; each item is semantically the spin result of its round, field by field.
        for (int i = 0; i < 3; i++) {
            assertSameRound(items.get(i), spins.get(2 - i));
        }
        // The balance of each item is the balance right after that round, not the current balance.
        assertThat(items).extracting(item -> item.path("balance").asLong()).containsExactly(1445L, 1280L, 1330L);
        assertThat(balance(alice)).isEqualTo(1445);
    }

    @Test
    void pagesFollowTheCursorWithoutRepeatsOrGapsAndNewRoundsStartANewFirstPage() throws Exception {
        accounts.activePlayerWithWallet("bob@example.com", PASSWORD, walletService);
        Cookie bob = signIn("bob@example.com");
        when(wheel.spin()).thenReturn(1);
        List<String> played = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            played.add(spin(bob, UUID.randomUUID().toString(), bets(LOSING_BET)).path("roundId").asText());
        }

        JsonNode first = page(bob, HISTORY + "?limit=10");
        // A round played between two requests does not shift the following pages.
        String newer = spin(bob, UUID.randomUUID().toString(), bets(LOSING_BET)).path("roundId").asText();
        JsonNode second = page(bob, HISTORY + "?limit=10&cursor=" + first.path("nextCursor").asText());
        JsonNode third = page(bob, HISTORY + "?limit=10&cursor=" + second.path("nextCursor").asText());

        assertThat(ids(first)).hasSize(10);
        assertThat(ids(second)).hasSize(10);
        assertThat(ids(third)).hasSize(5);
        assertThat(third.path("nextCursor").isNull()).isTrue();
        List<String> all = new ArrayList<>(ids(first));
        all.addAll(ids(second));
        all.addAll(ids(third));
        assertThat(all).containsExactlyElementsOf(played.reversed());
        assertThat(all).doesNotContain(newer);
        // It appears on a new first page.
        assertThat(ids(page(bob, HISTORY + "?limit=10")).getFirst()).isEqualTo(newer);
    }

    @Test
    void aPlayerSeesOnlyTheirOwnRoundsWhateverTheCursorOrParameters() throws Exception {
        UUID aliceId = accounts.activePlayerWithWallet("alice@example.com", PASSWORD, walletService);
        accounts.activePlayerWithWallet("bob@example.com", PASSWORD, walletService);
        Cookie alice = signIn("alice@example.com");
        Cookie bob = signIn("bob@example.com");
        when(wheel.spin()).thenReturn(1);
        List<String> aliceRounds = new ArrayList<>();
        List<String> bobRounds = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            aliceRounds.add(spin(alice, UUID.randomUUID().toString(), bets(LOSING_BET)).path("roundId").asText());
            if (i < 2) {
                bobRounds.add(spin(bob, UUID.randomUUID().toString(), bets(LOSING_BET)).path("roundId").asText());
            }
        }

        assertThat(ids(page(bob, HISTORY))).containsExactlyElementsOf(bobRounds.reversed());
        // Request values never select another player.
        assertThat(ids(page(bob, HISTORY + "?userId=" + aliceId + "&playerId=" + aliceId))).containsExactlyElementsOf(bobRounds.reversed());
        // A cursor is only a position: Alice's cursor and a hand-built one move within Bob's rounds only.
        String alicesCursor = page(alice, HISTORY + "?limit=1").path("nextCursor").asText();
        assertThat(ids(page(bob, HISTORY + "?cursor=" + alicesCursor))).isSubsetOf(bobRounds);
        String handBuilt = Base64.getUrlEncoder().withoutPadding().encodeToString(("v1:" + Long.MAX_VALUE).getBytes(StandardCharsets.US_ASCII));
        assertThat(ids(page(bob, HISTORY + "?cursor=" + handBuilt))).containsExactlyElementsOf(bobRounds.reversed());
        assertThat(ids(page(alice, HISTORY))).containsExactlyElementsOf(aliceRounds.reversed());
    }

    @Test
    void anEmptyHistoryIsAnEmptyPageAndOnlyPlayersMayReadIt() throws Exception {
        accounts.activePlayerWithWallet("carol@example.com", PASSWORD, walletService);
        accounts.activeAdministrator("admin@example.com", PASSWORD);

        MockHttpServletResponse empty = expect(get(HISTORY).cookie(signIn("carol@example.com")), 200);
        assertThat(content(empty)).isEqualTo("{\"items\":[],\"nextCursor\":null}");
        assertThat(empty.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        expectProblem(get(HISTORY), ProblemCode.AUTHENTICATION_REQUIRED);
        expectProblem(get(HISTORY).cookie(signIn("admin@example.com")), ProblemCode.ACCESS_DENIED);
    }

    @Test
    void malformedCursorsAndLimitsAreRejectedExactlyLikeInTheWalletHistory() throws Exception {
        accounts.activePlayerWithWallet("dave@example.com", PASSWORD, walletService);
        Cookie dave = signIn("dave@example.com");
        String[][] cases = {
                {"cursor", "not-a-cursor"}, {"cursor", "djE6NDI="}, {"cursor", "djE6MA"}, {"cursor", ""},
                {"limit", "0"}, {"limit", "101"}, {"limit", "ten"},
        };
        for (String[] parameter : cases) {
            MockHttpServletResponse history = mockMvc.perform(get(HISTORY).param(parameter[0], parameter[1]).cookie(dave))
                    .andReturn().getResponse();
            MockHttpServletResponse wallet = mockMvc.perform(get("/api/v1/wallet/transactions").param(parameter[0], parameter[1])
                    .cookie(dave)).andReturn().getResponse();
            String label = parameter[0] + "=" + parameter[1];

            assertThat(history.getStatus()).as(label).isEqualTo(400).isEqualTo(wallet.getStatus());
            assertThat(CONTRACT.validateResponse(HISTORY, "GET", 400, history.getContentType(), content(history))).as(label).isEmpty();
            JsonNode mine = json(history);
            JsonNode theirs = json(wallet);
            for (String field : List.of("title", "status", "code", "detail", "errors")) {
                assertThat(mine.path(field)).as(label + " " + field).isEqualTo(theirs.path(field));
            }
            assertThat(content(history)).as(label).doesNotContain("not-a-cursor");
        }
    }

    @Test
    void readingTheHistoryChangesNothing() throws Exception {
        accounts.activePlayerWithWallet("erin@example.com", PASSWORD, walletService);
        Cookie erin = signIn("erin@example.com");
        when(wheel.spin()).thenReturn(1);
        spin(erin, UUID.randomUUID().toString(), bets(LOSING_BET));
        String before = gameRows();

        page(erin, HISTORY);
        page(erin, HISTORY + "?limit=1");

        assertThat(gameRows()).isEqualTo(before);
    }

    // ------------------------------------------------------------------ helpers

    /** Every field of the spin result, compared by value (property order and JSON spelling do not matter). */
    private static void assertSameRound(JsonNode item, JsonNode spin) {
        List<String> itemFields = new ArrayList<>();
        item.fieldNames().forEachRemaining(itemFields::add);
        List<String> spinFields = new ArrayList<>();
        spin.fieldNames().forEachRemaining(spinFields::add);
        assertThat(itemFields).containsExactlyInAnyOrderElementsOf(spinFields);

        assertThat(UUID.fromString(item.path("roundId").asText())).isEqualTo(UUID.fromString(spin.path("roundId").asText()));
        assertThat(item.path("winningNumber").asInt()).isEqualTo(spin.path("winningNumber").asInt());
        assertThat(item.path("winningColor").asText()).isEqualTo(spin.path("winningColor").asText());
        // Bets in request order; within a bet, the same properties with the same values.
        assertThat(item.path("bets")).isEqualTo(spin.path("bets"));
        for (String coins : List.of("totalStake", "totalPayout", "balance")) {
            assertThat(item.path(coins).asLong()).as(coins).isEqualTo(spin.path(coins).asLong());
        }
        assertThat(Instant.parse(item.path("createdAt").asText())).isEqualTo(Instant.parse(spin.path("createdAt").asText()));
    }

    private JsonNode spin(Cookie session, String key, String body) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(post(SPINS).cookie(session).with(csrf)
                .contentType(MediaType.APPLICATION_JSON).content(body).header("Idempotency-Key", key)).andReturn().getResponse();
        assertThat(response.getStatus()).as(content(response)).isEqualTo(200);
        return json(response);
    }

    private JsonNode page(Cookie session, String uri) throws Exception {
        return json(expect(get(uri).cookie(session), 200));
    }

    private static List<JsonNode> items(JsonNode page) {
        List<JsonNode> items = new ArrayList<>();
        page.path("items").forEach(items::add);
        return items;
    }

    private static List<String> ids(JsonNode page) {
        return items(page).stream().map(item -> item.path("roundId").asText()).toList();
    }

    private static String bets(String... bets) {
        return "{\"bets\":[" + String.join(",", bets) + "]}";
    }

    private Cookie signIn(String email) throws Exception {
        MockHttpServletResponse login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")
                .with(csrf)
                .with(request -> {
                    request.setRemoteAddr("192.0.2.91");
                    return request;
                })).andReturn().getResponse();
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        return cookie(sessionCookie(login));
    }

    private long balance(Cookie session) throws Exception {
        return json(mockMvc.perform(get("/api/v1/wallet").cookie(session)).andReturn().getResponse()).path("balance").asLong();
    }

    /** Wallets, ledger, rounds and bets as text: unchanged by reads. */
    private String gameRows() {
        return jdbcTemplate.queryForObject("""
                SELECT (SELECT coalesce(string_agg(t::text, '|' ORDER BY t.id), '') FROM wallet_transactions t)
                    || (SELECT string_agg(w::text, '|' ORDER BY w.id) FROM wallets w)
                    || (SELECT coalesce(string_agg(r::text, '|' ORDER BY r.stake_transaction_id), '') FROM roulette_rounds r)
                    || (SELECT coalesce(string_agg(b::text, '|' ORDER BY b.id), '') FROM roulette_bets b)""", String.class);
    }

    private MockHttpServletResponse expect(MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
        String body = content(response);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        assertThat(CONTRACT.validateResponse(HISTORY, "GET", status, response.getContentType(), body))
                .as("GET %s %d vs openapi.yaml", HISTORY, status).isEmpty();
        return response;
    }

    private void expectProblem(MockHttpServletRequestBuilder request, ProblemCode code) throws Exception {
        assertThat(json(expect(request, code.status().value())).path("code").asText()).isEqualTo(code.name());
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }
}
