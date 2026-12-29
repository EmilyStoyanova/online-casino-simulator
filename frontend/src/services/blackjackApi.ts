import type { BlackjackAction, BlackjackActiveRound, BlackjackRound, BlackjackRoundPage } from '../types/blackjack'
import { apiGet, apiPost, type RequestOptions } from './apiClient'
import { IDEMPOTENCY_KEY_HEADER } from './rouletteApi'

const BLACKJACK_PATH = '/api/v1/games/blackjack'

/**
 * Places the bet and deals a round. The caller keeps `idempotencyKey` for every retry of the same start; the
 * server then returns that round in its current state and never charges twice. No `AbortSignal`: the round
 * may already exist when a page is left.
 */
export function startBlackjackRound(bet: number, idempotencyKey: string): Promise<BlackjackRound> {
  return apiPost<BlackjackRound>(`${BLACKJACK_PATH}/rounds`, { bet }, { headers: { [IDEMPOTENCY_KEY_HEADER]: idempotencyKey } })
}

/** The player's open round, or `null` in `round`. */
export function getActiveBlackjackRound(options: RequestOptions = {}): Promise<BlackjackActiveRound> {
  return apiGet<BlackjackActiveRound>(`${BLACKJACK_PATH}/rounds/active`, options)
}

export function getBlackjackRound(roundId: string): Promise<BlackjackRound> {
  return apiGet<BlackjackRound>(`${BLACKJACK_PATH}/rounds/${roundId}`)
}

/** Plays `action` on the hand of `step`; the server plays the same action at the same step only once. */
export function playBlackjackAction(roundId: string, action: BlackjackAction, step: number): Promise<BlackjackRound> {
  return apiPost<BlackjackRound>(`${BLACKJACK_PATH}/rounds/${roundId}/actions`, { action, step })
}

/** One page of the settled rounds, newest first; `cursor` is the previous page's `nextCursor`. */
export function listBlackjackRounds(cursor: string | null, options: RequestOptions = {}): Promise<BlackjackRoundPage> {
  const query = cursor === null ? 'limit=10' : `limit=10&cursor=${encodeURIComponent(cursor)}`
  return apiGet<BlackjackRoundPage>(`${BLACKJACK_PATH}/history?${query}`, options)
}
