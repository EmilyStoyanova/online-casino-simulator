package com.casino.game.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.casino.game.model.BlackjackAction;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

/** Body of {@code POST /api/v1/games/blackjack/rounds/{roundId}/actions}: the action and the step it was chosen for. */
@Schema(name = "BlackjackActionRequest")
public record BlackjackActionRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        @JsonDeserialize(using = StrictJson.EnumName.class)
        BlackjackAction action,

        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        @Min(0)
        @JsonDeserialize(using = StrictJson.OptionalInt.class)
        Integer step) {
}
