package com.casino.learning.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A published quiz and the session player's standing (contract schema {@code LearningQuizSummary}).
 *
 * @param topic                {@code SPORTS}, {@code AUTOMOTIVE} or {@code GEOGRAPHY}
 * @param rewarded             whether the player already received this quiz's reward
 * @param submissionsLeftToday submissions the player may still send today (UTC)
 */
@Schema(name = "LearningQuizSummary")
public record LearningQuizSummary(
        @Schema(requiredMode = REQUIRED) UUID id,
        @Schema(requiredMode = REQUIRED) String slug,
        @Schema(requiredMode = REQUIRED) String topic,
        @Schema(requiredMode = REQUIRED) String titleEn,
        @Schema(requiredMode = REQUIRED) String titleBg,
        @Schema(requiredMode = REQUIRED) String descriptionEn,
        @Schema(requiredMode = REQUIRED) String descriptionBg,
        @Schema(requiredMode = REQUIRED) int questionCount,
        @Schema(requiredMode = REQUIRED) int passPercent,
        @Schema(requiredMode = REQUIRED) int rewardCoins,
        @Schema(requiredMode = REQUIRED) boolean rewarded,
        @Schema(requiredMode = REQUIRED) int submissionsLeftToday) {
}
