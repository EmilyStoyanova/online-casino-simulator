import { useId, useState } from 'react'
import { compactSecondaryButton, secondaryButton } from '../../components/buttonStyles'
import { ModalDialog } from '../../components/ModalDialog'
import type { MessageKey } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { BLACKJACK_LIMITS } from '../../types/blackjack'

function Section({ title, lines }: { title: string; lines: readonly string[] }) {
  return (
    <div className="space-y-1">
      <h3 className="font-semibold text-ink">{title}</h3>
      {lines.map((line) => (
        <p key={line}>{line}</p>
      ))}
    </div>
  )
}

/**
 * The rules as a dialog, like "Odds and rules" of the roulette: static text from the contract. The house edge
 * is calculated in `docs/analysis/blackjack-house-edge.md` and confirmed with the game engine
 * (`BlackjackHouseEdgeTest`).
 */
export function BlackjackRules() {
  const { t, coins } = useI18n()
  const [open, setOpen] = useState(false)
  const headingId = useId()
  const example = BLACKJACK_LIMITS.minBet
  const payout = (key: MessageKey, returned: number) => t(key, { amount: coins(returned), bet: coins(example) })

  return (
    <>
      <button type="button" aria-haspopup="dialog" onClick={() => setOpen(true)} className={compactSecondaryButton}>
        {t('blackjack.rules')}
      </button>
      {open && (
        <ModalDialog labelledBy={headingId} onClose={() => setOpen(false)}>
          <div className="space-y-5 text-sm leading-relaxed text-ink-muted">
            <h2 id={headingId} tabIndex={-1} className="text-xl font-bold tracking-tight text-gold focus:outline-none">
              {t('blackjack.rules')}
            </h2>
            <Section title={t('blackjack.rules.goalHeading')} lines={[t('blackjack.rules.goal')]} />
            <Section
              title={t('blackjack.rules.playHeading')}
              lines={[t('blackjack.rules.hit'), t('blackjack.rules.stand'), t('blackjack.rules.double')]}
            />
            <Section title={t('blackjack.rules.dealerHeading')} lines={[t('blackjack.rules.dealer')]} />
            <Section
              title={t('blackjack.rules.payoutsHeading')}
              lines={[
                payout('blackjack.rules.payoutBlackjack', example * 2.5),
                payout('blackjack.rules.payoutWin', example * 2),
                payout('blackjack.rules.payoutPush', example),
                t('blackjack.rules.payoutLoss'),
              ]}
            />
            <Section title={t('odds.edgeHeading')} lines={[t('blackjack.rules.edge')]} />
            <Section
              title={t('rules.limitsHeading')}
              lines={[
                t('blackjack.limits', {
                  min: coins(BLACKJACK_LIMITS.minBet),
                  max: coins(BLACKJACK_LIMITS.maxBet),
                  step: BLACKJACK_LIMITS.betStep,
                }),
                t('blackjack.rules.missing'),
              ]}
            />
            <Section title={t('rules.resultsHeading')} lines={[t('blackjack.rules.server')]} />
            <button type="button" onClick={() => setOpen(false)} className={`${secondaryButton} w-full`}>
              {t('rules.close')}
            </button>
          </div>
        </ModalDialog>
      )}
    </>
  )
}
