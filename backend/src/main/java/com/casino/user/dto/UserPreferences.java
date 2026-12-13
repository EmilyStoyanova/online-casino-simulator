package com.casino.user.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * The signed-in user's preferences: the body and the answer of {@code GET/PUT /api/v1/users/me/preferences}.
 * Contract: {@code UserPreferences}.
 *
 * @param reducedMotion the in-app reduced-motion setting
 */
@Schema(name = "UserPreferences")
public record UserPreferences(@Schema(requiredMode = REQUIRED) @NotNull(message = "must not be null") ReducedMotion reducedMotion) {

    /** The preferences of a user who never changed them. */
    public static final UserPreferences DEFAULTS = new UserPreferences(ReducedMotion.SYSTEM);
}
