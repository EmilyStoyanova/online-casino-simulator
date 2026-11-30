import type { RouletteSpinResult } from '../../types/roulette'
import type { SpinPhase } from './useSpin'

/**
 * The main stage of the roulette page (visual redesign R6b), derived from the spin phase alone:
 * - `betting`: editing, the confirmation dialog and an unresolved spin;
 * - `spin`: a request in flight (also a retry) and the wheel turning to the server's number;
 * - `result`: the server's result, until the player chooses "Back to the table" (`dismissed`).
 */
export type Scene = 'betting' | 'spin' | 'result'

export function sceneOf(phase: SpinPhase, result: RouletteSpinResult | null, dismissed: RouletteSpinResult | null): Scene {
  if (phase.kind === 'submitting' || phase.kind === 'revealing') return 'spin'
  if (phase.kind === 'editing' && result !== null && result !== dismissed) return 'result'
  return 'betting'
}
