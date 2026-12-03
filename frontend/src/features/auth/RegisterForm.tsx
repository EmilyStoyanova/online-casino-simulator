import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { CheckboxField } from '../../components/form/CheckboxField'
import { FormAlert } from '../../components/form/FormAlert'
import { statusTones } from '../../components/statusTones'
import { PasswordField } from '../../components/form/PasswordField'
import { TextField } from '../../components/form/TextField'
import { primaryButton } from '../../components/buttonStyles'
import { useI18n } from '../../i18n/useI18n'
import { useAuth } from './useAuth'
import { useAuthForm } from './useAuthForm'
import { PASSWORD_MAX_UTF8_BYTES, PASSWORD_MIN_CHARACTERS, validateRegistration } from './validation'

/**
 * Registration form (`POST /api/v1/auth/register`). The server signs the new user in, so `onSuccess`
 * is called with a session already in place.
 */
export function RegisterForm({ onSuccess }: { onSuccess: () => void }) {
  const { register } = useAuth()
  const { t } = useI18n()
  const { formRef, fieldErrors, message, failureCode, submitting, locked, submit, clearFieldError } =
    useAuthForm('register')
  const [email, setEmail] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [adultConfirmed, setAdultConfirmed] = useState(false)
  const fieldError = (field: string) => {
    const error = fieldErrors[field]
    return error && t(error)
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const values = { email, displayName, password, adultConfirmed }
    void submit(validateRegistration(values), async () => {
      await register(values)
      onSuccess()
    })
  }

  if (failureCode === 'REGISTRATION_DISABLED' && message) {
    return <RegistrationClosed message={t(message)} />
  }

  return (
    <form ref={formRef} onSubmit={handleSubmit} noValidate aria-busy={submitting} className="space-y-5">
      {message && (
        <FormAlert tone="error">
          {t(message)}{' '}
          {failureCode === 'EMAIL_ALREADY_REGISTERED' && (
            <Link to="/login" className="font-semibold text-rose-100 underline underline-offset-2">
              {t('register.goToSignIn')}
            </Link>
          )}
        </FormAlert>
      )}

      <TextField
        id="register-email"
        label={t('common.email')}
        type="email"
        autoComplete="email"
        inputMode="email"
        maxLength={254}
        value={email}
        onChange={(event) => {
          setEmail(event.target.value)
          clearFieldError('email')
        }}
        error={fieldError('email')}
        disabled={submitting}
      />
      <TextField
        id="register-display-name"
        label={t('common.displayName')}
        autoComplete="nickname"
        maxLength={30}
        hint={t('common.displayNameHint')}
        value={displayName}
        onChange={(event) => {
          setDisplayName(event.target.value)
          clearFieldError('displayName')
        }}
        error={fieldError('displayName')}
        disabled={submitting}
      />
      <PasswordField
        id="register-password"
        label={t('common.password')}
        autoComplete="new-password"
        hint={t('register.passwordHint', { min: PASSWORD_MIN_CHARACTERS, max: PASSWORD_MAX_UTF8_BYTES })}
        value={password}
        onChange={(event) => {
          setPassword(event.target.value)
          clearFieldError('password')
        }}
        error={fieldError('password')}
        disabled={submitting}
      />
      <CheckboxField
        id="register-adult"
        label={t('register.adult')}
        checked={adultConfirmed}
        onChange={(event) => {
          setAdultConfirmed(event.target.checked)
          clearFieldError('adultConfirmed')
        }}
        error={fieldError('adultConfirmed')}
        disabled={submitting}
      />

      <button type="submit" disabled={submitting || locked} className={`${primaryButton} w-full`}>
        {submitting ? t('register.submitting') : t('common.createAccount')}
      </button>
    </form>
  )
}

/**
 * Replaces the form after `403 REGISTRATION_DISABLED` (a server setting, e.g. on the staging deployment),
 * so nobody fills it in again. Focus moves to the heading, because the button that had it is gone.
 */
function RegistrationClosed({ message }: { message: string }) {
  const headingRef = useRef<HTMLHeadingElement>(null)
  const { t } = useI18n()

  useEffect(() => {
    headingRef.current?.focus()
  }, [])

  return (
    <section
      aria-labelledby="registration-closed-heading"
      className={`space-y-4 rounded-control border px-4 py-4 text-sm leading-relaxed ${statusTones.info}`}
    >
      <h2 id="registration-closed-heading" ref={headingRef} tabIndex={-1} className="text-base font-semibold outline-none">
        {t('register.closed')}
      </h2>
      <p>{message}</p>
      <Link to="/login" className={`${primaryButton} w-full`}>
        {t('register.goToSignIn')}
      </Link>
    </section>
  )
}
