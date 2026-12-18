import { useContext, useState } from 'react'
import { card } from '../../components/cardStyles'
import { CheckboxField } from '../../components/form/CheckboxField'
import { FormAlert } from '../../components/form/FormAlert'
import { focusRing } from '../../components/focusRing'
import { apiErrorMessage } from '../../i18n/serverMessages'
import { msg, type Message } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { ApiError } from '../../services/apiClient'
import { REDUCED_MOTION_VALUES, type UserPreferences } from '../../types/preferences'
import { PreferencesContext } from './preferencesContext'

const LABELS = { SYSTEM: 'preferences.motion.system', ON: 'preferences.motion.on', OFF: 'preferences.motion.off' } as const

/**
 * The display settings on the profile page: reduced motion (W6-4) and sound effects (W6-5), each saved as soon
 * as it is changed.
 */
export function DisplaySettings() {
  const { t } = useI18n()
  const { reducedMotion, soundEnabled, save } = useContext(PreferencesContext)
  const [pending, setPending] = useState(false)
  const [status, setStatus] = useState<{ tone: 'success' | 'error'; text: Message } | null>(null)

  async function change(changes: Partial<UserPreferences>) {
    setPending(true)
    setStatus(null)
    try {
      await save(changes)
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
              onChange={() => void change({ reducedMotion: value })}
              className={`size-4 accent-gold ${focusRing}`}
            />
            {t(LABELS[value])}
          </label>
        ))}
      </fieldset>
      <div className="space-y-1">
        <CheckboxField
          id="preferences-sound"
          label={t('preferences.sound.label')}
          checked={soundEnabled}
          onChange={(event) => void change({ soundEnabled: event.target.checked })}
          disabled={pending}
        />
        <p className="pl-7 text-xs text-ink-muted">{t('preferences.sound.hint')}</p>
      </div>
      {status && <FormAlert tone={status.tone}>{t(status.text)}</FormAlert>}
    </section>
  )
}
