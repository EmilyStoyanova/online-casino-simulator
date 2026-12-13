package com.casino.learning.exception;

import java.util.List;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.FieldViolation;

/**
 * Answers that do not cover every question of the quiz exactly once: {@code 400 VALIDATION_FAILED} with the
 * field {@code answers}. Nothing is written.
 */
public class InvalidAnswersException extends ApiException {

    public InvalidAnswersException() {
        super(List.of(new FieldViolation("answers", "must answer every question of the quiz exactly once")));
    }
}
