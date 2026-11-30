import { describe, expect, it, vi } from 'vitest'
import { EUROPEAN_WHEEL_ORDER } from '../../features/roulette/rouletteNumbers'
import { NEUTRAL_ROTATION, restingRotation } from '../roulette/wheelConfig'
import { BALL_LAUNCH_ANGLE, BALL_RADII, planSpin, pocketAt, poseAt, restingPose, SPIN3D_DURATION_MS } from './wheel3dMotion'

const TURN = 2 * Math.PI
const norm = (angle: number) => ((angle % TURN) + TURN) % TURN
/** The same angle, up to whole turns and float error. */
const sameAngle = (a: number, b: number) => Math.min(norm(a - b), TURN - norm(a - b)) < 1e-9
const STARTS = [NEUTRAL_ROTATION, 0, 1.234, 17.5, -3.3]

describe('R6a: the 3D wheel lands on the server number', () => {
  it.each(EUROPEAN_WHEEL_ORDER.map((value) => [value]))('rests the ball in the pocket of %i, from every start', (value) => {
    for (const start of STARTS) {
      const plan = planSpin(start, value)
      const end = poseAt(plan, SPIN3D_DURATION_MS)

      expect(end.done).toBe(true)
      expect(sameAngle(end.rotation, restingRotation(value))).toBe(true)
      // The ball is at the front (world angle 0), in its pocket, and that pocket is the server's number.
      expect(sameAngle(end.ballAngle, 0)).toBe(true)
      expect(end.ballRadius).toBe(BALL_RADII.pocket)
      expect(end.ballLift).toBe(0)
      expect(pocketAt(end.ballAngle, end.rotation, EUROPEAN_WHEEL_ORDER)).toBe(value)
      // Past the end nothing moves.
      expect(poseAt(plan, SPIN3D_DURATION_MS * 3)).toEqual(end)
    }
  })

  it('reveals nothing before the end: same launch point, same duration and the same track for every number', () => {
    for (const value of EUROPEAN_WHEEL_ORDER) {
      const start = poseAt(planSpin(NEUTRAL_ROTATION, value), 0)
      expect(sameAngle(start.ballAngle, BALL_LAUNCH_ANGLE)).toBe(true)
      expect(start.ballRadius).toBe(BALL_RADII.track)
      expect(start.done).toBe(false)
      expect(poseAt(planSpin(NEUTRAL_ROTATION, value), SPIN3D_DURATION_MS - 1).done).toBe(false)
    }
  })

  it('keeps the ball in its pocket after it dropped: no bounce into a neighbouring pocket', () => {
    for (const value of EUROPEAN_WHEEL_ORDER) {
      const plan = planSpin(NEUTRAL_ROTATION, value)
      for (let t = SPIN3D_DURATION_MS * 0.8; t <= SPIN3D_DURATION_MS; t += 50) {
        const pose = poseAt(plan, t)
        expect(pose.ballLift).toBe(0)
        expect(pocketAt(pose.ballAngle, pose.rotation, EUROPEAN_WHEEL_ORDER)).toBe(value)
      }
    }
  })

  it('moves the rotor forward only and the ball against it at first; no random source', () => {
    const random = vi.spyOn(Math, 'random')
    const plan = planSpin(NEUTRAL_ROTATION, 17)
    let previous = poseAt(plan, 0)
    for (let t = 16; t <= SPIN3D_DURATION_MS; t += 16) {
      const pose = poseAt(plan, t)
      expect(pose.rotation).toBeGreaterThanOrEqual(previous.rotation)
      previous = pose
    }
    expect(poseAt(plan, 200).ballAngle).toBeLessThan(poseAt(plan, 0).ballAngle)
    expect(random).not.toHaveBeenCalled()
  })

  it('reduced motion: the final pose at once', () => {
    for (const value of EUROPEAN_WHEEL_ORDER) {
      const pose = restingPose(value)
      expect(pose.done).toBe(true)
      expect(pocketAt(pose.ballAngle, pose.rotation, EUROPEAN_WHEEL_ORDER)).toBe(value)
    }
  })

  it('rejects anything but 0–36', () => {
    expect(() => planSpin(0, 37)).toThrow(RangeError)
    expect(() => planSpin(0, -1)).toThrow(RangeError)
    expect(() => planSpin(0, 1.5)).toThrow(RangeError)
  })
})
