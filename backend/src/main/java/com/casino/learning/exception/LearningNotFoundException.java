package com.casino.learning.exception;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;

/** An unknown or unpublished quiz: {@code 404 NOT_FOUND}. */
public class LearningNotFoundException extends ApiException {

    public LearningNotFoundException() {
        super(ProblemCode.NOT_FOUND);
    }
}
