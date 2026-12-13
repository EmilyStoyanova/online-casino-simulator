import { useContext, useState } from 'react'
import { card } from '../../components/cardStyles'
import { FormAlert } from '../../components/form/FormAlert'
import { focusRing } from '../../components/focusRing'
import { apiErrorMessage } from '../../i18n/serverMessages'
import { msg, type Message } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { ApiError } from '../../services/apiClient'
import { REDUCED_MOTION_VALUES, type ReducedMotion } from '../../types/preferences'
import { PreferencesContext } from './preferencesContext'

const LABELS = { SYSTEM: 'preferences.motion.system', ON: 'preferences.motion.on', OFF: 'preferences.motion.off' } as const

/** The in-app reduced-motion setting on the profile page (W6-4): saved as soon as an option is chosen. */
export function MotionSetting() {
  const { t } = useI18n()
  const { reducedMotion, setReducedMotion } = useContext(PreferencesContext)
  const [pending, setPending] = useState(false)
  const [status, setStatus] = useState<{ tone: 'success' | 'error'; text: Message } | null>(null)

  async function choose(value: ReducedMotion) {
    setPending(true)
    setStatus(null)
    try {
      await setReducedMotion(value)
      setStatus({ tone: 'success', text: msg('preferences.saved') })
    } catch (error) {
      setStatus({ tone: 'error', text: error instanceof ApiError ? apiErrorMessage(error) : msg('api.unreachable') })
    } finally {
      setPending(false)
    }
  }

  return (
    <section aria-labelledby="preferences-heading" className={`${card} space-y-4`}>
      <h2 id="preferences-heading" className="text-lg font-semibold text-ink">
        {t('preferences.title')}
      </h2>
      <fieldset className="space-y-2" disabled={pending}>
        <legend className="text-sm font-medium text-ink">{t('preferences.motion.legend')}</legend>
        <p className="text-xs text-ink-muted">{t('preferences.motion.hint')}</p>
        {REDUCED_MOTION_VALUES.map((value) => (
          <label key={value} className="flex min-h-11 cursor-pointer items-center gap-3 text-sm text-ink">
            <input
              type="radio"
              name="reduced-motion"
              value={value}
              checked={reducedMotion === value}
              onChange={() => void choose(value)}
              className={`size-4 accent-gold ${focusRing}`}
            />
            {t(LABELS[value])}
          </label>
        ))}
      </fieldset>
      {status && <FormAlert tone={status.tone}>{t(status.text)}</FormAlert>}
    </section>
  )
}
