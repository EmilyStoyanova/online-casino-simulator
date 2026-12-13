package com.casino.learning.exception;

import java.time.Duration;
import java.util.Objects;

import com.casino.common.exception.ApiException;
import com.casino.common.exception.ProblemCode;
import org.springframework.http.HttpHeaders;

/**
 * The player already sent today's allowed submissions for this quiz: {@code 429 TOO_MANY_ATTEMPTS} with
 * {@code Retry-After} in whole seconds until the next UTC day.
 */
public class SubmissionLimitReachedException extends ApiException {

    private final Duration retryAfter;

    public SubmissionLimitReachedException(Duration retryAfter) {
        super(ProblemCode.TOO_MANY_ATTEMPTS, "You have used today's attempts for this quiz. Try again tomorrow.");
        this.retryAfter = Objects.requireNonNull(retryAfter, "retryAfter");
    }

    @Override
    public HttpHeaders headers() {
        long seconds = retryAfter.toSeconds() + (retryAfter.toNanosPart() > 0 ? 1 : 0);
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, seconds)));
        return headers;
    }
}
