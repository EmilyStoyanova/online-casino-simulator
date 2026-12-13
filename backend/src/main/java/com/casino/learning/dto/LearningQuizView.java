package com.casino.learning.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A quiz to answer (contract schema {@code LearningQuiz}): its questions and options in a random order, each
 * with its stable identifier. It never contains the correct answers.
 */
@Schema(name = "LearningQuiz")
public record LearningQuizView(
        @Schema(requiredMode = REQUIRED) LearningQuizSummary quiz,
        @Schema(requiredMode = REQUIRED) List<Question> questions) {

    public LearningQuizView {
        questions = List.copyOf(questions);
    }

    /** One question; an answer names its {@code id} and the {@code index} of the chosen option. */
    @Schema(name = "LearningQuestion")
    public record Question(
            @Schema(requiredMode = REQUIRED) UUID id,
            @Schema(requiredMode = REQUIRED) String promptEn,
            @Schema(requiredMode = REQUIRED) String promptBg,
            @Schema(requiredMode = REQUIRED) List<Option> options) {

        public Question {
            options = List.copyOf(options);
        }
    }

    /** One option; {@code index} is its stable identifier (0–3), independent of the shown order. */
    @Schema(name = "LearningOption")
    public record Option(
            @Schema(requiredMode = REQUIRED) int index,
            @Schema(requiredMode = REQUIRED) String en,
            @Schema(requiredMode = REQUIRED) String bg) {
    }
}
