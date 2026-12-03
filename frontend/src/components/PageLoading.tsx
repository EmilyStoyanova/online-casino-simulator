import { useI18n } from '../i18n/useI18n'

/**
 * Shown while a page's code or the session is loading (R7): the same quiet line as the session check,
 * announced politely. It takes the height of the screen, so the footer is already below the fold and
 * does not jump when the page appears (layout stability).
 */
export function PageLoading() {
  const { t } = useI18n()
  return (
    <div className="min-h-dvh">
      <p role="status" className="flex items-center gap-2 text-sm text-ink-muted">
        <span aria-hidden="true" className="size-2 animate-pulse rounded-full bg-gold/70" />
        {t('common.loading')}
      </p>
    </div>
  )
}
