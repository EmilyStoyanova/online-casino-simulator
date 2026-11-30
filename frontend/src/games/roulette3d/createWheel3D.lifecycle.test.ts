import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { restingRotation } from '../roulette/wheelConfig'

/**
 * The lifecycle of the real Three.js wheel (R6d: the behaviour the removed Phaser tests covered). jsdom
 * has no WebGL and no 2D canvas, so only the WebGL renderer, the 2D context and `ResizeObserver` are
 * replaced; the scene, the motion, the render scheduling, the fallback and the disposal are the real
 * module (the global setup replaces it with the fake wheel, hence `importActual`).
 */
interface FakeRenderer {
  domElement: HTMLCanvasElement
  render: ReturnType<typeof vi.fn>
  dispose: ReturnType<typeof vi.fn>
  forceContextLoss: ReturnType<typeof vi.fn>
  compileAsync: ReturnType<typeof vi.fn>
  finishCompiling: () => void
}

let renderer: FakeRenderer
function fakeRenderer(): FakeRenderer {
  let finish: () => void = () => undefined
  const compiled = new Promise<void>((resolve) => {
    finish = resolve
  })
  return {
    domElement: document.createElement('canvas'),
    render: vi.fn(),
    dispose: vi.fn(),
    forceContextLoss: vi.fn(),
    compileAsync: vi.fn(() => compiled),
    finishCompiling: () => finish(),
    ...{ setPixelRatio: vi.fn(), setSize: vi.fn(), toneMapping: 0, toneMappingExposure: 1, outputColorSpace: '' },
  }
}
vi.mock('three', async (importOriginal) => ({
  ...(await importOriginal<typeof import('three')>()),
  WebGLRenderer: function WebGLRenderer() {
    return renderer
  },
}))

const load = () => vi.importActual<typeof import('./createWheel3D')>('./createWheel3D')
const svgAngle = (value: number) => `rotate(${(restingRotation(value) * 180) / Math.PI})`
const gradient = { addColorStop: () => undefined }
const context2d = { fillRect: () => undefined, fillText: () => undefined, createLinearGradient: () => gradient, createRadialGradient: () => gradient }

let disconnects = 0
let frames: ReturnType<typeof vi.spyOn>
let adds: ReturnType<typeof vi.spyOn>
let removes: ReturnType<typeof vi.spyOn>
/** `visibilitychange` listeners added and not removed. */
const visibilityListeners = () =>
  adds.mock.calls.filter(([type]: unknown[]) => type === 'visibilitychange').length -
  removes.mock.calls.filter(([type]: unknown[]) => type === 'visibilitychange').length

beforeEach(() => {
  renderer = fakeRenderer()
  disconnects = 0
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockImplementation(((type: string) => (type === '2d' ? context2d : null)) as never)
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      disconnect() {
        disconnects += 1
      }
    },
  )
  adds = vi.spyOn(document, 'addEventListener')
  removes = vi.spyOn(document, 'removeEventListener')
  frames = vi.spyOn(window, 'requestAnimationFrame')
})
afterEach(() => {
  vi.unstubAllGlobals()
})

async function drawnWheel(options = { reducedMotion: false }) {
  const { createWheelGame } = await load()
  const parent = document.createElement('div')
  const game = createWheelGame(parent, options)
  renderer.finishCompiling()
  await game.ready
  return { parent, game }
}

describe('R6d: the Three.js wheel lifecycle', () => {
  it('draws one frame once its shaders are compiled, and no frame while it stands still', async () => {
    const { parent } = await drawnWheel()

    expect(parent.querySelector('canvas')).toBe(renderer.domElement)
    expect(renderer.domElement).toHaveAttribute('aria-hidden', 'true')
    expect(renderer.render).toHaveBeenCalledOnce()
    expect(frames).not.toHaveBeenCalled()
  })

  it('validates the number at once, also before the wheel is drawn', async () => {
    const { createWheelGame } = await load()
    const game = createWheelGame(document.createElement('div'), { reducedMotion: false })

    await expect(game.spinTo(37)).rejects.toThrow(RangeError)
    await expect(game.spinTo(-1)).rejects.toThrow(RangeError)
  })

  it('refuses a spin that waits for a wheel destroyed before it was drawn, and releases everything once', async () => {
    const { createWheelGame } = await load()
    const parent = document.createElement('div')
    const game = createWheelGame(parent, { reducedMotion: false })
    const waiting = game.spinTo(17)

    game.destroy()
    game.destroy()

    await expect(waiting).rejects.toThrow('The wheel is not shown.')
    await expect(game.spinTo(5)).rejects.toThrow('The wheel is not shown.')
    expect(renderer.dispose).toHaveBeenCalledOnce()
    expect(renderer.forceContextLoss).toHaveBeenCalledOnce()
    expect(parent.childElementCount).toBe(0)
    expect(disconnects).toBe(1)
    expect(visibilityListeners()).toBe(0)
  })

  it('animates a spin with frames only while it runs, then rests', async () => {
    const { game } = await drawnWheel()
    renderer.render.mockClear()

    await game.spinTo(17)
    const framesOfTheSpin = frames.mock.calls.length
    const rendersOfTheSpin = renderer.render.mock.calls.length

    expect(framesOfTheSpin).toBeGreaterThan(10)
    expect(rendersOfTheSpin).toBe(framesOfTheSpin)
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(frames.mock.calls.length).toBe(framesOfTheSpin)
  }, 10_000)

  it('reduced motion: the final pose at once, with a single frame', async () => {
    const { game } = await drawnWheel({ reducedMotion: true })

    await game.spinTo(17)

    expect(frames).toHaveBeenCalledOnce()
  })

  it('switching reduced motion on during a spin ends it at once', async () => {
    const { game } = await drawnWheel()
    const spinning = game.spinTo(17)
    await new Promise((resolve) => setTimeout(resolve, 50))

    game.setReducedMotion(true)

    await expect(spinning).resolves.toBeUndefined()
  })

  it('a context lost while waiting: the neutral SVG wheel, which then shows the server number', async () => {
    const { parent, game } = await drawnWheel()

    renderer.domElement.dispatchEvent(new Event('webglcontextlost'))
    await Promise.resolve()

    expect(parent.querySelector('svg[data-wheel="svg-fallback"]')).not.toBeNull()
    expect(parent.querySelector('canvas')).toBeNull()
    expect(renderer.dispose).toHaveBeenCalledOnce()
    expect(visibilityListeners()).toBe(0)
    await game.spinTo(5)
    expect(parent.querySelector('svg g')).toHaveAttribute('transform', svgAngle(5))
  })

  it('a context lost during a spin: the spin ends on the SVG wheel with the server number', async () => {
    const { parent, game } = await drawnWheel()
    const spinning = game.spinTo(17)
    await new Promise((resolve) => setTimeout(resolve, 50))

    renderer.domElement.dispatchEvent(new Event('webglcontextlost'))
    await spinning

    expect(parent.querySelector('svg g')).toHaveAttribute('transform', svgAngle(17))
    expect(parent.querySelector('circle[visibility="visible"]')).not.toBeNull()
    expect(parent.querySelector('canvas')).toBeNull()
    game.destroy()
    expect(parent.childElementCount).toBe(0)
  })
})
