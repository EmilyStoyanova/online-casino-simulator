import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { FormAlert } from '../components/form/FormAlert'
import { PasswordField } from '../components/form/PasswordField'
import { TextField } from '../components/form/TextField'
import { AuthCard } from '../components/layout/AuthCard'
import { primaryButton, secondaryButton } from '../components/buttonStyles'
import { textLink as linkClasses } from '../components/linkStyles'
import { AuthOutcome, LinkChecking } from '../features/auth/AuthOutcome'
import { useLinkCheck, useLinkToken } from '../features/auth/linkToken'
import { useAuthForm } from '../features/auth/useAuthForm'
import { validateEmailField, validatePasswordPresent } from '../features/auth/validation'
import { useI18n } from '../i18n/useI18n'
import { checkEmailVerificationLink, confirmEmailVerification, resendEmailVerification } from '../services/authApi'

const checkLink = (token: string) => checkEmailVerificationLink({ token })

/**
 * Verification of an existing account's address (`/verify-email#token=…`) with its current password.
 * The token is taken from the fragment and removed from the address at once, then checked read-only, so
 * that a used, expired or unknown link is reported before the password is asked for; nothing changes until
 * the user submits. No session is created: the user signs in afterwards.
 */
export function VerifyEmailPage() {
  const token = useLinkToken()
  const { t } = useI18n()
  const { formRef, fieldErrors, message, failureCode, submitting, locked, submit, clearFieldError } =
    useAuthForm('link')
  const { linkCheck, retry } = useLinkCheck(token, checkLink)
  // A failed submission decides first; before it, the check made when the page opened.
  const linkFailure = linkCheck.status === 'failed' ? linkCheck.failure : undefined
  const code = failureCode ?? linkFailure?.code
  const reason = message ?? linkFailure?.message
  const [password, setPassword] = useState('')
  const [verified, setVerified] = useState(false)
  const fieldError = (field: string) => {
    const error = fieldErrors[field]
    return error && t(error)
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!token) return
    void submit(validatePasswordPresent(password), async () => {
      await confirmEmailVerification({ token, password })
      setVerified(true)
    })
  }

  const signIn = (
    <Link to="/login" className={`${primaryButton} w-full`}>
      {t('common.signIn')}
    </Link>
  )

  let content
  if (verified) {
    content = (
      <AuthOutcome tone="success" title={t('verify.successTitle')} action={signIn}>
        {t('verify.success')}
      </AuthOutcome>
    )
  } else if (!token) {
    content = (
      <AuthOutcome tone="info" title={t('link.invalidTitle')}>
        <p className="mb-4">{t('link.missing')}</p>
        <NewLinkForm />
      </AuthOutcome>
    )
  } else if (code === 'VERIFICATION_LINK_INVALID' && reason) {
    content = (
      <AuthOutcome tone="danger" title={t('link.invalidTitle')}>
        <p className="mb-4">{t(reason)}</p>
        <NewLinkForm />
      </AuthOutcome>
    )
  } else if (code === 'VERIFICATION_LINK_USED' && reason) {
    content = (
      <AuthOutcome tone="info" title={t('link.usedTitle')} action={signIn}>
        {t(reason)}
      </AuthOutcome>
    )
  } else if (linkFailure) {
    // The check itself failed (network, too many attempts): the link's state is unknown, so no form.
    content = (
      <AuthOutcome tone="danger" title={t('link.checkFailedTitle')} action={
        <button type="button" onClick={retry} className={`${secondaryButton} w-full`}>
          {t('common.tryAgain')}
        </button>
      }>
        {t(linkFailure.message)}
      </AuthOutcome>
    )
  } else if (linkCheck.status === 'checking') {
    content = <LinkChecking label={t('link.checking')} />
  } else {
    content = (
      <form ref={formRef} onSubmit={handleSubmit} noValidate aria-busy={submitting} className="space-y-5">
        {message && <FormAlert tone="error">{t(message)}</FormAlert>}
        <PasswordField
          id="verify-password"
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
          {submitting ? t('verify.submitting') : t('verify.submit')}
        </button>
      </form>
    )
  }

  return (
    <AuthCard
      title={t('verify.title')}
      description={t('verify.description')}
      footer={
        <Link to="/login" className={linkClasses}>
          {t('common.signIn')}
        </Link>
      }
    >
      {content}
    </AuthCard>
  )
}

/** Asks for a new verification link; the answer is the same for every address. */
function NewLinkForm() {
  const { t, locale } = useI18n()
  const navigate = useNavigate()
  const { formRef, fieldErrors, message, submitting, locked, submit, clearFieldError } = useAuthForm('link')
  const [email, setEmail] = useState('')
  const error = fieldErrors.email

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void submit(validateEmailField(email), async () => {
      await resendEmailVerification({ email: email.trim(), language: locale })
      navigate('/check-email', { state: { email: email.trim() } })
    })
  }

  return (
    <form ref={formRef} onSubmit={handleSubmit} noValidate aria-busy={submitting} className="space-y-4 text-ink">
      {message && <FormAlert tone="error">{t(message)}</FormAlert>}
      <TextField
        id="verify-resend-email"
        label={t('common.email')}
        type="email"
        autoComplete="email"
        inputMode="email"
        maxLength={254}
        hint={t('verify.resendHint')}
        value={email}
        onChange={(event) => {
          setEmail(event.target.value)
          clearFieldError('email')
        }}
        error={error && t(error)}
        disabled={submitting}
      />
      <button type="submit" disabled={submitting || locked} className={`${secondaryButton} w-full`}>
        {submitting ? t('checkEmail.resending') : t('link.newLink')}
      </button>
    </form>
  )
}
