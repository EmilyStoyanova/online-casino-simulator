import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { primaryButton } from '../../components/buttonStyles'
import { card } from '../../components/cardStyles'
import { CheckboxField } from '../../components/form/CheckboxField'
import { FormAlert } from '../../components/form/FormAlert'
import { PageHeader } from '../../components/layout/PageHeader'
import { textLink } from '../../components/linkStyles'
import { apiErrorMessage } from '../../i18n/serverMessages'
import { msg, type Message } from '../../i18n/translate'
import { useI18n } from '../../i18n/useI18n'
import { ApiError } from '../../services/apiClient'
import { useAuth } from '../auth/useAuth'
import { DeleteAccountSection } from '../profile/DeleteAccountSection'

/**
 * Shown instead of the requested page while a signed-in player has not accepted the current Terms of Use
 * or acknowledged the current Privacy Policy (`LegalGate`). Two separate, unchecked controls; the server
 * records the versions. Signing out (header), the documents themselves and the account deletion stay available.
 */
export function LegalAcceptancePage() {
  const { t, rich } = useI18n()
  const { acceptLegalDocuments } = useAuth()
  const [termsAccepted, setTermsAccepted] = useState(false)
  const [privacyAcknowledged, setPrivacyAcknowledged] = useState(false)
  const [errors, setErrors] = useState<{ terms?: Message; privacy?: Message }>({})
  const [failure, setFailure] = useState<Message | null>(null)
  const [pending, setPending] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const found = {
      ...(termsAccepted ? {} : { terms: msg('validation.terms') }),
      ...(privacyAcknowledged ? {} : { privacy: msg('validation.privacy') }),
    }
    setErrors(found)
    setFailure(null)
    if (Object.keys(found).length > 0) return
    setPending(true)
    try {
      // On success the profile no longer requires it and the gate shows the requested page.
      await acceptLegalDocuments()
    } catch (error) {
      setFailure(error instanceof ApiError ? apiErrorMessage(error) : msg('api.unreachable'))
      setPending(false)
    }
  }

  return (
    <div className="max-w-2xl space-y-6">
      <PageHeader title={t('legal.accept.title')}>{t('legal.accept.intro')}</PageHeader>
      <form onSubmit={handleSubmit} noValidate aria-busy={pending} className={`${card} space-y-4`}>
        {failure && <FormAlert tone="error">{t(failure)}</FormAlert>}
        <CheckboxField
          id="accept-terms"
          label={rich('legal.terms', {
            terms: (
              <Link to="/terms" className={textLink}>
                {t('legal.termsLink')}
              </Link>
            ),
          })}
          checked={termsAccepted}
          onChange={(event) => {
            setTermsAccepted(event.target.checked)
            setErrors((current) => ({ ...current, terms: undefined }))
          }}
          error={errors.terms && t(errors.terms)}
          disabled={pending}
        />
        <CheckboxField
          id="accept-privacy"
          label={rich('legal.privacy', {
            privacy: (
              <Link to="/privacy" className={textLink}>
                {t('legal.privacyLink')}
              </Link>
            ),
          })}
          checked={privacyAcknowledged}
          onChange={(event) => {
            setPrivacyAcknowledged(event.target.checked)
            setErrors((current) => ({ ...current, privacy: undefined }))
          }}
          error={errors.privacy && t(errors.privacy)}
          disabled={pending}
        />
        <button type="submit" disabled={pending} className={primaryButton}>
          {pending ? t('legal.accept.submitting') : t('legal.accept.submit')}
        </button>
      </form>
      <DeleteAccountSection />
    </div>
  )
}
