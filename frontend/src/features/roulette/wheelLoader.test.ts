import { describe, expect, it } from 'vitest'
import { fakeWheel } from '../../test/fakeWheelGame'
import { loadWheelModule, WHEEL_RENDERER } from './wheelLoader'

describe('wheelLoader (R6a prototype switch)', () => {
  it('keeps Phaser unless the build sets VITE_WHEEL_RENDERER=three', async () => {
    expect(import.meta.env.VITE_WHEEL_RENDERER).toBeUndefined()
    expect(WHEEL_RENDERER).toBe('phaser')

    // The Phaser module (replaced by the test double in setup.ts) is the one that is loaded.
    const { createWheelGame } = await loadWheelModule()
    createWheelGame(document.createElement('div'), { reducedMotion: false })
    expect(fakeWheel.instances).toHaveLength(1)
  })
})
