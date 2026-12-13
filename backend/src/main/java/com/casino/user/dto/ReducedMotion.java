package com.casino.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The in-app reduced-motion setting ({@code user_preferences.reduced_motion}, V14). Contract: {@code ReducedMotion}. */
@Schema(name = "ReducedMotion", enumAsRef = true)
public enum ReducedMotion {
    /** Follow the operating system's "reduce motion" preference (the default). */
    SYSTEM,
    /** Always reduce motion. */
    ON,
    /** Never reduce motion. */
    OFF
}
