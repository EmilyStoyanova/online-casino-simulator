import { useId, useState } from 'react'
import { ghostButton, primaryButton } from '../../components/buttonStyles'
import { focusRing } from '../../components/focusRing'
import { useI18n } from '../../i18n/useI18n'
import { BLACKJACK_LIMITS } from '../../types/blackjack'
import { ChipGraphic } from '../roulette/ChipGraphic'

const CHIPS = [10, 100, 500] as const

/**
 * The bet of the next round: chips add up to at most 500 coins, then "Deal" sends it. It starts empty after
 * every round, so each bet is a new decision. The balance check is feedback only; the server decides.
 */
export function BettingPanel({ balance, busy, onDeal }: { balance: number | null; busy: boolean; onDeal: (bet: number) => void }) {
  const { t, coins } = useI18n()
  const [bet, setBet] = useState(0)
  const headingId = useId()
  const hintId = useId()
  const tooHigh = balance !== null && bet > balance
  const blocked = busy || bet < BLACKJACK_LIMITS.minBet || tooHigh

  return (
    <section aria-labelledby={headingId} className="space-y-4">
      <h2 id={headingId} className="text-lg font-semibold text-ink">
        {t('blackjack.betHeading')}
      </h2>
      <div className="flex flex-wrap items-center gap-x-6 gap-y-4">
        <div role="group" aria-label={t('blackjack.chips')} className="flex gap-3">
          {CHIPS.map((chip) => (
            <button
              key={chip}
              type="button"
              aria-label={t('blackjack.addChip', { amount: coins(chip) })}
              disabled={busy || bet + chip > BLACKJACK_LIMITS.maxBet}
              onClick={() => setBet(bet + chip)}
              className={`relative flex size-14 items-center justify-center rounded-full shadow-panel transition enabled:hover:-translate-y-0.5 disabled:cursor-not-allowed disabled:opacity-40 ${focusRing}`}
            >
              <ChipGraphic value={chip} />
            </button>
          ))}
        </div>
        <p role="status" className="min-w-32 text-xl font-bold text-gold tabular-nums">
          {t('blackjack.bet', { amount: coins(bet) })}
        </p>
        <div className="flex gap-2">
          <button type="button" aria-disabled={blocked} aria-describedby={hintId} onClick={() => !blocked && onDeal(bet)} className={primaryButton}>
            {t('blackjack.deal')}
          </button>
          <button type="button" disabled={busy || bet === 0} onClick={() => setBet(0)} className={ghostButton}>
            {t('blackjack.clear')}
          </button>
        </div>
      </div>
      <p id={hintId} className="text-xs text-ink-muted">
        {tooHigh
          ? t('blackjack.betTooHigh')
          : t('blackjack.limits', {
              min: coins(BLACKJACK_LIMITS.minBet),
              max: coins(BLACKJACK_LIMITS.maxBet),
              step: BLACKJACK_LIMITS.betStep,
            })}
      </p>
    </section>
  )
}
