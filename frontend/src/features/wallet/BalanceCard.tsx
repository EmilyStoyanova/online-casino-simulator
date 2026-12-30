import { useId } from 'react'
import { compactSecondaryButton } from '../../components/buttonStyles'
import { card } from '../../components/cardStyles'
import { CoinIcon } from '../../components/CoinIcon'
import { Coins } from '../../components/Coins'
import { focusRing } from '../../components/focusRing'
import { FormAlert } from '../../components/form/FormAlert'
import { useI18n } from '../../i18n/useI18n'
import { useWallet } from './useWallet'

/**
 * The player's balance as a card (§6.1): the lobby, the roulette page and the wallet page. A
 * placeholder while the first read is in flight (never a number), "Balance unavailable" with a retry
 * after a failed read, and the last confirmed value during a refresh. A failed refresh keeps that
 * value but says that it may be out of date. Renders nothing while the wallet is inactive.
 */
export function BalanceCard() {
  const { state, refresh } = useWallet()
  const { t, dateTime } = useI18n()
  const headingId = useId()

  if (state.status === 'inactive') return null
  const busy = state.status === 'loading' || (state.status === 'loaded' && state.refresh === 'refreshing')

  return (
    <section aria-labelledby={headingId} aria-busy={busy} className={`${card} balance-panel flex flex-col`}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id={headingId} className="text-lg font-semibold text-ink">
          {t('balance.heading')}
        </h2>
        {state.status === 'loaded' && (
          <button
            type="button"
            onClick={refresh}
            disabled={state.refresh === 'refreshing'}
            className={compactSecondaryButton}
          >
            {state.refresh === 'refreshing' ? t('common.refreshing') : t('common.refresh')}
          </button>
        )}
      </div>

      {state.status === 'loading' && (
        <div className="mt-3 space-y-2">
          <div aria-hidden="true" className="h-9 w-40 animate-pulse rounded-control bg-surface-overlay" />
          <p className="text-sm text-ink-muted">{t('balance.loading')}</p>
        </div>
      )}

      {state.status === 'failed' && (
        <div className="mt-3 space-y-3">
          <p className="text-2xl font-semibold text-ink">{t('balance.unavailable')}</p>
          <p className="text-sm text-ink-muted">{t(state.message)}</p>
          <div>
            <button type="button" onClick={refresh} className={compactSecondaryButton}>
              {t('common.tryAgain')}
            </button>
          </div>
        </div>
      )}

      {state.status === 'loaded' && (
        <div className="mt-3 space-y-2">
          <p className="flex items-center gap-3 text-3xl font-bold tracking-tight text-gold">
            <CoinIcon className="size-8" />
            <Coins amount={state.balance} />
          </p>
          <p className="text-xs text-ink-muted">
            {state.updatedAt === null ? t('balance.fromRound') : t('balance.updated', { time: dateTime(state.updatedAt) })}
          </p>
          {state.refresh === 'failed' && (
            <FormAlert tone="error">
              {t('balance.refreshFailed')}{' '}
              <button type="button" onClick={refresh} className={`rounded-sm font-semibold underline underline-offset-2 ${focusRing}`}>
                {t('common.tryAgain')}
              </button>
            </FormAlert>
          )}
        </div>
      )}

      <p className="mt-4 text-xs text-ink-muted">{t('balance.noMonetaryValue')}</p>
    </section>
  )
}
