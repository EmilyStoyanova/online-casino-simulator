import { useState, type FormEvent } from 'react'
import { secondaryButton } from '../../components/buttonStyles'
import { card } from '../../components/cardStyles'
import { CheckboxField } from '../../components/form/CheckboxField'
import { FormAlert } from '../../components/form/FormAlert'
import { PasswordField } from '../../components/form/PasswordField'
import { apiErrorMessage } from '../../i18n/serverMessages'
import { msg, type Message } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { ApiError } from '../../services/apiClient'
import { useAuth } from '../auth/useAuth'

/**
 * Self-service account deletion: an explicit confirmation and the current password, sent with the CSRF
 * token. On success every session ends and the home page confirms it (`AuthProvider.deleteAccount`).
 * Shown on the profile page and on the legal acceptance page (a privacy right stays available).
 */
export function DeleteAccountSection() {
  const { t } = useI18n()
  const { deleteAccount } = useAuth()
  const [password, setPassword] = useState('')
  const [confirmed, setConfirmed] = useState(false)
  const [errors, setErrors] = useState<{ password?: Message; confirmed?: Message }>({})
  const [failure, setFailure] = useState<Message | null>(null)
  const [pending, setPending] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const found = {
      ...(password === '' ? { password: msg('validation.loginPasswordRequired') } : {}),
      ...(confirmed ? {} : { confirmed: msg('validation.deleteConfirm') }),
    }
    setErrors(found)
    setFailure(null)
    if (Object.keys(found).length > 0) return
    setPending(true)
    try {
      await deleteAccount(password)
    } catch (error) {
      if (error instanceof ApiError && error.code === 'INVALID_CREDENTIALS') setErrors({ password: msg('account.delete.wrongPassword') })
      else setFailure(error instanceof ApiError ? apiErrorMessage(error) : msg('api.unreachable'))
      setPending(false)
    }
  }

  return (
    <section aria-labelledby="delete-account-heading" className={`${card} space-y-4`}>
      <h2 id="delete-account-heading" className="text-lg font-semibold text-ink">
        {t('account.delete.title')}
      </h2>
      <p className="text-sm leading-relaxed text-ink-muted">{t('account.delete.intro')}</p>
      <form onSubmit={handleSubmit} noValidate aria-busy={pending} className="space-y-4">
        {failure && <FormAlert tone="error">{t(failure)}</FormAlert>}
        <PasswordField
          id="delete-password"
          label={t('account.delete.password')}
          autoComplete="current-password"
          value={password}
          onChange={(event) => {
            setPassword(event.target.value)
            setErrors((current) => ({ ...current, password: undefined }))
          }}
          error={errors.password && t(errors.password)}
          disabled={pending}
        />
        <CheckboxField
          id="delete-confirm"
          label={t('account.delete.confirm')}
          checked={confirmed}
          onChange={(event) => {
            setConfirmed(event.target.checked)
            setErrors((current) => ({ ...current, confirmed: undefined }))
          }}
          error={errors.confirmed && t(errors.confirmed)}
          disabled={pending}
        />
        <button type="submit" disabled={pending} className={`${secondaryButton} border-rose-500/60 text-rose-200`}>
          {pending ? t('account.delete.submitting') : t('account.delete.submit')}
        </button>
      </form>
    </section>
  )
}
