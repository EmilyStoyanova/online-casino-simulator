package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.List;

import com.casino.game.model.BlackjackHand;
import com.casino.game.model.Card;
import io.swagger.v3.oas.annotations.media.Schema;

/** The visible cards of one side with their value (contract schema {@code BlackjackHand}). */
@Schema(name = "BlackjackHand")
public record BlackjackHandResponse(
        @Schema(requiredMode = REQUIRED) List<Card> cards,
        @Schema(requiredMode = REQUIRED) int total,
        @Schema(requiredMode = REQUIRED) boolean soft) {

    public BlackjackHandResponse {
        cards = List.copyOf(cards);
    }

    static BlackjackHandResponse from(BlackjackHand hand) {
        return new BlackjackHandResponse(hand.cards(), hand.total(), hand.soft());
    }
}
