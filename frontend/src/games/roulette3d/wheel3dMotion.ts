import { POCKET_ANGLE, pocketIndex, restingRotation, SPIN_DURATION_MS, spinTargetRotation } from '../roulette/wheelConfig'

/**
 * The motion of the 3D wheel (R6a prototype): pure functions of time, without Three.js, so they are
 * unit-tested for every number.
 *
 * Angles are clockwise seen from above, measured from the front of the wheel (the side nearest the
 * camera). The rotor's rotation `R` moves a pocket at local angle `α` to the world angle `α + R`, as in
 * the 2D wheel (`wheelConfig`), so `restingRotation` and `spinTargetRotation` are reused unchanged.
 *
 * Nothing here chooses a number: a spin is always planned for the server's `winningNumber`, every
 * outcome takes the same time, and the ball is launched from the same world angle whatever the number.
 * There is no random source, no bounce across pockets and no slow-down for drama.
 */

/**
 * One duration for every outcome, the same as the Phaser wheel's, so the page's reveal limit
 * (`REVEAL_LIMIT_MS` = this + 3 s for loading) still covers the whole spin.
 */
export const SPIN3D_DURATION_MS = SPIN_DURATION_MS
/** Full turns of the rotor before it rests. */
export const ROTOR_TURNS = 2
/** Extra turns of the ball relative to the rotor (it runs against the rotor's direction). */
export const BALL_TURNS = 4
/** The world angle the ball is launched from (back left of the wheel), the same for every number. */
export const BALL_LAUNCH_ANGLE = Math.PI * 0.85
/** The ball runs on the track until this share of the spin, then drops… */
const DROP_START = 0.5
/** …and is in its pocket at this share; afterwards it rides with the rotor until both rest. */
const IN_POCKET = 0.8

/** Radii of the ball's path (wheel radius 1 = the outer edge of the number ring). */
export const BALL_RADII = { track: 1.19, pocket: 0.775 } as const

const FULL_TURN = 2 * Math.PI

function normalize(angle: number): number {
  const turned = angle % FULL_TURN
  return turned < 0 ? turned + FULL_TURN : turned
}

const easeOutCubic = (t: number) => 1 - (1 - t) ** 3
const easeOutQuart = (t: number) => 1 - (1 - t) ** 4
const smoothstep = (t: number) => t * t * (3 - 2 * t)
const clamp01 = (t: number) => Math.min(1, Math.max(0, t))

export interface SpinPlan {
  winningNumber: number
  /** The pocket's angle on the rotor. */
  pocketAngle: number
  startRotation: number
  endRotation: number
  /** The ball's angle relative to its pocket at launch; it shrinks to 0 when the ball is in the pocket. */
  ballOffset: number
}

export interface WheelPose {
  /** The rotor's rotation (clockwise, radians). */
  rotation: number
  /** The ball's world angle (clockwise from the front). */
  ballAngle: number
  ballRadius: number
  /** 1 while the ball runs on the track, 0 once it lies in its pocket. */
  ballLift: number
  done: boolean
}

/** Plans a spin from the rotor's current rotation to the server's number (RangeError for anything but 0–36). */
export function planSpin(currentRotation: number, winningNumber: number): SpinPlan {
  const pocketAngle = pocketIndex(winningNumber) * POCKET_ANGLE
  return {
    winningNumber,
    pocketAngle,
    startRotation: currentRotation,
    endRotation: spinTargetRotation(currentRotation, winningNumber, ROTOR_TURNS),
    ballOffset: normalize(BALL_LAUNCH_ANGLE - pocketAngle - currentRotation) + BALL_TURNS * FULL_TURN,
  }
}

/** Where the rotor and the ball are `elapsedMs` after the launch. */
export function poseAt(plan: SpinPlan, elapsedMs: number): WheelPose {
  const t = clamp01(elapsedMs / SPIN3D_DURATION_MS)
  const rotation = plan.startRotation + (plan.endRotation - plan.startRotation) * easeOutCubic(t)
  const settle = easeOutQuart(clamp01(t / IN_POCKET))
  const ballLift = 1 - smoothstep(clamp01((t - DROP_START) / (IN_POCKET - DROP_START)))
  return {
    rotation,
    ballAngle: plan.pocketAngle + rotation + plan.ballOffset * (1 - settle),
    ballRadius: BALL_RADII.pocket + (BALL_RADII.track - BALL_RADII.pocket) * ballLift,
    ballLift,
    done: t >= 1,
  }
}

/** The final pose without motion (reduced motion): the pocket of the number at the front, the ball in it. */
export function restingPose(winningNumber: number): WheelPose {
  return { rotation: restingRotation(winningNumber), ballAngle: 0, ballRadius: BALL_RADII.pocket, ballLift: 0, done: true }
}

/** The number whose pocket lies at `worldAngle` for a rotor at `rotation` (used by the tests). */
export function pocketAt(worldAngle: number, rotation: number, order: readonly number[]): number {
  const index = Math.round(normalize(worldAngle - rotation) / POCKET_ANGLE) % order.length
  return order[index] as number
}
