package com.casino.game.model;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.swagger.v3.oas.annotations.media.Schema;

/** One playing card (contract schema {@code PlayingCard}). Stored as two characters, for example {@code AS}, {@code TD}. */
@Schema(name = "PlayingCard")
public record Card(
        @Schema(requiredMode = REQUIRED) CardRank rank,
        @Schema(requiredMode = REQUIRED) CardSuit suit) {

    private static final int CODE_LENGTH = 2;
    private static final Map<String, Card> BY_CODE = new HashMap<>();

    static {
        for (Card card : deck()) {
            BY_CODE.put(card.code(), card);
        }
    }

    public Card {
        Objects.requireNonNull(rank, "rank");
        Objects.requireNonNull(suit, "suit");
    }

    /** The 52 cards of one deck in a fixed order. */
    public static List<Card> deck() {
        List<Card> cards = new ArrayList<>();
        for (CardSuit suit : CardSuit.values()) {
            for (CardRank rank : CardRank.values()) {
                cards.add(new Card(rank, suit));
            }
        }
        return List.copyOf(cards);
    }

    /** The stored form of {@code cards}: two characters each, without separators. */
    static String encode(List<Card> cards) {
        StringBuilder codes = new StringBuilder(cards.size() * CODE_LENGTH);
        cards.forEach(card -> codes.append(card.code()));
        return codes.toString();
    }

    /** Reads {@link #encode} back. The message of a failure names no card: the value may be an open shoe. */
    static List<Card> decode(String codes) {
        if (codes.length() % CODE_LENGTH != 0) {
            throw new IllegalArgumentException("Not a list of cards");
        }
        List<Card> cards = new ArrayList<>(codes.length() / CODE_LENGTH);
        for (int i = 0; i < codes.length(); i += CODE_LENGTH) {
            Card card = BY_CODE.get(codes.substring(i, i + CODE_LENGTH));
            if (card == null) {
                throw new IllegalArgumentException("Not a list of cards");
            }
            cards.add(card);
        }
        return List.copyOf(cards);
    }

    private String code() {
        return "" + rank.code() + suit.code();
    }
}
