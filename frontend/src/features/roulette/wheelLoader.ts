import { canRenderWheel } from '../../games/roulette/canvasSupport'

type WheelModule = typeof import('../../games/roulette/createWheelGame')
let wheelModule: Promise<WheelModule> | null = null

/**
 * Loads the Phaser chunk once for the whole page (StrictMode's trial mount, the real mount and an early
 * preload share one request). A failed load is forgotten, so a later mount can try again.
 */
export function loadWheelModule(): Promise<WheelModule> {
  wheelModule ??= import('../../games/roulette/createWheelGame').catch((error: unknown) => {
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
  if (canRenderWheel(doc)) void loadWheelModule().catch(() => undefined)
}
