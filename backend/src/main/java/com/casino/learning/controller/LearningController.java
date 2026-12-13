package com.casino.learning.controller;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import com.casino.learning.dto.LearningQuizSummary;
import com.casino.learning.dto.LearningQuizView;
import com.casino.learning.dto.LearningSubmissionRequest;
import com.casino.learning.dto.LearningSubmissionResult;
import com.casino.learning.service.LearningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Implements the {@code Learning} tag of {@code openapi.yaml}: Academy quizzes for players only
 * ({@code SecurityConfig}: {@code /api/v1/learning/**} requires role {@code PLAYER}; the submission needs the
 * CSRF token). The player is always the session principal. Videos are not part of this API, so no reward can
 * depend on watching one.
 */
@RestController
@RequestMapping("/api/v1/learning")
@Tag(name = "Learning")
class LearningController {

    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String PROBLEM_DETAIL = "#/components/schemas/ProblemDetail";

    private final LearningService learningService;

    LearningController(LearningService learningService) {
        this.learningService = learningService;
    }

    @GetMapping(path = "/quizzes", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listLearningQuizzes", summary = "List the published quizzes",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "Published quizzes with the player's standing")
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "The signed-in user is not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    List<LearningQuizSummary> listLearningQuizzes(@Parameter(hidden = true) Principal principal) {
        return learningService.listQuizzes(userId(principal));
    }

    @GetMapping(path = "/quizzes/{quizId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getLearningQuiz", summary = "Get a quiz to answer (questions without answers)",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "The quiz, questions and options in a random order")
    @ApiResponse(responseCode = "400", description = "The quiz id is not a UUID",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "The signed-in user is not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "404", description = "Unknown or unpublished quiz",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    LearningQuizView getLearningQuiz(@PathVariable UUID quizId, @Parameter(hidden = true) Principal principal) {
        return learningService.getQuiz(userId(principal), quizId);
    }

    @PostMapping(path = "/quizzes/{quizId}/submissions", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "submitLearningQuiz", summary = "Submit the answers of a quiz",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "200", description = "The graded result, or the stored result of the same request")
    @ApiResponse(responseCode = "400", description = "Invalid answers or key; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "404", description = "Unknown or unpublished quiz",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "Idempotency key reused or balance limit; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Today's submissions for this quiz are used",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "500", description = "Unexpected error; nothing changed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "503", description = "The wallet stayed locked too long; retry with the same key",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    LearningSubmissionResult submitLearningQuiz(
            @PathVariable UUID quizId,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true,
                    description = "Canonical UUID chosen by the client for this submission; reused for its retries.")
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody LearningSubmissionRequest request,
            @Parameter(hidden = true) Principal principal) {
        return learningService.submit(userId(principal), quizId, idempotencyKey, request.answers());
    }

    /** The principal's name is the user id ({@code SessionSignInService}). */
    private static UUID userId(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
