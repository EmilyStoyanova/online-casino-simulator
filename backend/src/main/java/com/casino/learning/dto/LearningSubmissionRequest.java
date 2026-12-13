package com.casino.learning.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/learning/quizzes/{quizId}/submissions} (contract schema
 * {@code LearningSubmission}): one answer per question of the quiz. Anything else in the body (scores,
 * rewards, user ids) is ignored; the server grades.
 */
@Schema(name = "LearningSubmission")
public record LearningSubmissionRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        @Size(min = 1, max = 50)
        List<@NotNull(message = "must not be null") @Valid Answer> answers) {

    public LearningSubmissionRequest {
        answers = answers == null ? null : Collections.unmodifiableList(new ArrayList<>(answers));
    }

    /** The chosen option ({@code optionIndex}, its stable identifier) of one question. */
    @Schema(name = "LearningAnswer")
    public record Answer(
            @Schema(requiredMode = REQUIRED) @NotNull(message = "must not be null") UUID questionId,
            @Schema(requiredMode = REQUIRED, minimum = "0", maximum = "3")
            @NotNull(message = "must not be null") @Min(0) @Max(3) Integer optionIndex) {
    }
}
