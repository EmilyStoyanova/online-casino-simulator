package com.casino.game.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.casino.game.model.BlackjackRound;
import com.casino.game.model.Card;
import com.casino.game.model.CardRank;
import org.junit.jupiter.api.Test;

class SecureRandomCardShufflerTest {

    private final SecureRandomCardShuffler shuffler = new SecureRandomCardShuffler();

    @Test
    void everyShoeHoldsSixCompleteDecksInANewOrder() {
        List<Card> first = shuffler.shuffledShoe();
        List<Card> second = shuffler.shuffledShoe();

        // deal() rejects anything but six complete decks.
        assertThat(BlackjackRound.deal(10, first)).isNotNull();
        assertThat(second).hasSameElementsAs(first).hasSize(312).isNotEqualTo(first);
    }

    @Test
    void theFirstAndTheLastCardAreUniformlyDistributedOverTheRanks() {
        int shoes = 26_000;
        Map<CardRank, Integer> first = new HashMap<>();
        Map<CardRank, Integer> last = new HashMap<>();
        for (int i = 0; i < shoes; i++) {
            List<Card> shoe = shuffler.shuffledShoe();
            first.merge(shoe.getFirst().rank(), 1, Integer::sum);
            last.merge(shoe.getLast().rank(), 1, Integer::sum);
        }
        // Chi-square with 12 degrees of freedom: 48 is exceeded by chance about 3 times in a million.
        for (Map<CardRank, Integer> counts : List.of(first, last)) {
            double expected = shoes / 13.0;
            double chiSquare = counts.values().stream().mapToDouble(count -> (count - expected) * (count - expected) / expected).sum();
            assertThat(counts).hasSize(13);
            assertThat(chiSquare).isLessThan(48);
        }
    }
}
