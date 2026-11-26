import { Link } from 'react-router'
import { CoinIcon } from '../../components/CoinIcon'
import { Coins } from '../../components/Coins'
import { focusRing } from '../../components/focusRing'
import { useI18n } from '../../i18n/useI18n'
import { useWallet } from './useWallet'

const pill =
  'inline-flex items-center gap-2 rounded-full border border-line-accent/60 bg-surface-raised/70 px-3 py-1.5 text-sm text-ink'
const retry =
  'rounded-full px-2.5 py-1 text-xs font-semibold text-gold ring-1 ring-line-accent/50 transition hover:bg-gold/10 ' + focusRing

/**
 * The player's balance in the header (§4.2), a link to the wallet: a coin, the amount and the word
 * "coins" in a gold-edged pill. Nothing for visitors and administrators; while the first read is in
 * flight a labelled placeholder, never a number; after a failed read "Balance unavailable" with a
 * retry. During a refresh the last confirmed value stays (no flicker); if that refresh fails, the value
 * is marked "Not up to date". "Balance" stays in the accessible name, visually hidden next to the coin.
 */
export function BalanceBadge() {
  const { state, refresh } = useWallet()
  const { t } = useI18n()

  switch (state.status) {
    case 'inactive':
      return null
    case 'loading':
      return (
        <p className={pill} aria-busy="true">
          <span className="text-ink-muted">{t('balance.label')}</span> <span className="text-ink-muted">{t('common.loading')}</span>
        </p>
      )
    case 'failed':
      return (
        <div className={pill}>
          <span>{t('balance.unavailable')}</span>
          <button type="button" onClick={refresh} className={retry} aria-label={t('balance.retryLabel')}>
            {t('common.retry')}
          </button>
        </div>
      )
    case 'loaded':
      return (
        <div className="flex flex-wrap items-center gap-2">
          <Link
            to="/wallet"
            aria-busy={state.refresh === 'refreshing'}
            className={`${pill} transition hover:border-line-accent hover:bg-surface-overlay ${focusRing}`}
          >
            <CoinIcon />
            {/* A real space: the accessible name must read "Balance 1,000 coins", not "Balance1,000 coins". */}
            <span className="sr-only">{t('balance.label')}</span> <Coins amount={state.balance} className="font-semibold text-gold" />
          </Link>
          {state.refresh === 'failed' && (
            <>
              <span className="text-xs text-amber-300">{t('balance.stale')}</span>
              <button type="button" onClick={refresh} className={retry} aria-label={t('balance.retryLabel')}>
                {t('common.retry')}
              </button>
            </>
          )}
        </div>
      )
  }
}
