import { describe, expect, it } from 'vitest'
import { spinResult } from '../../test/fixtures'
import type { PendingSpin } from './pendingSpinStore'
import { sceneOf } from './scene'

const attempt = {} as PendingSpin

describe('sceneOf: the roulette page scene from the spin phase', () => {
  it('shows the betting table while editing, confirming and with an unresolved spin', () => {
    expect(sceneOf({ kind: 'editing' }, null, null)).toBe('betting')
    expect(sceneOf({ kind: 'confirming' }, null, null)).toBe('betting')
    expect(sceneOf({ kind: 'unresolved', attempt, message: { key: 'spin.notConfirmed' } }, null, null)).toBe('betting')
  })

  it('shows the wheel only after the confirmation: while a request (also a retry) is in flight and while revealing', () => {
    expect(sceneOf({ kind: 'submitting', attempt, retry: false }, null, null)).toBe('spin')
    expect(sceneOf({ kind: 'submitting', attempt, retry: true }, null, null)).toBe('spin')
    expect(sceneOf({ kind: 'revealing', result: spinResult }, null, null)).toBe('spin')
  })

  it('shows the result until it is dismissed, then the table again', () => {
    expect(sceneOf({ kind: 'editing' }, spinResult, null)).toBe('result')
    expect(sceneOf({ kind: 'editing' }, spinResult, spinResult)).toBe('betting')
    // A new result after a dismissed one is shown again.
    expect(sceneOf({ kind: 'editing' }, { ...spinResult }, spinResult)).toBe('result')
  })
})
