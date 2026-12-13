import { LegalDocumentView } from '../features/legal/LegalDocumentView'
import { PRIVACY_POLICY } from '../features/legal/privacyPolicy'
import { useI18n } from '../i18n/useI18n'

/** `/privacy`: the Privacy Policy, public (no sign-in) and linked from every page's footer. */
export function PrivacyPage() {
  const { t, locale } = useI18n()
  return <LegalDocumentView title={t('privacy.title')} document={PRIVACY_POLICY[locale]} />
}
