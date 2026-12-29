package com.casino.game.model;

import java.util.ArrayList;
import java.util.List;

/** Shoes with chosen first cards for tests. The deal order is player, dealer, player, dealer, then the drawn cards. */
public final class StackedShoe {

    private StackedShoe() {
    }

    /** A complete shoe that starts with {@code cards} (e.g. {@code "TS 6D 5H TC"}); the rest follows in a fixed order. */
    public static List<Card> of(String cards) {
        List<Card> first = Card.decode(cards.replace(" ", ""));
        List<Card> rest = new ArrayList<>();
        for (int deck = 0; deck < BlackjackRound.DECKS; deck++) {
            rest.addAll(Card.deck());
        }
        first.forEach(rest::remove);
        List<Card> shoe = new ArrayList<>(first);
        shoe.addAll(rest);
        return shoe;
    }
}
