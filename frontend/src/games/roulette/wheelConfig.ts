import { EUROPEAN_WHEEL_ORDER, numberColor } from '../../features/roulette/rouletteNumbers'
import type { RouletteNumberColor } from '../../types/roulette'

/**
 * Geometry of the wheel shared by the Three.js wheel and its SVG fallback: pure functions, unit-tested.
 *
 * Angles are in radians, clockwise, measured from the reference point where the result is read (the
 * front of the 3D wheel, the bottom of the SVG wheel). The wheel's rotation `r` turns every pocket by
 * `r`; pocket `i` is centred at `i × POCKET_ANGLE + r`.
 *
 * Nothing here chooses a number: the target of a spin is always a number the server returned.
 */

export const POCKET_COUNT = EUROPEAN_WHEEL_ORDER.length
export const POCKET_ANGLE = (2 * Math.PI) / POCKET_COUNT
const FULL_TURN = 2 * Math.PI

/** Full turns before the wheel settles on the server's number (visual only). */
export const SPIN_TURNS = 5
/** Duration of a spin in milliseconds, the same for every outcome (not used with reduced motion). */
export const SPIN_DURATION_MS = 4500

/**
 * The rotation before any server result: the reference point is on the separator between two pockets
 * (0 and 26), so the resting wheel never looks as if a number had been drawn.
 */
export const NEUTRAL_ROTATION = POCKET_ANGLE / 2

/** The position of a number on the wheel (0 for zero, 1 for 32, …). */
export function pocketIndex(value: number): number {
  numberColor(value) // validates 0–36
  return EUROPEAN_WHEEL_ORDER.indexOf(value)
}

/** The pockets in drawing order with their centre angle and colour. */
export function pockets(): { value: number; index: number; centre: number; color: RouletteNumberColor }[] {
  return EUROPEAN_WHEEL_ORDER.map((value, index) => ({ value, index, centre: index * POCKET_ANGLE, color: numberColor(value) }))
}

function normalize(angle: number): number {
  const turned = angle % FULL_TURN
  return turned < 0 ? turned + FULL_TURN : turned
}

/** The rotation (0 … 2π) that puts the pocket of `value` at the reference point. */
export function restingRotation(value: number): number {
  return normalize(-pocketIndex(value) * POCKET_ANGLE)
}

/**
 * The rotation a spin ends at: clockwise from `current`, at least `turns` full turns, stopping with the
 * pocket of `value` at the reference point. Deterministic: the same inputs always give the same angle.
 */
export function spinTargetRotation(current: number, value: number, turns: number = SPIN_TURNS): number {
  const rest = restingRotation(value)
  return current + turns * FULL_TURN + normalize(rest - current)
}
