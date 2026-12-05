package com.casino.common.email.service;

import java.util.Objects;

/**
 * Outcome of one delivery attempt. The distinction between {@link NotSent} and {@link Uncertain}
 * matters for links with a token: a token of an email that was certainly not sent can be discarded,
 * one of an email that may have been delivered must stay valid.
 */
public sealed interface DeliveryResult {

    /** A short code for the outbox ({@code failure_code}) and logs; never a message, address or token. */
    String code();

    /** The provider accepted the email. */
    record Sent(String messageId) implements DeliveryResult {
        @Override
        public String code() {
            return "SENT";
        }
    }

    /**
     * The email was certainly not accepted (connection refused, request rejected).
     *
     * @param retryable whether a later attempt can succeed (rate limit, rejected key or IP) or not
     *                  (invalid request)
     */
    record NotSent(String code, boolean retryable) implements DeliveryResult {
        public NotSent {
            Objects.requireNonNull(code, "code");
        }
    }

    /** The outcome is unknown (timeout, server error): the email may have been delivered. Retryable. */
    record Uncertain(String code) implements DeliveryResult {
        public Uncertain {
            Objects.requireNonNull(code, "code");
        }
    }
}
