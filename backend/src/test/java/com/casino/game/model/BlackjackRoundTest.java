package com.casino.game.model;

import static com.casino.game.model.BlackjackAction.DOUBLE_DOWN;
import static com.casino.game.model.BlackjackAction.HIT;
import static com.casino.game.model.BlackjackAction.STAND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The rules of a round ({@code docs/plans/blackjack.md} §3 and §4.1) with fixed cards. */
class BlackjackRoundTest {

    @ParameterizedTest
    @CsvSource({
            "AS KD, 21, true", "AS AD, 12, true", "AS 6D, 17, true", "AS 6D TC, 17, false", "AS AD 9C, 21, true",
            "AS AD 9C TH, 21, false", "TS QD, 20, false", "TS QD 2C, 22, false", "9S 8D AC, 18, false", "5S 5D AC, 21, true"})
    void aHandCountsOneAceAsElevenOnlyWhileThatDoesNotExceed21(String cards, int total, boolean soft) {
        BlackjackHand hand = new BlackjackHand(Card.decode(cards.replace(" ", "")));

        assertThat(hand.total()).isEqualTo(total);
        assertThat(hand.soft()).isEqualTo(soft);
    }

    /** Cards in deal order: player, dealer, player, dealer, draws. Bet 10. */
    @ParameterizedTest(name = "{0} [{1}]: {2}, payout {4}")
    @CsvSource({
            // T2: a blackjack settles the round at once.
            "AS 9D KS 8D,          '',  BLACKJACK, 10, 25",
            "AS AD KS KD,          '',  PUSH,      10, 10",
            "TS AD KS KD,          '',  LOSS,      10, 0",
            "TS KD KS AD,          '',  LOSS,      10, 0",
            // T4: exactly 21 stands by itself; three cards are a win at 1:1, not a blackjack.
            "TS 9D 5S 8D 6C,       H,   WIN,       10, 20",
            "TS 5D 5S 6D 6C TC,    H,   PUSH,      10, 10",
            // T5: bust; the dealer draws nothing.
            "TS 5D 6S 6D KC,       H,   BUST,      10, 0",
            "2S 5D 3S 6D 4C KC 5C, HHH, BUST,      10, 0",
            // T6: stand.
            "TS TD QS 9D,          S,   WIN,       10, 20",
            "TS TD 9S 9D,          S,   PUSH,      10, 10",
            "TS TD 8S 9D,          S,   LOSS,      10, 0",
            "TS TD 2S 6D KC,       S,   WIN,       10, 20",
            "TS TD 2S 6D 5C,       S,   LOSS,      10, 0",
            "5S TD 5C 7D 4C,       HS,  LOSS,      10, 0",
            // The dealer stands on soft 17 and draws on soft 16.
            "TS AD 8S 6D 4C,       S,   WIN,       10, 20",
            "TS AD 8S 5D 2C,       S,   PUSH,      10, 10",
            // T7, T8: double down.
            "6S TD 5S 8D 9C,       D,   WIN,       20, 40",
            "6S TD 5S 8D 7C,       D,   PUSH,      20, 20",
            "6S TD 5S 8D 2C,       D,   LOSS,      20, 0",
            "TS TD 5S 8D 9C,       D,   BUST,      20, 0"})
    void everyWayToFinishARoundHasItsOutcomeAndPayout(String cards, String actions, BlackjackOutcome outcome, long stake, long payout) {
        BlackjackRound round = play(cards, actions);

        assertThat(round.status()).isEqualTo(BlackjackRoundStatus.SETTLED);
        assertThat(round.outcome()).isEqualTo(outcome);
        assertThat(round.totalStake()).isEqualTo(stake);
        assertThat(round.totalPayout()).isEqualTo(payout);
        assertThat(round.allowedActions()).isEmpty();
        assertThat(round.step()).isEqualTo(actions.length());
        for (BlackjackAction action : BlackjackAction.values()) {
            assertThatIllegalArgumentException().isThrownBy(() -> round.play(action));
        }
    }

    @Test
    void anOpenRoundShowsOnlyTheFirstDealerCardAndDoubleDownIsOnlyTheFirstAction() {
        BlackjackRound dealt = play("2S AD 3S 6D 4C 5C", "");
        BlackjackRound hit = dealt.play(HIT);

        assertThat(dealt.status()).isEqualTo(BlackjackRoundStatus.PLAYER_TURN);
        assertThat(dealt.allowedActions()).containsExactly(HIT, STAND, DOUBLE_DOWN);
        assertThat(dealt.visibleDealerHand().cards()).containsExactly(new Card(CardRank.ACE, CardSuit.DIAMONDS));
        assertThat(dealt.visibleDealerHand().total()).isEqualTo(11);
        assertThat(dealt.outcome()).isNull();
        assertThat(dealt.totalPayout()).isNull();
        assertThat(hit.playerHand().total()).isEqualTo(9);
        assertThat(hit.allowedActions()).containsExactly(HIT, STAND);
        assertThat(hit.visibleDealerHand().cards()).hasSize(1);
        assertThatIllegalArgumentException().isThrownBy(() -> hit.play(DOUBLE_DOWN));
        // Immutable: playing returned a new round.
        assertThat(dealt.step()).isZero();
        assertThat(hit.play(STAND).visibleDealerHand().cards()).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void theDealerDrawsNothingAfterABust() {
        assertThat(play("TS 5D 6S 6D KC", "H").visibleDealerHand().cards()).hasSize(2);
    }

    @Test
    void aStoredRoundIsRestoredToTheSameState() {
        BlackjackRound round = play("2S TD 3S 6D 4C 5C", "HH");

        BlackjackRound restored = BlackjackRound.restore(10, round.shoeCode(), round.actionCodes());

        assertThat(round.shoeCode()).hasSize(624).startsWith("2STD3S6D4C5C");
        assertThat(round.actionCodes()).isEqualTo("HH");
        assertThat(restored).usingRecursiveComparison().isEqualTo(round);
        assertThat(restored.play(STAND).visibleDealerHand()).isEqualTo(round.play(STAND).visibleDealerHand());
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.restore(10, round.shoeCode(), "SH"));
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.restore(10, round.shoeCode(), "X"));
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.restore(10, "1S".repeat(312), ""));
    }

    @Test
    void aRoundNeedsAnEvenBetAndACompleteShoe() {
        List<Card> shoe = StackedShoe.of("TS TD 9S 9D");
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.deal(0, shoe));
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.deal(15, shoe));
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.deal(10, shoe.subList(0, 311)));
        List<Card> wrong = new ArrayList<>(shoe);
        Collections.replaceAll(wrong, new Card(CardRank.TWO, CardSuit.CLUBS), new Card(CardRank.ACE, CardSuit.SPADES));
        assertThatIllegalArgumentException().isThrownBy(() -> BlackjackRound.deal(10, wrong));
    }

    @Test
    void theTextFormRevealsNoCard() {
        assertThat(play("2S TD 3S 6D", "")).hasToString("BlackjackRound[status=PLAYER_TURN, step=0]");
    }

    private static BlackjackRound play(String cards, String actions) {
        BlackjackRound round = BlackjackRound.deal(10, StackedShoe.of(cards));
        for (char code : actions.toCharArray()) {
            round = round.play(BlackjackAction.ofCode(code));
        }
        return round;
    }
}
