import { canRenderWheel } from '../../games/roulette/canvasSupport'
import type { WheelGame } from '../../games/roulette/createWheelGame'
import { hasWebGL } from '../../games/roulette3d/webglSupport'

/** What every wheel renderer module exports (Phaser, the R6a Three.js prototype, its SVG fallback). */
export interface WheelModule {
  createWheelGame: (parent: HTMLElement, options: { reducedMotion: boolean }) => WheelGame
}

/**
 * The wheel renderer, chosen at build time (R6a prototype switch, ADR-0008): `VITE_WHEEL_RENDERER=three`
 * builds the Three.js wheel (with the SVG fallback when WebGL is missing); anything else keeps Phaser.
 * One build never requests both engines, so they are never loaded in the same session.
 */
export const WHEEL_RENDERER: 'phaser' | 'three' = import.meta.env.VITE_WHEEL_RENDERER === 'three' ? 'three' : 'phaser'

let wheelModule: Promise<WheelModule> | null = null

function importRenderer(doc: Document): Promise<WheelModule> {
  if (import.meta.env.VITE_WHEEL_RENDERER === 'three') {
    return hasWebGL(doc) ? import('../../games/roulette3d/createWheel3D') : import('../../games/roulette3d/createWheelSvg')
  }
  return import('../../games/roulette/createWheelGame')
}

/**
 * Loads the renderer's chunk once for the whole page (StrictMode's trial mount, the real mount and an
 * early preload share one request). A failed load is forgotten, so a later mount can try again.
 */
export function loadWheelModule(doc: Document = document): Promise<WheelModule> {
  wheelModule ??= importRenderer(doc).catch((error: unknown) => {
    wheelModule = null
    throw error
  })
  return wheelModule
}

/**
 * Starts downloading the wheel while the player reviews the bets, so it is ready when the spin scene
 * opens. Nothing is drawn and no game is created; without canvas support nothing is downloaded.
 */
export function preloadWheel(doc: Document = document): void {
  if (canRenderWheel(doc)) void loadWheelModule(doc).catch(() => undefined)
}
