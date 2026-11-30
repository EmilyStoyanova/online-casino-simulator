import { Coins } from '../../components/Coins'
import { focusRing } from '../../components/focusRing'
import type { Message } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { ROULETTE_LIMITS } from '../../types/roulette'
import { totalStake, type SlipBet } from './betSlipReducer'
import { cellFor, cellText } from './rouletteTable'

/**
 * The bets of the slip, of the confirmation or of an unresolved attempt: name, bet type and odds,
 * amount, and (only while editing) a remove button. A server validation message is shown under its row.
 */
export function BetRows({
  bets,
  onRemove,
  errors,
}: {
  bets: readonly SlipBet[]
  onRemove?: (key: string) => void
  errors?: ReadonlyMap<string, readonly Message[]>
}) {
  const { t, locale, coins } = useI18n()
  return (
    <ul aria-label={t('slip.yourBets')} className="divide-y divide-line rounded-control border border-line bg-surface/40">
      {bets.map((bet) => {
        const text = cellText(cellFor(bet.selection), locale)
        const messages = (errors?.get(bet.key) ?? []).map((message) => t(message))
        return (
          <li key={bet.key} className="py-1.5 pr-1 pl-3">
            <div className="flex items-center gap-3">
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold break-words text-ink">{text.name}</p>
                <p className="text-xs text-ink-muted">
                  {text.betType} · <span className="whitespace-nowrap">{t('slip.pays', { odds: text.odds })}</span>
                </p>
              </div>
              <Coins amount={bet.amount} className="shrink-0 text-sm font-semibold text-ink" />
              {onRemove && (
                <button
                  type="button"
                  onClick={() => onRemove(bet.key)}
                  data-bet-key={bet.key}
                  aria-label={t('slip.remove', { name: text.name, amount: coins(bet.amount) })}
                  className={`flex size-11 shrink-0 items-center justify-center rounded-control text-ink-muted transition hover:bg-surface-overlay/70 hover:text-ink max-md:scroll-mb-24 md:size-9 ${focusRing}`}
                >
                  <span aria-hidden="true" className="text-base leading-none">
                    ✕
                  </span>
                </button>
              )}
            </div>
            {messages.map((message) => (
              <p key={message} className="mt-1 text-xs text-rose-300">
                {message}
              </p>
            ))}
          </li>
        )
      })}
    </ul>
  )
}

/** "Bets n of 10" and "Total stake": the only sum the client computes. */
export function Totals({ bets }: { bets: readonly SlipBet[] }) {
  const { t } = useI18n()
  return (
    <dl className="grid grid-cols-2 gap-y-1 text-sm">
      <dt className="text-ink-muted">{t('slip.bets')}</dt>
      <dd className="text-right tabular-nums text-ink">
        {t('slip.betsCount', { count: bets.length, max: ROULETTE_LIMITS.maxBets })}
      </dd>
      <dt className="text-ink-muted">{t('slip.totalStake')}</dt>
      <dd className="text-right font-semibold text-gold">
        <Coins amount={totalStake(bets)} />
      </dd>
    </dl>
  )
}
