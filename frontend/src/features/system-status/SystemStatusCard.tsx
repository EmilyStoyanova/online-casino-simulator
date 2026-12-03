import { compactSecondaryButton } from '../../components/buttonStyles'
import { card, cardDivider } from '../../components/cardStyles'
import { DetailRow as Row } from '../../components/DetailRow'
import { Pill } from '../../components/Pill'
import { useI18n } from '../../i18n/useI18n'
import type { ComponentStatus } from '../../types/system'
import { useSystemStatus } from './useSystemStatus'

function StatusBadge({ status }: { status: ComponentStatus }) {
  const { t } = useI18n()
  // A status the contract does not list yet is shown as the server sent it.
  const label = status === 'UP' ? t('status.UP') : status === 'DOWN' ? t('status.DOWN') : status
  return <Pill tone={status === 'UP' ? 'success' : 'danger'}>{label}</Pill>
}

/** Shows whether the frontend can reach the backend and the backend can reach its database. */
export function SystemStatusCard() {
  const { state, refresh } = useSystemStatus()
  const { t } = useI18n()

  return (
    <section aria-labelledby="system-status-heading" className={`${card} max-w-md`}>
      <div className="mb-4 flex items-center justify-between">
        <h2 id="system-status-heading" className="text-lg font-semibold text-ink">
          {t('status.heading')}
        </h2>
        <button type="button" onClick={refresh} disabled={state.kind === 'loading'} className={compactSecondaryButton}>
          {t('common.refresh')}
        </button>
      </div>

      <div role="status" aria-live="polite">
        {state.kind === 'loading' && <p className="text-sm text-ink-muted">{t('status.checking')}</p>}

        {state.kind === 'error' && (
          <p className="text-sm text-rose-300">
            {t('status.unavailable')} <span className="text-ink-muted">{t(state.message)}</span>
          </p>
        )}

        {state.kind === 'success' && (
          <dl className={cardDivider}>
            <Row label={t('status.backend')}>
              <StatusBadge status={state.data.status} />
            </Row>
            <Row label={t('status.database')}>
              <StatusBadge status={state.data.database.status} />
            </Row>
            <Row label={t('status.schemaVersion')}>{state.data.database.schemaVersion ?? '—'}</Row>
            <Row label={t('status.apiVersion')}>{state.data.version}</Row>
          </dl>
        )}
      </div>
    </section>
  )
}
