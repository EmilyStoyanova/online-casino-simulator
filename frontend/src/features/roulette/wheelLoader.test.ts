import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fakeWheel } from '../../test/fakeWheelGame'

/** Marks which renderer module was loaded. */
const renderer = (name: string) => () => ({ createWheelGame: () => name })

describe('wheelLoader (ADR-0008, R6c)', () => {
  beforeEach(() => {
    vi.resetModules() // the loader keeps the loaded module for the page
  })

  it('loads the Three.js wheel by default when WebGL exists, never Phaser', async () => {
    vi.doMock('../../games/roulette3d/createWheel3D', renderer('three'))
    vi.doMock('../../games/roulette3d/createWheelSvg', renderer('svg'))
    vi.doMock('../../games/roulette/createWheelGame', renderer('phaser'))
    const { loadWheelModule, WHEEL_RENDERER } = await import('./wheelLoader')

    expect(import.meta.env.VITE_WHEEL_RENDERER).toBeUndefined()
    expect(WHEEL_RENDERER).toBe('three')
    const { createWheelGame } = await loadWheelModule()
    expect(createWheelGame(document.createElement('div'), { reducedMotion: false })).toBe('three')
  })

  it('loads the SVG wheel without WebGL, and neither engine', async () => {
    fakeWheel.webglSupported = false
    vi.doMock('../../games/roulette3d/createWheel3D', renderer('three'))
    vi.doMock('../../games/roulette3d/createWheelSvg', renderer('svg'))
    vi.doMock('../../games/roulette/createWheelGame', renderer('phaser'))
    const { loadWheelModule } = await import('./wheelLoader')

    const { createWheelGame } = await loadWheelModule()
    expect(createWheelGame(document.createElement('div'), { reducedMotion: false })).toBe('svg')
  })

  it('draws the real SVG wheel in that case', async () => {
    fakeWheel.webglSupported = false
    vi.doUnmock('../../games/roulette3d/createWheelSvg') // the marker of the test above
    const { loadWheelModule } = await import('./wheelLoader')
    const parent = document.createElement('div')

    const { createWheelGame } = await loadWheelModule()
    createWheelGame(parent, { reducedMotion: false })
    expect(parent.querySelector('svg[data-wheel="svg-fallback"]')).not.toBeNull()
    expect(fakeWheel.instances).toHaveLength(0)
  })
})
