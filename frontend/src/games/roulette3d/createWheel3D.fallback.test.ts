import { beforeEach, describe, expect, it, vi } from 'vitest'
import { restingRotation } from '../roulette/wheelConfig'

/**
 * R6c: the 3D wheel falls back to the SVG wheel when its renderer cannot start. jsdom has no WebGL, so
 * only `WebGLRenderer` is replaced; everything else is the real module (the global test setup replaces
 * this module with the fake wheel, hence `importActual`). A lost context is checked in real Chrome.
 */
let makeRenderer: () => object = () => ({})
vi.mock('three', async (importOriginal) => ({
  ...(await importOriginal<typeof import('three')>()),
  WebGLRenderer: function WebGLRenderer() {
    return makeRenderer()
  },
}))

const load = () => vi.importActual<typeof import('./createWheel3D')>('./createWheel3D')

describe('R6c: SVG fallback when the 3D wheel cannot start', () => {
  beforeEach(() => {
    makeRenderer = () => ({})
  })

  it('shows the SVG wheel when no WebGL renderer can be created, and still shows the server number', async () => {
    makeRenderer = () => {
      throw new Error('Error creating WebGL context.')
    }
    const { createWheelGame } = await load()
    const parent = document.createElement('div')

    const game = createWheelGame(parent, { reducedMotion: false })
    await game.ready
    await game.spinTo(17)

    expect(parent.querySelector('svg[data-wheel="svg-fallback"]')).not.toBeNull()
    expect(parent.querySelector('g')).toHaveAttribute('transform', `rotate(${(restingRotation(17) * 180) / Math.PI})`)
    expect(parent.querySelector('canvas')).toBeNull()
    await expect(game.spinTo(37)).rejects.toThrow(RangeError)
    game.destroy()
    expect(parent.childElementCount).toBe(0)
    await expect(game.spinTo(5)).rejects.toThrow('The wheel is not shown.')
  })

  it('releases a renderer that failed while building the scene (jsdom has no 2D canvas for the numerals)', async () => {
    const renderer = {
      domElement: document.createElement('canvas'),
      dispose: vi.fn(),
      forceContextLoss: vi.fn(),
    }
    makeRenderer = () => renderer
    const { createWheelGame } = await load()
    const parent = document.createElement('div')

    const game = createWheelGame(parent, { reducedMotion: true })
    await game.ready

    expect(renderer.dispose).toHaveBeenCalledOnce()
    expect(renderer.forceContextLoss).toHaveBeenCalledOnce()
    expect(renderer.domElement.isConnected).toBe(false)
    expect(parent.querySelectorAll('svg[data-wheel="svg-fallback"]')).toHaveLength(1)
    await game.spinTo(0)
    expect(parent.querySelector('circle[visibility="visible"]')).not.toBeNull()
  })
})
