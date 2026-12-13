package com.casino.learning.model;

/** What a submission meant for the player's reward (stored with it and returned again on a replay). */
public enum RewardStatus {

    /** Passed; the coins were credited (one {@code LEARNING_REWARD} ledger entry). */
    GRANTED,

    /** Passed, but this quiz was already rewarded: practice only. */
    ALREADY_REWARDED,

    /** Passed, but the reward would exceed today's limit; a later pass can still earn it. */
    DAILY_LIMIT_REACHED,

    /** Below the pass mark. */
    NOT_PASSED
}
