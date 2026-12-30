import { useId, useState } from 'react'
import { useI18n } from '../../i18n/useI18n'
import type { BlackjackHand } from '../../types/blackjack'
import { usePrefersReducedMotion } from '../roulette/usePrefersReducedMotion'
import { CardBack, CardGraphic } from './CardGraphic'
import { rankName, SUIT_NAME } from './cards'

/** Fixed classes instead of inline styles; more cards than this share the last delay. */
const DELAYS = [
  '',
  '[animation-delay:140ms]',
  '[animation-delay:280ms]',
  '[animation-delay:420ms]',
  '[animation-delay:560ms]',
  '[animation-delay:700ms]',
  '[animation-delay:840ms]',
] as const

/**
 * One hand on the felt: heading, value and cards in a row that overlaps and wraps on narrow screens. Every
 * card is named in text for screen readers. New cards slide in one after the other in the order of the deal
 * (`order` 0 player, 1 dealer); with reduced motion they appear at once.
 */
export function HandView({
  title,
  hand,
  hidden = false,
  order,
}: {
  title: string
  hand: BlackjackHand
  /** The dealer's hole card is face down. */
  hidden?: boolean
  order: 0 | 1
}) {
  const { t } = useI18n()
  const reducedMotion = usePrefersReducedMotion()
  const headingId = useId()
  // The number of cards that were already on the table when the hand last changed.
  const [shown, setShown] = useState({ hand, before: 0 })
  if (shown.hand !== hand) setShown({ hand, before: Math.min(shown.hand.cards.length, hand.cards.length) })
  const { before } = shown

  const animation = (index: number) => {
    if (reducedMotion) return ''
    const position = before === 0 ? index * 2 + order : Math.max(0, index - before)
    return `animate-deal ${DELAYS[Math.min(position, DELAYS.length - 1)] ?? ''}`
  }

  return (
    <section aria-labelledby={headingId} className="hand space-y-2">
      <div className="flex items-center justify-center gap-3">
        <h3 id={headingId} className="text-xs font-bold tracking-widest uppercase text-cream">
          {title}
        </h3>
        <p className="rounded-full ring-1 ring-gold/50 bg-navy-950/60 px-3 py-0.5 text-sm font-bold text-ink tabular-nums">
          {hand.soft && hand.total < 21 ? t('blackjack.softTotal', { total: hand.total }) : hand.total}
        </p>
      </div>
      <ul className="flex min-h-24 flex-wrap justify-center gap-y-2 pl-8 sm:min-h-32 sm:pl-10">
        {hand.cards.map((card, index) => (
          <li key={`${index}-${card.rank}-${card.suit}`} className={`-ml-8 sm:-ml-10 ${animation(index)}`}>
            <CardGraphic card={card} />
            <span className="sr-only">{t('card.name', { rank: rankName(card.rank, t), suit: t(SUIT_NAME[card.suit]) })}</span>
          </li>
        ))}
        {hidden && (
          <li key="hidden" className={`-ml-8 sm:-ml-10 ${animation(hand.cards.length)}`}>
            <CardBack />
            <span className="sr-only">{t('card.hidden')}</span>
          </li>
        )}
      </ul>
    </section>
  )
}
