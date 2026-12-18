import { useState } from 'react'
import { secondaryButton } from '../../components/buttonStyles'
import { card } from '../../components/cardStyles'
import { FormAlert } from '../../components/form/FormAlert'
import { apiErrorMessage } from '../../i18n/serverMessages'
import { msg, type Message } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { ApiError } from '../../services/apiClient'
import { restoreBalance } from '../../services/walletApi'
import { useWallet } from './useWallet'

/**
 * The free balance restore (implementation plan v1.1, S5): offered only while the server says it is available
 * (low balance, not used today). No learning or other activity is needed; neutral wording, no pressure.
 */
export function BalanceRestoreCard({ onRestored }: { onRestored?: () => void }) {
  const { t } = useI18n()
  const { state, refresh, applyConfirmedBalance } = useWallet()
  const [pending, setPending] = useState(false)
  const [status, setStatus] = useState<{ tone: 'success' | 'error'; text: Message } | null>(null)

  async function restore() {
    setPending(true)
    setStatus(null)
    try {
      const wallet = await restoreBalance()
      applyConfirmedBalance(wallet.balance)
      setStatus({ tone: 'success', text: msg('wallet.restore.done') })
      onRestored?.()
    } catch (error) {
      if (error instanceof ApiError && error.code === 'TOO_MANY_ATTEMPTS') setStatus({ tone: 'error', text: msg('wallet.restore.usedToday') })
      else if (error instanceof ApiError && error.code === 'BALANCE_RESTORE_NOT_AVAILABLE') setStatus({ tone: 'error', text: msg('wallet.restore.notLow') })
      else setStatus({ tone: 'error', text: error instanceof ApiError ? apiErrorMessage(error) : msg('api.unreachable') })
      // The server's current state decides whether the offer stays.
      refresh()
    } finally {
      setPending(false)
    }
  }

  const available = state.status === 'loaded' && state.restoreAvailable
  if (!available && status === null) return null
  return (
    <section aria-labelledby="balance-restore-heading" className={`${card} space-y-3`}>
      <h2 id="balance-restore-heading" className="text-lg font-semibold text-ink">
        {t('wallet.restore.title')}
      </h2>
      {available && <p className="text-sm text-ink-muted">{t('wallet.restore.text')}</p>}
      {available && (
        <button type="button" onClick={() => void restore()} disabled={pending} className={secondaryButton}>
          {pending ? t('wallet.restore.pending') : t('wallet.restore.action')}
        </button>
      )}
      {status && <FormAlert tone={status.tone}>{t(status.text)}</FormAlert>}
    </section>
  )
}
