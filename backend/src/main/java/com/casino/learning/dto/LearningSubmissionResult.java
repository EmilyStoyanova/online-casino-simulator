package com.casino.learning.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.UUID;

import com.casino.learning.model.RewardStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The graded result of a submission (contract schema {@code LearningSubmissionResult}). The correct answers
 * are not revealed.
 *
 * @param rewardCoins coins credited by this submission; {@code null} unless {@code rewardStatus} is {@code GRANTED}
 * @param balance     the wallet balance right after the reward; {@code null} unless this request granted it
 *                    (a replay returns {@code null})
 */
@Schema(name = "LearningSubmissionResult")
public record LearningSubmissionResult(
        @Schema(requiredMode = REQUIRED) UUID submissionId,
        @Schema(requiredMode = REQUIRED) UUID quizId,
        @Schema(requiredMode = REQUIRED) int correctCount,
        @Schema(requiredMode = REQUIRED) int questionCount,
        @Schema(requiredMode = REQUIRED) boolean passed,
        @Schema(requiredMode = REQUIRED) RewardStatus rewardStatus,
        @Schema(requiredMode = REQUIRED, nullable = true) Integer rewardCoins,
        @Schema(requiredMode = REQUIRED, nullable = true) Long balance) {
}
