package com.casino.game.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.casino.auth.config.SecurityConfig;
import com.casino.common.config.WebConfig;
import com.casino.common.exception.ProblemCode;
import com.casino.contract.OpenApiContract;
import com.casino.game.model.PlayedRound;
import com.casino.game.model.RoundHistoryPage;
import com.casino.game.model.RouletteBetColor;
import com.casino.game.model.RouletteDozen;
import com.casino.game.model.RouletteNumberColor;
import com.casino.game.model.RouletteSelection.Dozen;
import com.casino.game.model.RouletteSelection.RedBlack;
import com.casino.game.model.RouletteSelection.Straight;
import com.casino.game.model.SettledWager;
import com.casino.game.service.RouletteService;
import com.casino.wallet.exception.InvalidCursorException;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json31;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@code GET /api/v1/games/roulette/history} through the real security filter chain with a mocked
 * {@link RouletteService} (W6-1): the role rule, the player from the session only, the paging parameters
 * (the same rules and errors as the wallet history) and the response shape. Every response is validated
 * against {@code openapi.yaml}.
 */
@WebMvcTest(RouletteController.class)
@Import({SecurityConfig.class, WebConfig.class})
class RouletteHistoryControllerTest {

    private static final String HISTORY = "/api/v1/games/roulette/history";
    private static final UUID PLAYER = UUID.fromString("0b8f0c2e-5f3a-4c55-9d8e-2f6c1a7e9b10");
    private static final OpenApiContract CONTRACT = OpenApiContract.load();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RouletteService rouletteService;

    @Test
    void aPageListsTheStoredRoundsAsSpinResultsAndUsesTheDefaultLimit() throws Exception {
        when(rouletteService.listRounds(PLAYER, null, 20)).thenReturn(new RoundHistoryPage(List.of(
                new PlayedRound(UUID.fromString("9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d"), 8, RouletteNumberColor.BLACK,
                        List.of(new SettledWager(new Dozen(RouletteDozen.THIRD), 50, 0)), 50, 0, 1280,
                        Instant.parse("2026-11-20T10:17:45.000001Z")),
                new PlayedRound(UUID.fromString("6f1c2a0e-8b3d-4c55-9a7e-2f0d5b1e9c41"), 17, RouletteNumberColor.BLACK,
                        List.of(new SettledWager(new Straight(17), 10, 360), new SettledWager(new RedBlack(RouletteBetColor.RED), 20, 0)),
                        30, 360, 1330, Instant.parse("2026-11-20T10:15:30.123456Z"))), "djE6MTI"));

        MockHttpServletResponse response = expect(player(get(HISTORY)), 200);

        // The contract's "firstPage" example: each item has the spin result's shape, its own balance after the round.
        assertThat(body(response)).isEqualTo("""
                {"items":[{"roundId":"9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d","winningNumber":8,"winningColor":"BLACK",\
                "bets":[{"category":"DOZEN","dozen":"THIRD","amount":50,"payout":0}],"totalStake":50,"totalPayout":0,\
                "balance":1280,"createdAt":"2026-11-20T10:17:45.000001Z"},\
                {"roundId":"6f1c2a0e-8b3d-4c55-9a7e-2f0d5b1e9c41","winningNumber":17,"winningColor":"BLACK",\
                "bets":[{"category":"STRAIGHT","number":17,"amount":10,"payout":360},\
                {"category":"RED_BLACK","color":"RED","amount":20,"payout":0}],"totalStake":30,"totalPayout":360,\
                "balance":1330,"createdAt":"2026-11-20T10:15:30.123456Z"}],"nextCursor":"djE6MTI"}""");
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    }

    @Test
    void anEmptyHistoryIsAnEmptyPageWithANullCursor() throws Exception {
        when(rouletteService.listRounds(PLAYER, null, 20)).thenReturn(new RoundHistoryPage(List.of(), null));

        assertThat(body(expect(player(get(HISTORY)), 200))).isEqualTo("{\"items\":[],\"nextCursor\":null}");
    }

    @Test
    void limitAndCursorArePassedOnAndTheBoundsAreAccepted() throws Exception {
        when(rouletteService.listRounds(eq(PLAYER), any(), anyInt())).thenReturn(new RoundHistoryPage(List.of(), null));

        expect(player(get(HISTORY).param("limit", "1")), 200);
        expect(player(get(HISTORY).param("limit", "100").param("cursor", "djE6NDI")), 200);
        expect(player(get(HISTORY).param("limit", "007")), 200);

        verify(rouletteService).listRounds(PLAYER, null, 1);
        verify(rouletteService).listRounds(PLAYER, "djE6NDI", 100);
        verify(rouletteService).listRounds(PLAYER, null, 7);
    }

    @Test
    void aLimitOutsideOneToOneHundredIsAValidationError() throws Exception {
        for (String limit : new String[] {"0", "-1", "101", "2147483647"}) {
            JsonNode problem = json(expectProblem(player(get(HISTORY).param("limit", limit)), ProblemCode.VALIDATION_FAILED));
            List<String> fields = new ArrayList<>();
            problem.path("errors").forEach(error -> fields.add(error.path("field").asText()));
            assertThat(fields).as(limit).containsExactly("limit");
        }
        assertThat(json(expectProblem(player(get(HISTORY).param("limit", "101")), ProblemCode.VALIDATION_FAILED))
                .path("errors").get(0).path("message").asText()).isEqualTo("must be less than or equal to 100");
        verifyNoInteractions(rouletteService);
    }

    @Test
    void aLimitThatIsNotADecimalIntegerIsMalformed() throws Exception {
        for (String limit : new String[] {"ten", "1.5", "1e2", "99999999999", "0x10", "+5", " 5", "٥"}) {
            expectProblem(player(get(HISTORY).param("limit", limit)), ProblemCode.MALFORMED_REQUEST);
        }
        verifyNoInteractions(rouletteService);
    }

    @Test
    void aMalformedCursorIsAValidationErrorWithoutEchoingIt() throws Exception {
        when(rouletteService.listRounds(PLAYER, "forged", 20)).thenThrow(new InvalidCursorException());

        MockHttpServletResponse response = expectProblem(player(get(HISTORY).param("cursor", "forged")), ProblemCode.VALIDATION_FAILED);

        // The same error as the wallet history's.
        assertThat(json(response).path("errors").toString()).isEqualTo("[{\"field\":\"cursor\",\"message\":\"is not a valid cursor\"}]");
        assertThat(body(response)).doesNotContain("forged");
    }

    @Test
    void requestValuesNeverSelectAnotherPlayer() throws Exception {
        when(rouletteService.listRounds(PLAYER, null, 20)).thenReturn(new RoundHistoryPage(List.of(), null));
        String other = UUID.randomUUID().toString();

        expect(player(get(HISTORY).param("userId", other).param("playerId", other)), 200);

        verify(rouletteService).listRounds(PLAYER, null, 20);
    }

    @Test
    void anonymousUsersAreUnauthenticatedAndNonPlayersForbidden() throws Exception {
        expectProblem(get(HISTORY), ProblemCode.AUTHENTICATION_REQUIRED);
        expectProblem(get(HISTORY).with(user(PLAYER.toString()).roles("ADMIN")), ProblemCode.ACCESS_DENIED);
        verifyNoInteractions(rouletteService);
    }

    @Test
    void unexpectedErrorsAreGeneric() throws Exception {
        when(rouletteService.listRounds(PLAYER, null, 20)).thenThrow(new IllegalStateException("database is on fire " + PLAYER));

        assertThat(body(expectProblem(player(get(HISTORY)), ProblemCode.INTERNAL_ERROR)))
                .doesNotContain("fire", PLAYER.toString(), "IllegalStateException");
    }

    // ------------------------------------------------------------------ helpers

    private static MockHttpServletRequestBuilder player(MockHttpServletRequestBuilder request) {
        return request.with(user(PLAYER.toString()).roles("PLAYER"));
    }

    private MockHttpServletResponse expect(MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
        String body = body(response);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        assertThat(CONTRACT.validateResponse(HISTORY, "GET", status, response.getContentType(), body))
                .as("GET %s %d vs openapi.yaml: %s", HISTORY, status, body).isEmpty();
        return response;
    }

    private MockHttpServletResponse expectProblem(MockHttpServletRequestBuilder request, ProblemCode code) throws Exception {
        MockHttpServletResponse response = expect(request, code.status().value());
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(json(response).path("code").asText()).as(body(response)).isEqualTo(code.name());
        return response;
    }

    private static String body(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(body(response));
    }
}
