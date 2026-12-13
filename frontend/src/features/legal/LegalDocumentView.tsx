import { card } from '../../components/cardStyles'
import { PageHeader } from '../../components/layout/PageHeader'
import { textLink } from '../../components/linkStyles'
import { statusTones } from '../../components/statusTones'
import { useI18n } from '../../i18n/useI18n'
import type { LegalDocument } from './legalDocument'

/**
 * A public legal document (`/terms`, `/privacy`). While the operator's review is pending, a notice at the
 * top says that the page is a draft and lists what is still missing.
 */
export function LegalDocumentView({ title, document }: { title: string; document: LegalDocument }) {
  const { t } = useI18n()
  return (
    <div className="space-y-8">
      <PageHeader title={title}>{document.intro}</PageHeader>
      <p className="text-xs text-ink-muted">{document.updated}</p>
      {document.pending.length > 0 && (
        <section aria-labelledby="legal-draft" className={`max-w-3xl rounded-control border p-4 ${statusTones.warning}`}>
          <h2 id="legal-draft" className="text-sm font-semibold">
            {t('legal.draftTitle')}
          </h2>
          <p className="mt-1 text-sm">{t('legal.draftText')}</p>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm">
            {document.pending.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </section>
      )}
      <div className="max-w-3xl space-y-4">
        {document.sections.map((section) => (
          <section key={section.heading} className={`${card} space-y-3`}>
            <h2 className="text-lg font-semibold text-ink">{section.heading}</h2>
            {section.items && (
              <ul className="list-disc space-y-2 pl-5 text-sm leading-relaxed text-ink">
                {section.items.map((item) => (
                  <li key={item}>{item}</li>
                ))}
              </ul>
            )}
            {section.paragraphs?.map((paragraph) => (
              <p key={paragraph} className="text-sm leading-relaxed text-ink">
                {paragraph}
              </p>
            ))}
            {section.links && (
              <ul className="space-y-1 text-sm">
                {section.links.map((link) => (
                  <li key={link.href}>
                    <a className={textLink} href={link.href} target="_blank" rel="noopener noreferrer">
                      {link.label}
                    </a>
                  </li>
                ))}
              </ul>
            )}
          </section>
        ))}
      </div>
    </div>
  )
}
