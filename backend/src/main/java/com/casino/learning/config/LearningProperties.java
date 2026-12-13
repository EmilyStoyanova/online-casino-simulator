package com.casino.learning.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Quiz rules ({@code app.learning.*}). An invalid value stops the start-up.
 *
 * @param passPercent          share of correct answers needed to pass, in percent (80: 8 of 10)
 * @param rewardCoins          coins for the first pass of a quiz (100)
 * @param dailyRewardLimit     most learning reward coins per player and UTC day, by ledger entry time (200)
 * @param dailySubmissionLimit most submissions per player, quiz and UTC day (3)
 */
@ConfigurationProperties(prefix = "app.learning")
@Validated
public record LearningProperties(@DefaultValue("80") @Min(1) @Max(100) int passPercent,
                                 @DefaultValue("100") @Min(1) @Max(1_000_000) int rewardCoins,
                                 @DefaultValue("200") @Min(1) @Max(10_000_000) int dailyRewardLimit,
                                 @DefaultValue("3") @Min(1) @Max(100) int dailySubmissionLimit) {
}
