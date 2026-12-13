import { LegalDocumentView } from '../features/legal/LegalDocumentView'
import { TERMS_OF_USE } from '../features/legal/termsOfUse'
import { useI18n } from '../i18n/useI18n'

/** `/terms`: the Terms of Use, public (no sign-in) and linked from every page's footer. */
export function TermsPage() {
  const { t, locale } = useI18n()
  return <LegalDocumentView title={t('terms.title')} document={TERMS_OF_USE[locale]} />
}
