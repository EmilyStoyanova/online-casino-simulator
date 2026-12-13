package com.casino.learning.model;

/** Pure quiz rules, testable without a context. */
public final class QuizRules {

    /** Every question has exactly this many options. */
    public static final int OPTION_COUNT = 4;

    private QuizRules() {
    }

    /** Whether {@code correct} of {@code total} answers reach {@code passPercent} (integer arithmetic, no rounding up). */
    public static boolean passed(int correct, int total, int passPercent) {
        if (total <= 0 || correct < 0 || correct > total) {
            throw new IllegalArgumentException("0 <= correct <= total and total > 0 are required");
        }
        return correct * 100L >= (long) passPercent * total;
    }
}
