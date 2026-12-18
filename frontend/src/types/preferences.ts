/** Mirrors the `UserPreferences` and `ReducedMotion` schemas of `openapi.yaml` (W6-4, W6-5). */
export const REDUCED_MOTION_VALUES = ['SYSTEM', 'ON', 'OFF'] as const
export type ReducedMotion = (typeof REDUCED_MOTION_VALUES)[number]

export interface UserPreferences {
  reducedMotion: ReducedMotion
  /** Sound effects; off by default. */
  soundEnabled: boolean
}

/** The preferences of visitors and of users who never changed them. */
export const DEFAULT_PREFERENCES: UserPreferences = { reducedMotion: 'SYSTEM', soundEnabled: false }
