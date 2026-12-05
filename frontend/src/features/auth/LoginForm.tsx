import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { FormAlert } from '../../components/form/FormAlert'
import { PasswordField } from '../../components/form/PasswordField'
import { TextField } from '../../components/form/TextField'
import { primaryButton, secondaryButton } from '../../components/buttonStyles'
import { useI18n } from '../../i18n/useI18n'
import { resendEmailVerification } from '../../services/authApi'
import { useAuth } from './useAuth'
import { useAuthForm } from './useAuthForm'
import { validateLogin } from './validation'

/**
 * Sign-in form (`POST /api/v1/auth/login`). Calls `onSuccess` once the user is signed in. A player whose
 * address is not verified (`403 EMAIL_NOT_VERIFIED`, only after the right password) is offered a new
 * confirmation link for the entered address.
 */
export function LoginForm({ onSuccess, initialEmail = '' }: { onSuccess: () => void; initialEmail?: string }) {
  const { login } = useAuth()
  const { t, locale } = useI18n()
  const navigate = useNavigate()
  const { formRef, fieldErrors, message, failureCode, submitting, locked, submit, clearFieldError } = useAuthForm('login')
  const [email, setEmail] = useState(initialEmail)
  const [sendingLink, setSendingLink] = useState(false)
  const [password, setPassword] = useState('')
  const fieldError = (field: string) => {
    const error = fieldErrors[field]
    return error && t(error)
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void submit(validateLogin({ email, password }), async () => {
      await login({ email, password })
      onSuccess()
    })
  }

  async function sendLink() {
    setSendingLink(true)
    try {
      await resendEmailVerification({ email: email.trim(), language: locale })
    } catch {
      // The next page offers another attempt; the answer never says more than "a link may be on its way".
    }
    navigate('/check-email', { state: { email: email.trim() } })
  }

  return (
    <form ref={formRef} onSubmit={handleSubmit} noValidate aria-busy={submitting} className="space-y-5">
      {message && failureCode === 'EMAIL_NOT_VERIFIED' ? (
        <FormAlert tone="info">
          <span className="block">{t(message)}</span>
          <button
            type="button"
            onClick={() => void sendLink()}
            disabled={sendingLink}
            aria-busy={sendingLink}
            className={`${secondaryButton} mt-3 w-full`}
          >
            {sendingLink ? t('login.sendingLink') : t('login.sendLink')}
          </button>
        </FormAlert>
      ) : (
        message && <FormAlert tone="error">{t(message)}</FormAlert>
      )}

      <TextField
        id="login-email"
        label={t('common.email')}
        type="email"
        autoComplete="email"
        inputMode="email"
        value={email}
        onChange={(event) => {
          setEmail(event.target.value)
          clearFieldError('email')
        }}
        error={fieldError('email')}
        disabled={submitting}
      />
      <PasswordField
        id="login-password"
        label={t('common.password')}
        autoComplete="current-password"
        value={password}
        onChange={(event) => {
          setPassword(event.target.value)
          clearFieldError('password')
        }}
        error={fieldError('password')}
        disabled={submitting}
      />

      <button type="submit" disabled={submitting || locked} className={`${primaryButton} w-full`}>
        {submitting ? t('login.submitting') : t('common.signIn')}
      </button>
    </form>
  )
}
