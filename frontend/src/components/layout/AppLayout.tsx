import type { MouseEvent, ReactNode } from 'react'
import { Link } from 'react-router'
import { UserMenu } from '../../features/auth/UserMenu'
import { BalanceBadge } from '../../features/wallet/BalanceBadge'
import { useI18n } from '../../i18n/useI18n'
import { focusRing } from '../focusRing'
import { textLink } from '../linkStyles'
import { Pill } from '../Pill'
import { LanguageSwitcher } from './LanguageSwitcher'
import { MainNav } from './MainNav'

const MAIN_ID = 'main-content'

/** Moves the focus to the page content without changing the URL (the router owns the location). */
function skipToMain(event: MouseEvent<HTMLAnchorElement>) {
  event.preventDefault()
  document.getElementById(MAIN_ID)?.focus()
}

export function AppLayout({ children }: { children: ReactNode }) {
  const { t } = useI18n()

  return (
    // No background of its own: the page background and glow come from `index.css` (design tokens).
    <div className="flex min-h-dvh flex-col text-ink">
      <a
        href={`#${MAIN_ID}`}
        onClick={skipToMain}
        className="sr-only rounded-control bg-action px-4 py-2 text-sm font-semibold text-action-ink focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50"
      >
        {t('layout.skipToMain')}
      </a>
      <header className="border-b border-line/70 bg-surface/40">
        <div className="mx-auto max-w-6xl space-y-3 px-4 py-4">
          <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
              <Link
                to="/"
                className={`rounded-md text-lg font-bold tracking-tight text-ink transition hover:text-gold ${focusRing}`}
              >
                <span className="text-gold" aria-hidden="true">
                  ◆
                </span>{' '}
                {t('app.name')}
              </Link>
              <Pill tone="warning">{t('layout.virtualOnly')}</Pill>
            </div>
            {/* The language (for everyone), the player's server-confirmed balance (nothing for visitors and administrators), then the account menu.
                Below `sm` it is a full-width row, so its right edge is the page's in every session state (R8). */}
            <div className="flex flex-wrap items-center justify-end gap-3 max-sm:basis-full">
              <LanguageSwitcher />
              <BalanceBadge />
              {/* Below `sm` the account menu has its own row of a fixed minimum height in every state (checking,
                  visitor, player), so the header keeps its height when the session check ends (R7). */}
              <nav aria-label={t('layout.accountNav')} className="max-sm:flex max-sm:min-h-11 max-sm:basis-full max-sm:items-center max-sm:justify-end">
                <UserMenu />
              </nav>
            </div>
          </div>
          <MainNav />
        </div>
      </header>

      {/* tabIndex -1: the skip link can focus it; it is not a tab stop itself. */}
      <main
        id={MAIN_ID}
        tabIndex={-1}
        className="mx-auto flex w-full max-w-6xl flex-1 flex-col px-4 py-10 focus:outline-none"
      >
        {children}
      </main>

      <footer className="border-t border-line/70 bg-surface/40">
        <div className="mx-auto max-w-6xl space-y-2 px-4 py-5 text-xs leading-relaxed text-ink-muted">
          <p>{t('layout.footer')}</p>
          <p className="flex flex-wrap gap-x-4 gap-y-1">
            <Link to="/terms" className={textLink}>
              {t('layout.terms')}
            </Link>
            <Link to="/privacy" className={textLink}>
              {t('layout.privacy')}
            </Link>
          </p>
        </div>
      </footer>
    </div>
  )
}
