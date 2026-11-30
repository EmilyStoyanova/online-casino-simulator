import { canRenderWheel } from '../../games/roulette/canvasSupport'
import type { WheelGame } from '../../games/roulette/wheelGame'
import { hasWebGL } from '../../games/roulette3d/webglSupport'

/** What both wheel modules export: the Three.js wheel and its SVG fallback (ADR-0008). */
export interface WheelModule {
  createWheelGame: (parent: HTMLElement, options: { reducedMotion: boolean }) => WheelGame
}

let wheelModule: Promise<WheelModule> | null = null

/**
 * Loads the wheel's chunk once for the whole page (StrictMode's trial mount, the real mount and an early
 * preload share one request): the Three.js wheel, or only the small SVG wheel when the browser has no
 * WebGL. A failed load is forgotten, so a later mount can try again.
 */
export function loadWheelModule(doc: Document = document): Promise<WheelModule> {
  wheelModule ??= (hasWebGL(doc) ? import('../../games/roulette3d/createWheel3D') : import('../../games/roulette3d/createWheelSvg')).catch(
    (error: unknown) => {
      wheelModule = null
      throw error
    },
  )
  return wheelModule
}

/**
 * Starts downloading the wheel while the player reviews the bets, so it is ready when the spin scene
 * opens. Nothing is drawn and no game is created; without canvas support nothing is downloaded.
 */
export function preloadWheel(doc: Document = document): void {
  if (canRenderWheel(doc)) void loadWheelModule(doc).catch(() => undefined)
}
