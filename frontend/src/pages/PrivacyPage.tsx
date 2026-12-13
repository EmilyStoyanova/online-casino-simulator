import { card } from '../components/cardStyles'
import { PageHeader } from '../components/layout/PageHeader'
import { textLink } from '../components/linkStyles'
import { PRIVACY_POLICY } from '../features/privacy/privacyPolicy'
import { useI18n } from '../i18n/useI18n'

/** `/privacy`: the privacy policy, public (no sign-in) and linked from every page's footer. */
export function PrivacyPage() {
  const { t, locale } = useI18n()
  const policy = PRIVACY_POLICY[locale]
  return (
    <div className="space-y-8">
      <PageHeader title={t('privacy.title')}>{policy.intro}</PageHeader>
      <p className="text-xs text-ink-muted">{policy.updated}</p>
      <div className="max-w-3xl space-y-4">
        {policy.sections.map((section) => (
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
