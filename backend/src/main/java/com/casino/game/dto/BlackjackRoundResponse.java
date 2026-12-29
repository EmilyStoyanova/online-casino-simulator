package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.casino.game.model.BlackjackAction;
import com.casino.game.model.BlackjackOutcome;
import com.casino.game.model.BlackjackRound;
import com.casino.game.model.BlackjackRoundStatus;
import com.casino.game.model.PlayedBlackjackRound;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A round as its player may see it (contract schema {@code BlackjackRound}): the dealer's hole card only after
 * settlement, the shoe never.
 */
@Schema(name = "BlackjackRound")
public record BlackjackRoundResponse(
        @Schema(requiredMode = REQUIRED) UUID roundId,
        @Schema(requiredMode = REQUIRED) BlackjackRoundStatus status,
        @Schema(requiredMode = REQUIRED) int step,
        @Schema(requiredMode = REQUIRED) long bet,
        @Schema(requiredMode = REQUIRED) long totalStake,
        @Schema(requiredMode = REQUIRED) BlackjackHandResponse playerHand,
        @Schema(requiredMode = REQUIRED) BlackjackHandResponse dealerHand,
        @Schema(requiredMode = REQUIRED) boolean holeCardHidden,
        @Schema(requiredMode = REQUIRED) List<BlackjackAction> allowedActions,
        @Schema(requiredMode = REQUIRED) BlackjackOutcome outcome,
        @Schema(requiredMode = REQUIRED, nullable = true) Long totalPayout,
        @Schema(requiredMode = REQUIRED) long balance,
        @Schema(requiredMode = REQUIRED) Instant createdAt,
        @Schema(requiredMode = REQUIRED, nullable = true) Instant settledAt) {

    public BlackjackRoundResponse {
        allowedActions = List.copyOf(allowedActions);
    }

    public static BlackjackRoundResponse from(PlayedBlackjackRound played) {
        BlackjackRound round = played.round();
        return new BlackjackRoundResponse(played.roundId(), round.status(), round.step(), round.bet(), round.totalStake(),
                BlackjackHandResponse.from(round.playerHand()), BlackjackHandResponse.from(round.visibleDealerHand()),
                !round.isSettled(), round.allowedActions(), round.outcome(), round.totalPayout(), played.balance(),
                played.createdAt(), played.settledAt());
    }
}
