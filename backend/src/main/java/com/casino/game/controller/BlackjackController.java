package com.casino.game.controller;

import java.security.Principal;
import java.util.UUID;

import com.casino.game.dto.BlackjackActionRequest;
import com.casino.game.dto.BlackjackActiveRound;
import com.casino.game.dto.BlackjackRoundPage;
import com.casino.game.dto.BlackjackRoundResponse;
import com.casino.game.dto.BlackjackStartRequest;
import com.casino.game.service.BlackjackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Implements the {@code Blackjack} tag of {@code openapi.yaml}, for players only (as {@link RouletteController}).
 * The player is always the session principal. Requests carry a bet or an action with its step; cards, results
 * and balances come from {@link BlackjackService} alone.
 */
@RestController
@RequestMapping("/api/v1/games/blackjack")
@Tag(name = "Blackjack")
class BlackjackController {

    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String PROBLEM_DETAIL = "#/components/schemas/ProblemDetail";

    private final BlackjackService blackjackService;

    BlackjackController(BlackjackService blackjackService) {
        this.blackjackService = blackjackService;
    }

    @PostMapping(path = "/rounds", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "startBlackjackRound", summary = "Place a bet and deal a blackjack round",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "The dealt round, or the round of the same earlier request")
    @ApiResponse(responseCode = "400", description = "Invalid request; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "Another round is open, insufficient funds, idempotency key reused or balance limit",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "503", description = "The wallet stayed locked too long; the request can be repeated",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    BlackjackRoundResponse startBlackjackRound(
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true,
                    description = "Canonical UUID chosen by the client for this start; reused for its retries.")
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody BlackjackStartRequest request,
            @Parameter(hidden = true) Principal principal) {
        return BlackjackRoundResponse.from(blackjackService.start(userId(principal), idempotencyKey, request.bet()));
    }

    @GetMapping(path = "/rounds/active", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getActiveBlackjackRound", summary = "Get the signed-in player's open blackjack round",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "The open round, or null")
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "The signed-in user is not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    BlackjackActiveRound getActiveBlackjackRound(@Parameter(hidden = true) Principal principal) {
        return new BlackjackActiveRound(blackjackService.activeRound(userId(principal)).map(BlackjackRoundResponse::from).orElse(null));
    }

    @GetMapping(path = "/rounds/{roundId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getBlackjackRound", summary = "Get one of the signed-in player's blackjack rounds",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "The round")
    @ApiResponse(responseCode = "400", description = "The round id is not a UUID",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "The signed-in user is not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "404", description = "Unknown round, or a round of another player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    BlackjackRoundResponse getBlackjackRound(@PathVariable UUID roundId, @Parameter(hidden = true) Principal principal) {
        return BlackjackRoundResponse.from(blackjackService.round(userId(principal), roundId));
    }

    @PostMapping(path = "/rounds/{roundId}/actions", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "playBlackjackAction", summary = "Hit, stand or double down",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "The round after the action, or its current state for a repeated request")
    @ApiResponse(responseCode = "400", description = "Invalid request; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "404", description = "Unknown round, or a round of another player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "Another step, action not allowed, insufficient funds or balance limit",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "503", description = "The wallet stayed locked too long; the request can be repeated",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    BlackjackRoundResponse playBlackjackAction(@PathVariable UUID roundId, @Valid @RequestBody BlackjackActionRequest request,
            @Parameter(hidden = true) Principal principal) {
        return BlackjackRoundResponse.from(
                blackjackService.play(userId(principal), roundId, request.action(), request.step()));
    }

    @GetMapping(path = "/history", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listBlackjackRounds", summary = "List the signed-in player's settled blackjack rounds",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "One page of settled rounds, newest first")
    @ApiResponse(responseCode = "400", description = "Invalid limit or cursor",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "The signed-in user is not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    BlackjackRoundPage listBlackjackRounds(
            @Parameter(description = "Maximum number of rounds in the page.",
                    schema = @Schema(minimum = "1", maximum = "100", defaultValue = "20"))
            @RequestParam(name = "limit", defaultValue = "20") @Min(1) @Max(BlackjackService.MAX_PAGE_SIZE) int limit,
            @Parameter(description = "The nextCursor of the previous page; omitted for the first page.")
            @RequestParam(name = "cursor", required = false) String cursor,
            @Parameter(hidden = true) Principal principal) {
        return BlackjackRoundPage.from(blackjackService.listRounds(userId(principal), cursor, limit));
    }

    /** The principal's name is the user id ({@code SessionSignInService}). */
    private static UUID userId(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
