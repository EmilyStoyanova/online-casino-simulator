/**
 * Mirrors the blackjack schemas of `openapi.yaml` (0.14.0, tag `Blackjack`). Requests carry a bet or an
 * action with its step; cards, totals, results and balances always come from the server.
 */

export const BLACKJACK_ACTIONS = ['HIT', 'STAND', 'DOUBLE_DOWN'] as const
export const BLACKJACK_OUTCOMES = ['BLACKJACK', 'WIN', 'PUSH', 'LOSS', 'BUST'] as const
export const CARD_RANKS = [
  'ACE', 'TWO', 'THREE', 'FOUR', 'FIVE', 'SIX', 'SEVEN', 'EIGHT', 'NINE', 'TEN', 'JACK', 'QUEEN', 'KING',
] as const
export const CARD_SUITS = ['SPADES', 'HEARTS', 'DIAMONDS', 'CLUBS'] as const

export type BlackjackAction = (typeof BLACKJACK_ACTIONS)[number]
export type BlackjackOutcome = (typeof BLACKJACK_OUTCOMES)[number]
export type CardRank = (typeof CARD_RANKS)[number]
export type CardSuit = (typeof CARD_SUITS)[number]

/** Limits of `BlackjackStartRequest.bet`, for user feedback; the server enforces them. */
export const BLACKJACK_LIMITS = { minBet: 10, maxBet: 500, betStep: 10 } as const

export interface PlayingCard {
  rank: CardRank
  suit: CardSuit
}

/** The visible cards of one side and their value. */
export interface BlackjackHand {
  cards: PlayingCard[]
  total: number
  /** An ace counts 11. */
  soft: boolean
}

export interface BlackjackRound {
  roundId: string
  status: 'PLAYER_TURN' | 'SETTLED'
  /** Number of actions played; sent back with the next action. */
  step: number
  bet: number
  totalStake: number
  playerHand: BlackjackHand
  /** Only the dealer's first card while `holeCardHidden`. */
  dealerHand: BlackjackHand
  holeCardHidden: boolean
  allowedActions: BlackjackAction[]
  outcome: BlackjackOutcome | null
  /** Includes the stake; `null` while the round is open. */
  totalPayout: number | null
  /** Balance right after this round's latest ledger entry, not the current balance. */
  balance: number
  createdAt: string
  settledAt: string | null
}

export interface BlackjackActiveRound {
  round: BlackjackRound | null
}

export interface BlackjackRoundPage {
  items: BlackjackRound[]
  nextCursor: string | null
}
