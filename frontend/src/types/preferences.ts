/** Mirrors the `UserPreferences` and `ReducedMotion` schemas of `openapi.yaml` (W6-4). */
export const REDUCED_MOTION_VALUES = ['SYSTEM', 'ON', 'OFF'] as const
export type ReducedMotion = (typeof REDUCED_MOTION_VALUES)[number]

export interface UserPreferences {
  reducedMotion: ReducedMotion
}
