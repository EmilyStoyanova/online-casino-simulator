package com.casino.learning.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class QuizRulesTest {

    @Test
    void eightOfTenIsTheExactPassMark() {
        assertThat(QuizRules.passed(8, 10, 80)).isTrue();
        assertThat(QuizRules.passed(7, 10, 80)).isFalse();
        assertThat(QuizRules.passed(10, 10, 80)).isTrue();
        assertThat(QuizRules.passed(0, 10, 80)).isFalse();
        // Integer arithmetic, no rounding up: 7 of 9 is 77.8 %.
        assertThat(QuizRules.passed(7, 9, 78)).isFalse();
    }

    @Test
    void impossibleScoresAreProgrammingErrors() {
        assertThatThrownBy(() -> QuizRules.passed(11, 10, 80)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuizRules.passed(0, 0, 80)).isInstanceOf(IllegalArgumentException.class);
    }
}
