import { useCallback, useEffect, useId, useRef, useState } from 'react'
import { compactSecondaryButton } from '../../components/buttonStyles'
import { card, cardDivider } from '../../components/cardStyles'
import { useI18n } from '../../i18n/useI18n'
import { listBlackjackRounds } from '../../services/blackjackApi'
import type { BlackjackRound } from '../../types/blackjack'

interface HistoryState {
  readonly status: 'loading' | 'loaded' | 'failed'
  readonly items: readonly BlackjackRound[]
  readonly nextCursor: string | null
}

/** The player's settled rounds, newest first. `latest` (the last settled round) reloads the first page. */
export function BlackjackHistory({ latest }: { latest: string | null }) {
  const { t, coins, dateTime } = useI18n()
  const headingId = useId()
  const [state, setState] = useState<HistoryState>({ status: 'loading', items: [], nextCursor: null })
  const request = useRef<AbortController | null>(null)

  const load = useCallback((cursor: string | null) => {
    request.current?.abort()
    const controller = new AbortController()
    request.current = controller
    listBlackjackRounds(cursor, { signal: controller.signal }).then(
      (page) => {
        if (controller.signal.aborted) return
        setState((previous) => ({
          status: 'loaded',
          items: cursor === null ? page.items : [...previous.items, ...page.items],
          nextCursor: page.nextCursor,
        }))
      },
      () => {
        if (!controller.signal.aborted) setState((previous) => ({ ...previous, status: 'failed' }))
      },
    )
  }, [])

  useEffect(() => {
    load(null)
    return () => request.current?.abort()
  }, [latest, load])

  const more = (cursor: string | null) => {
    setState((previous) => ({ ...previous, status: 'loading' }))
    load(cursor)
  }

  return (
    <section aria-labelledby={headingId} className={`${card} space-y-4`}>
      <h2 id={headingId} className="text-lg font-semibold text-ink">
        {t('blackjack.history')}
      </h2>
      {state.items.length > 0 && (
        <ul className={cardDivider}>
          {state.items.map((round) => (
            <li key={round.roundId} className="flex flex-wrap justify-between gap-x-4 gap-y-1 py-2.5 text-sm">
              <div>
                <p className="font-semibold text-ink">{round.outcome && t(`blackjack.outcome.${round.outcome}`)}</p>
                <p className="text-xs text-ink-muted">
                  {t('blackjack.historyTotals', { player: round.playerHand.total, dealer: round.dealerHand.total })}
                </p>
              </div>
              <div className="sm:text-right">
                <p className="text-ink">
                  {t('blackjack.historyStake', { stake: coins(round.totalStake), payout: coins(round.totalPayout ?? 0) })}
                </p>
                <p className="text-xs text-ink-muted">
                  <time dateTime={round.createdAt}>{dateTime(round.createdAt)}</time>
                </p>
              </div>
            </li>
          ))}
        </ul>
      )}
      <p role="status" className="text-sm text-ink-muted empty:hidden">
        {state.status === 'loading' && t('common.loading')}
        {state.status === 'failed' && t('blackjack.historyFailed')}
        {state.status === 'loaded' && state.items.length === 0 && t('blackjack.historyEmpty')}
      </p>
      {state.status === 'failed' && (
        <button type="button" onClick={() => more(state.nextCursor)} className={compactSecondaryButton}>
          {t('common.tryAgain')}
        </button>
      )}
      {state.status === 'loaded' && state.nextCursor !== null && (
        <button type="button" onClick={() => more(state.nextCursor)} className={compactSecondaryButton}>
          {t('blackjack.historyOlder')}
        </button>
      )}
    </section>
  )
}
