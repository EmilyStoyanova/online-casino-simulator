import { useId } from 'react'
import { primaryButton, secondaryButton } from '../../components/buttonStyles'
import type { MessageKey } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { BLACKJACK_ACTIONS, type BlackjackAction, type BlackjackRound } from '../../types/blackjack'

const LABEL: Record<BlackjackAction, MessageKey> = {
  HIT: 'blackjack.HIT',
  STAND: 'blackjack.STAND',
  DOUBLE_DOWN: 'blackjack.DOUBLE_DOWN',
}

/**
 * The actions the server allows for the open round. Buttons stay focusable while a request runs
 * (`aria-disabled`), so the keyboard focus is not lost between two hits.
 */
export function ActionBar({
  round,
  balance,
  busy,
  onAct,
}: {
  round: BlackjackRound
  balance: number | null
  busy: boolean
  onAct: (action: BlackjackAction) => void
}) {
  const { t, coins } = useI18n()
  const hintId = useId()
  const canDouble = round.allowedActions.includes('DOUBLE_DOWN')
  const tooExpensive = balance !== null && balance < round.bet

  return (
    <div className="space-y-3">
      <div role="group" aria-label={t('blackjack.actions')} className="flex flex-wrap gap-3">
        {BLACKJACK_ACTIONS.filter((action) => round.allowedActions.includes(action)).map((action) => {
          const double = action === 'DOUBLE_DOWN'
          const blocked = busy || (double && tooExpensive)
          return (
            <button
              key={action}
              type="button"
              aria-disabled={blocked}
              aria-describedby={double ? hintId : undefined}
              onClick={() => !blocked && onAct(action)}
              className={`min-h-12 flex-1 sm:flex-none sm:px-8 ${double ? secondaryButton : primaryButton}`}
            >
              {t(LABEL[action])}
            </button>
          )
        })}
      </div>
      {canDouble && (
        <p id={hintId} className="text-xs text-ink-muted">
          {t(tooExpensive ? 'blackjack.doubleTooExpensive' : 'blackjack.doubleHint', { amount: coins(round.bet) })}
        </p>
      )}
    </div>
  )
}
