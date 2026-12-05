import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { FormAlert } from '../components/form/FormAlert'
import { AuthCard } from '../components/layout/AuthCard'
import { secondaryButton } from '../components/buttonStyles'
import { textLink as linkClasses } from '../components/linkStyles'
import { describeAuthFailure } from '../features/auth/authErrors'
import { RESEND_COOLDOWN_SECONDS } from '../features/auth/resendCooldown'
import { useI18n } from '../i18n/useI18n'
import { msg, type Message } from '../i18n/translate'
import { resendEmailVerification } from '../services/authApi'

/**
 * "Check your email", after a registration start or a request for a new link. The address comes in
 * history state (never in the URL). The page says the same for every address: whether an email was
 * really sent is known only to the address owner.
 */
export function CheckEmailPage() {
  const { t, locale } = useI18n()
  const location = useLocation()
  const email = readEmail(location.state)
  // The next request is allowed from this moment on; the countdown is derived from the clock, so a
  // throttled or suspended tab shows the right remaining time when it wakes up.
  const [resendAt, setResendAt] = useState(() => Date.now() + RESEND_COOLDOWN_SECONDS * 1000)
  const [now, setNow] = useState(() => Date.now())
  const [sending, setSending] = useState(false)
  const [notice, setNotice] = useState<{ tone: 'success' | 'error'; message: Message } | null>(null)
  const wait = Math.max(0, Math.ceil((resendAt - now) / 1000))

  useEffect(() => {
    if (resendAt <= Date.now()) return
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [resendAt])

  /** Called from the resend handler only (never during render). */
  function setWait(seconds: number) {
    const cooldown = cooldownFromNow(seconds)
    setNow(cooldown.now)
    setResendAt(cooldown.resendAt)
  }

  async function resend() {
    if (!email) return
    setSending(true)
    setNotice(null)
    try {
      await resendEmailVerification({ email, language: locale })
      setNotice({ tone: 'success', message: msg('checkEmail.resent') })
      setWait(RESEND_COOLDOWN_SECONDS)
    } catch (error) {
      const failure = describeAuthFailure(error, 'link')
      setNotice({ tone: 'error', message: failure.message })
      setWait(Math.max(failure.retryAfterSeconds ?? 0, 0))
    } finally {
      setSending(false)
    }
  }

  return (
    <AuthCard
      title={t('checkEmail.title')}
      description={email ? t('checkEmail.sentTo', { email }) : t('checkEmail.sent')}
      footer={
        <>
          {t('register.haveAccount')}{' '}
          <Link to="/login" state={email ? { email } : undefined} className={linkClasses}>
            {t('common.signIn')}
          </Link>
        </>
      }
    >
      <div className="space-y-5">
        <p className="text-sm leading-relaxed text-ink-muted">{t('checkEmail.expiry')}</p>
        {notice && <FormAlert tone={notice.tone}>{t(notice.message)}</FormAlert>}
        {email && (
          <div className="space-y-2">
            <button
              type="button"
              onClick={() => void resend()}
              disabled={sending || wait > 0}
              aria-busy={sending}
              className={`${secondaryButton} w-full`}
            >
              {sending ? t('checkEmail.resending') : t('checkEmail.resend')}
            </button>
            {wait > 0 && !sending && (
              <p className="text-center text-xs text-ink-muted" aria-live="polite">
                {t('checkEmail.resendWait', { seconds: wait })}
              </p>
            )}
          </div>
        )}
        <p className="text-center text-sm">
          <Link to="/register" className={linkClasses}>
            {t('checkEmail.otherAddress')}
          </Link>
        </p>
      </div>
    </AuthCard>
  )
}

/** The current time and the moment from which another link may be requested. */
function cooldownFromNow(seconds: number): { now: number; resendAt: number } {
  const now = Date.now()
  return { now, resendAt: now + seconds * 1000 }
}

function readEmail(state: unknown): string | null {
  if (typeof state === 'object' && state !== null && 'email' in state) {
    const email = (state as { email: unknown }).email
    return typeof email === 'string' && email !== '' ? email : null
  }
  return null
}
