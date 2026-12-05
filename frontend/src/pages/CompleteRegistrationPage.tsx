import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { CheckboxField } from '../components/form/CheckboxField'
import { FormAlert } from '../components/form/FormAlert'
import { PasswordField } from '../components/form/PasswordField'
import { TextField } from '../components/form/TextField'
import { AuthCard } from '../components/layout/AuthCard'
import { primaryButton, secondaryButton } from '../components/buttonStyles'
import { textLink as linkClasses } from '../components/linkStyles'
import { AuthOutcome } from '../features/auth/AuthOutcome'
import { RegistrationClosed } from '../features/auth/RegisterForm'
import { useLinkToken } from '../features/auth/linkToken'
import { useAuthForm } from '../features/auth/useAuthForm'
import { PASSWORD_MAX_UTF8_BYTES, PASSWORD_MIN_CHARACTERS, validateCompletion } from '../features/auth/validation'
import { useI18n } from '../i18n/useI18n'
import { completeRegistration } from '../services/authApi'

/**
 * Completion of a registration from its emailed link (`/complete-registration#token=…`). The token is
 * taken from the fragment and removed from the address at once. Nothing happens until the user submits
 * the form (a link scanner that opens the page changes nothing). The account is created, but no session:
 * the user signs in afterwards.
 */
export function CompleteRegistrationPage() {
  const token = useLinkToken()
  const { t } = useI18n()
  const { formRef, fieldErrors, message, failureCode, submitting, locked, submit, clearFieldError } =
    useAuthForm('link')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [adultConfirmed, setAdultConfirmed] = useState(false)
  const [completedEmail, setCompletedEmail] = useState<string | null>(null)
  const fieldError = (field: string) => {
    const error = fieldErrors[field]
    return error && t(error)
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!token) return
    const values = { displayName, password, adultConfirmed }
    void submit(validateCompletion(values), async () => {
      const completed = await completeRegistration({ token, ...values, displayName: displayName.trim() })
      setCompletedEmail(completed.email)
    })
  }

  const signIn = (email?: string) => (
    <Link to="/login" state={email ? { email } : undefined} className={`${primaryButton} w-full`}>
      {t('common.signIn')}
    </Link>
  )
  const startAgain = (
    <Link to="/register" className={`${secondaryButton} w-full`}>
      {t('link.startAgain')}
    </Link>
  )

  let content
  if (completedEmail !== null) {
    content = (
      <AuthOutcome tone="success" title={t('complete.successTitle')} action={signIn(completedEmail)}>
        {t('complete.success')}
      </AuthOutcome>
    )
  } else if (!token) {
    content = (
      <AuthOutcome tone="info" title={t('link.invalidTitle')} action={startAgain}>
        {t('link.missing')}
      </AuthOutcome>
    )
  } else if (failureCode === 'VERIFICATION_LINK_INVALID' && message) {
    content = (
      <AuthOutcome tone="danger" title={t('link.invalidTitle')} action={startAgain}>
        {t(message)}
      </AuthOutcome>
    )
  } else if (failureCode === 'VERIFICATION_LINK_USED' && message) {
    content = (
      <AuthOutcome tone="info" title={t('link.usedTitle')} action={signIn()}>
        {t(message)}
      </AuthOutcome>
    )
  } else if (failureCode === 'REGISTRATION_DISABLED' && message) {
    content = <RegistrationClosed message={t(message)} />
  } else {
    content = (
      <form ref={formRef} onSubmit={handleSubmit} noValidate aria-busy={submitting} className="space-y-5">
        {message && <FormAlert tone="error">{t(message)}</FormAlert>}
        <TextField
          id="complete-display-name"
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
          id="complete-password"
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
          id="complete-adult"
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
          {submitting ? t('complete.submitting') : t('common.createAccount')}
        </button>
      </form>
    )
  }

  return (
    <AuthCard
      title={t('complete.title')}
      description={t('complete.description')}
      footer={
        <>
          {t('register.haveAccount')}{' '}
          <Link to="/login" className={linkClasses}>
            {t('common.signIn')}
          </Link>
        </>
      }
    >
      {content}
    </AuthCard>
  )
}
