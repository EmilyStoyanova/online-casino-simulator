import type { MessageKey } from '../../i18n/translate'
import type { CardRank, CardSuit } from '../../types/blackjack'

/** The index printed on a card, the same in every language. */
export const RANK_INDEX: Record<CardRank, string> = {
  ACE: 'A', TWO: '2', THREE: '3', FOUR: '4', FIVE: '5', SIX: '6', SEVEN: '7', EIGHT: '8', NINE: '9', TEN: '10',
  JACK: 'J', QUEEN: 'Q', KING: 'K',
}

const FACE_NAMES: Partial<Record<CardRank, MessageKey>> = {
  ACE: 'card.ACE',
  JACK: 'card.JACK',
  QUEEN: 'card.QUEEN',
  KING: 'card.KING',
}

export const SUIT_NAME: Record<CardSuit, MessageKey> = {
  SPADES: 'card.SPADES',
  HEARTS: 'card.HEARTS',
  DIAMONDS: 'card.DIAMONDS',
  CLUBS: 'card.CLUBS',
}

/** The spoken name of a rank: a translated word for ace and face cards, otherwise the number. */
export function rankName(rank: CardRank, t: (key: MessageKey) => string): string {
  const key = FACE_NAMES[rank]
  return key === undefined ? RANK_INDEX[rank] : t(key)
}
