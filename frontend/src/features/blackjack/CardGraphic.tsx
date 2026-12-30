import type { CardSuit, PlayingCard } from '../../types/blackjack'
import { RANK_INDEX } from './cards'

/** Original suit shapes in a 20 × 21 box. */
const SUIT_PATH: Record<CardSuit, string> = {
  HEARTS: 'M10 20C-5 10 1-1 10 5 19-1 25 10 10 20Z',
  SPADES: 'M10 1C24 11 19 19 11 14L13 20H7L9 14C1 19-4 11 10 1Z',
  DIAMONDS: 'M10 0C12 4 15 8 18 10.5 15 13 12 17 10 21 8 17 5 13 2 10.5 5 8 8 4 10 0Z',
  CLUBS:
    'M10 1A4.6 4.6 0 0 1 13.6 8.4 4.6 4.6 0 1 1 11 14.6L13 20H7L9 14.6A4.6 4.6 0 1 1 6.4 8.4 4.6 4.6 0 0 1 10 1Z',
}

const RED_SUITS: ReadonlySet<CardSuit> = new Set(['HEARTS', 'DIAMONDS'])

// Pip centres in the 92 ? 128 card, leaving both indices clear.
function pipPositions(count: number): [number, number][] {
  if (count < 4) return count === 2 ? [[46, 26], [46, 102]] : [[46, 26], [46, 64], [46, 102]]
  const rows = count < 6 ? [26, 102] : count < 9 ? [26, 64, 102] : [22, 50, 78, 106]
  const centres = count === 10 ? [36, 92] : count === 8 ? [45, 83] : count === 7 ? [45] : count % 2 ? [64] : []
  return [...rows.flatMap<[number, number]>(y => [[34, y], [58, y]]), ...centres.map<[number, number]>(y => [46, y])]
}

const size = 'h-24 w-17 shrink-0 drop-shadow-[0_4px_4px_rgba(0,0,0,0.38)] sm:h-32 sm:w-23'

/**
 * A playing card with mirrored indices and suit pips. Ace and face
 * cards get a gold ring around it. Decorative: the hand names every card in text. The corner index stays
 * visible when the next card overlaps this one.
 */
export function CardGraphic({ card }: { card: PlayingCard }) {
  const ink = RED_SUITS.has(card.suit) ? 'fill-pocket-red' : 'fill-navy-950'
  const index = RANK_INDEX[card.rank]
  const court = card.rank === 'ACE' || card.rank === 'JACK' || card.rank === 'QUEEN' || card.rank === 'KING'
  const corner = (
    <>
      <text x="6" y="23" fontSize={index.length > 1 ? 18 : 21} fontWeight="800" letterSpacing={index.length > 1 ? -1.5 : 0}>
        {index}
      </text>
      <path d={SUIT_PATH[card.suit]} transform="translate(6 28) scale(0.68)" />
    </>
  )
  return (
    <svg viewBox="0 0 92 128" aria-hidden="true" focusable="false" className={size}>
      <rect x="1" y="1" width="90" height="126" rx="9" strokeWidth="1.5" className="fill-pocket-numeral stroke-navy-950/40" />
      <rect x="4.5" y="4.5" width="83" height="119" rx="6.5" fill="none" strokeWidth="0.75" className="stroke-bronze/40" />
      <g className={ink}>{corner}</g>
      <g className={ink} transform="rotate(180 46 64)">
        {corner}
      </g>
      {court && <circle cx="46" cy="64" r="23" strokeWidth="1.5" className="fill-gold/20 stroke-bronze" />}
      {court ? (
        <path d={SUIT_PATH[card.suit]} transform="translate(32 49.5) scale(1.4)" className={ink} />
      ) : (
        pipPositions(Number(index)).map(([x, y]) => (
          <path
            key={`${x}-${y}`}
            d={SUIT_PATH[card.suit]}
            transform={`translate(${x} ${y}) rotate(${y > 64 ? 180 : 0}) scale(.83) translate(-10 -10.5)`}
            className={ink}
          />
        ))
      )}
    </svg>
  )
}

/** The back of the dealer's hidden card: a lattice in the brand colours. */
export function CardBack() {
  return (
    <svg viewBox="0 0 92 128" aria-hidden="true" focusable="false" className={size}>
      <rect x="1" y="1" width="90" height="126" rx="9" strokeWidth="1.5" className="fill-pocket-numeral stroke-navy-950/40" />
      <rect x="6" y="6" width="80" height="116" rx="6" className="fill-royal" />
      <path
        d="M6 26 26 6M6 46 46 6M6 66 66 6M6 86 86 6M6 106 86 26M10 122 86 46M30 122 86 66M50 122 86 86M70 122 86 106M66 6 86 26M46 6 86 46M26 6 86 66M6 6 86 86M6 26 86 106M6 46 82 122M6 66 62 122M6 86 42 122M6 106 22 122"
        fill="none"
        strokeWidth="1"
        className="stroke-gold/35"
      />
      <circle cx="46" cy="64" r="15" strokeWidth="1.5" className="fill-royal-900 stroke-gold" />
      <path d={SUIT_PATH.SPADES} transform="translate(37 54) scale(0.9)" className="fill-gold" />
    </svg>
  )
}
