package com.casino.game.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

import com.casino.wallet.exception.InvalidCursorException;

/**
 * The opaque {@code nextCursor} of the round history (W6-1, {@code docs/plans/week-06.md}): URL-safe
 * Base64 without padding of {@code "v1:<stakeId>"}, where {@code stakeId} is the stake ledger entry of the
 * last (oldest) round of the page. The next page holds the session player's rounds with a lower stake
 * entry id. Same format and checks as the wallet history's cursor ({@code wallet.service.TransactionCursor},
 * package-private there), so both histories reject malformed values alike.
 *
 * <p>A cursor is only a position. It is neither signed nor tied to a player: any well-formed value is
 * accepted, whoever built it, and it proves neither ownership nor that this API issued it. That is safe
 * because the history query always selects the session player's rounds, so a cursor can only move
 * within them. Only the canonical spelling is accepted, so one position has exactly one cursor. At most
 * 30 characters, within the contract's 64.
 */
final class RoundCursor {

    private static final String VERSION = "v1:";
    private static final int MAX_LENGTH = 64;
    private static final Pattern ALPHABET = Pattern.compile("^[A-Za-z0-9_-]+$");
    private static final Pattern PAYLOAD = Pattern.compile("^v1:[1-9][0-9]{0,18}$");

    private RoundCursor() {
    }

    /** The cursor of the page that follows the round whose stake entry is {@code stakeId}. */
    static String after(long stakeId) {
        if (stakeId <= 0) {
            throw new IllegalArgumentException("Ledger entry ids are positive");
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString((VERSION + stakeId).getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * The stake entry id a cursor continues after.
     *
     * @throws InvalidCursorException if the value is not a well-formed cursor in its canonical spelling
     */
    static long decode(String cursor) {
        if (cursor == null || cursor.isEmpty() || cursor.length() > MAX_LENGTH || !ALPHABET.matcher(cursor).matches()) {
            throw new InvalidCursorException();
        }
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.US_ASCII);
        } catch (IllegalArgumentException ex) {
            throw new InvalidCursorException();
        }
        if (!PAYLOAD.matcher(payload).matches()) {
            throw new InvalidCursorException();
        }
        long stakeId;
        try {
            stakeId = Long.parseLong(payload.substring(VERSION.length()));
        } catch (NumberFormatException ex) {
            // More than Long.MAX_VALUE.
            throw new InvalidCursorException();
        }
        // Only the canonical encoding: no other spelling of the same position is accepted.
        if (!after(stakeId).equals(cursor)) {
            throw new InvalidCursorException();
        }
        return stakeId;
    }
}
