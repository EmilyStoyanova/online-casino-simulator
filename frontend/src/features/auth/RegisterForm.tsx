import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { FormAlert } from '../../components/form/FormAlert'
import { statusTones } from '../../components/statusTones'
import { TextField } from '../../components/form/TextField'
import { primaryButton } from '../../components/buttonStyles'
import { useI18n } from '../../i18n/useI18n'
import { register } from '../../services/authApi'
import { useAuthForm } from './useAuthForm'
import { validateRegistrationStart } from './validation'

/**
 * Start of a registration (`POST /api/v1/auth/register`): the email address only. The server answers the
 * same for every address and emails a link; `onSuccess` gets the address as the server normalised it.
 * No account and no session exist yet.
 */
export function RegisterForm({ onSuccess }: { onSuccess: (email: string) => void }) {
  const { t, locale } = useI18n()
  const { formRef, fieldErrors, message, failureCode, submitting, locked, submit, clearFieldError } =
    useAuthForm('register')
  const [email, setEmail] = useState('')
  const fieldError = (field: string) => {
    const error = fieldErrors[field]
    return error && t(error)
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void submit(validateRegistrationStart(email), async () => {
      const accepted = await register({ email: email.trim(), language: locale })
      onSuccess(accepted.email)
    })
  }

  if (failureCode === 'REGISTRATION_DISABLED' && message) {
    return <RegistrationClosed message={t(message)} />
  }

  return (
    <form ref={formRef} onSubmit={handleSubmit} noValidate aria-busy={submitting} className="space-y-5">
      {message && <FormAlert tone="error">{t(message)}</FormAlert>}

      <TextField
        id="register-email"
        label={t('common.email')}
        type="email"
        autoComplete="email"
        inputMode="email"
        maxLength={254}
        hint={t('register.emailHint')}
        value={email}
        onChange={(event) => {
          setEmail(event.target.value)
          clearFieldError('email')
        }}
        error={fieldError('email')}
        disabled={submitting}
      />

      <button type="submit" disabled={submitting || locked} className={`${primaryButton} w-full`}>
        {submitting ? t('register.sending') : t('register.submit')}
      </button>
    </form>
  )
}

/**
 * Replaces the form after `403 REGISTRATION_DISABLED` (a server setting, e.g. on the staging deployment),
 * so nobody fills it in again. Focus moves to the heading, because the button that had it is gone.
 */
export function RegistrationClosed({ message }: { message: string }) {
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
