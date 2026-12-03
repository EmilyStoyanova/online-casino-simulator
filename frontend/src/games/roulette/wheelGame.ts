/**
 * The React side's handle on one drawn roulette wheel: the Three.js wheel or its SVG fallback
 * (ADR-0008). The wheel never chooses a number and never sends a request.
 */
export interface WheelGame {
  /** Resolves when the wheel is drawn (never, if the wheel is destroyed first). */
  ready: Promise<void>
  /**
   * Turns the wheel to the server's `winningNumber` (0–36); resolves when it rests, also when the wheel
   * is destroyed during the turn. Rejects with a `RangeError` for anything else, and with an `Error`
   * once the wheel is destroyed (or destroyed before it was drawn).
   */
  spinTo: (winningNumber: number) => Promise<void>
  setReducedMotion: (reducedMotion: boolean) => void
  /** Stops the wheel and removes what it drew. Safe to call more than once. */
  destroy: () => void
}
