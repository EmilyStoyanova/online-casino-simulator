package com.casino.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Emailed link tokens: 32 bytes (256 bits) from an unseeded {@link SecureRandom}, Base64url without
 * padding (43 characters). Only the SHA-256 hash of a token is stored; with 256 bits of entropy a hash
 * without key is enough, and a database dump reveals no usable link.
 */
final class VerificationTokens {

    static final int TOKEN_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private VerificationTokens() {
    }

    /** A new token and its hash. */
    static Generated generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        String token = ENCODER.encodeToString(bytes);
        return new Generated(token, hash(token));
    }

    /** SHA-256 of the token's characters. */
    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException ex) {
            // Every Java platform must support SHA-256.
            throw new IllegalStateException(ex);
        }
    }

    /** A token and its hash; {@link #toString()} shows neither. */
    record Generated(String token, byte[] hash) {
        @Override
        public String toString() {
            return "Generated[]";
        }
    }
}
