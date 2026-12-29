package com.casino.game.service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import com.casino.game.model.BlackjackRound;
import com.casino.game.model.Card;
import org.springframework.stereotype.Component;

/**
 * The production shuffler: {@link Collections#shuffle(List, java.util.Random)} (Fisher–Yates) with a
 * {@link SecureRandom}, which is seeded by the JDK and thread-safe (see {@link SecureRandomRouletteWheel}).
 */
@Component
class SecureRandomCardShuffler implements CardShuffler {

    private final SecureRandom random;

    SecureRandomCardShuffler() {
        this(new SecureRandom());
    }

    /** For tests: a {@code SecureRandom} whose output the test controls. */
    SecureRandomCardShuffler(SecureRandom random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public List<Card> shuffledShoe() {
        List<Card> shoe = new ArrayList<>(BlackjackRound.SHOE_SIZE);
        for (int deck = 0; deck < BlackjackRound.DECKS; deck++) {
            shoe.addAll(Card.deck());
        }
        Collections.shuffle(shoe, random);
        return shoe;
    }
}
