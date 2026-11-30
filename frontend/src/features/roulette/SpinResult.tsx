import { useEffect, useId, useRef } from 'react'
import { card, cardDivider } from '../../components/cardStyles'
import { Coins } from '../../components/Coins'
import { focusRing } from '../../components/focusRing'
import type { MessageKey } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import type { RouletteNumberColor, RouletteSpinResult } from '../../types/roulette'
import { cellFor, cellText } from './rouletteTable'

const COLOR_NAME: Record<RouletteNumberColor, MessageKey> = { RED: 'color.RED', BLACK: 'color.BLACK', GREEN: 'color.GREEN' }

/** The wheel's pocket colours (design tokens, identical to the Phaser wheel). */
const badgeColor: Record<RouletteNumberColor, string> = {
  RED: 'bg-pocket-red',
  BLACK: 'bg-pocket-black ring-1 ring-line-strong',
  GREEN: 'bg-pocket-green',
}

/**
 * The server's result of one round (§5.7), rendered **only** from the `RouletteSpinResult`.
 * - Always visible: the winning number and the server's colour, the totals, the net result
 *   (`totalPayout − totalStake`: the contract's definition, arithmetic on two server values) and the
 *   balance right after the round.
 * - Behind "Round details": every bet in request order with Won/Lost (from `payout > 0`) and its payout,
 *   and when and in which round it was played.
 * Wins and losses share one layout and weight; there is no celebration and no "repeat bet". Focus moves
 * to the heading when a new round is shown (not when only the language changes).
 */
export function SpinResult({ result }: { result: RouletteSpinResult }) {
  const { t, rich, locale, coins, signedCoins, dateTime } = useI18n()
  const headingId = useId()
  const heading = useRef<HTMLHeadingElement>(null)
  const net = result.totalPayout - result.totalStake

  useEffect(() => {
    heading.current?.focus()
  }, [result.roundId])

  return (
    <section aria-labelledby={headingId} className={`${card} animate-fade-in space-y-5 max-sm:p-4`}>
      <h2 id={headingId} ref={heading} tabIndex={-1} className="text-lg font-semibold text-gold focus:outline-none">
        {t('result.heading')}
      </h2>
      <div className="flex items-center gap-5">
        <span
          aria-hidden="true"
          className={`flex size-20 shrink-0 items-center justify-center rounded-full text-3xl font-bold text-pocket-numeral tabular-nums shadow-card ring-4 ring-gold/60 ${badgeColor[result.winningColor]}`}
        >
          {result.winningNumber}
        </span>
        <p role="status" className="text-sm leading-relaxed text-ink-muted">
          <span className="block text-xl font-bold text-ink">
            {result.winningNumber} · {t(COLOR_NAME[result.winningColor])}
          </span>
          {t('result.summary', { stake: coins(result.totalStake), payout: coins(result.totalPayout), net: signedCoins(net) })}
        </p>
      </div>

      <dl className="grid grid-cols-2 gap-y-1.5 text-sm">
        <dt className="text-ink-muted">{t('slip.totalStake')}</dt>
        <dd className="text-right text-ink">
          <Coins amount={result.totalStake} />
        </dd>
        <dt className="text-ink-muted">{t('result.totalPayout')}</dt>
        <dd className="text-right text-ink">
          <Coins amount={result.totalPayout} />
        </dd>
        <dt className="text-ink-muted">{t('result.net')}</dt>
        <dd className="text-right tabular-nums text-ink">{signedCoins(net)}</dd>
        <dt className="text-ink-muted">{t('result.balanceAfter')}</dt>
        <dd className="text-right font-semibold text-gold">
          <Coins amount={result.balance} />
        </dd>
      </dl>

      <details className="group rounded-control border border-line px-3">
        <summary className={`flex min-h-11 cursor-pointer items-center justify-between gap-2 rounded-md text-sm font-semibold text-ink ${focusRing}`}>
          {t('result.details')}
          <span aria-hidden="true" className="text-ink-muted transition group-open:rotate-180">
            ▾
          </span>
        </summary>
        <div className="space-y-3 pb-3">
          <ul aria-label={t('result.betsLabel')} className={`${cardDivider} rounded-control border border-line`}>
            {result.bets.map((bet, index) => {
              const entry = cellFor(bet)
              return (
                <li key={`${entry.key}-${index}`} className="flex items-center gap-3 px-3 py-2 text-sm">
                  <div className="min-w-0 flex-1">
                    <p className="font-medium break-words text-ink">{cellText(entry, locale).name}</p>
                    <p className="text-xs text-ink-muted">{t('result.stake', { amount: coins(bet.amount) })}</p>
                  </div>
                  <div className="shrink-0 text-right">
                    <p className="text-xs font-semibold uppercase tracking-wide text-ink">
                      {bet.payout > 0 ? t('result.won') : t('result.lost')}
                    </p>
                    <p className="text-xs text-ink-muted">{t('result.payout', { amount: coins(bet.payout) })}</p>
                  </div>
                </li>
              )
            })}
          </ul>
          <p className="text-xs text-ink-muted">
            {rich('result.played', {
              time: <time dateTime={result.createdAt}>{dateTime(result.createdAt)}</time>,
              round: <span className="font-mono">{result.roundId.slice(0, 8)}</span>,
            })}
          </p>
        </div>
      </details>
    </section>
  )
}
