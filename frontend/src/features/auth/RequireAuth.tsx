import type { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import { card } from '../../components/cardStyles'
import { useI18n } from '../../i18n/useI18n'
import { loginPath } from './returnPath'
import { CheckingSession, SessionUnavailable } from './SessionStatus'
import { useAuth } from './useAuth'

function StatusCard({ title, busy, children }: { title: string; busy?: boolean; children: ReactNode }) {
  return (
    // While checking, the card takes the height of the screen, so the footer does not jump when the page
    // appears (R7, layout stability).
    <div className={`flex flex-1 items-start justify-center sm:items-center ${busy ? 'min-h-dvh' : ''}`}>
      <section aria-labelledby="require-auth-heading" className={`${card} max-w-md sm:p-8`}>
        <h1 id="require-auth-heading" className="mb-4 text-xl font-semibold tracking-tight text-gold">
          {title}
        </h1>
        <div aria-live="polite" aria-busy={busy}>
          {children}
        </div>
      </section>
    </div>
  )
}

/**
 * Layout route for pages that need a signed-in user (AC-11.2): `<Route element={<RequireAuth />}>`.
 *
 * - `authenticated`: renders the page (`<Outlet />`).
 * - `anonymous`: replaces the location with the login page, which comes back here afterwards
 *   (`?returnTo=`, internal paths only). After `SESSION_EXPIRED` the login page explains why.
 * - `checking`: neither the page nor a redirect until the server has answered, so a reload with a
 *   valid session never passes through the login page.
 * - `unknown`: the server could not be asked; the user is not treated as signed out, and the page is
 *   not shown either.
 *
 * Only a convenience for the interface: the server checks the session on every request, so it stays
 * the security boundary.
 */
export function RequireAuth() {
  const { state } = useAuth()
  const { t } = useI18n()
  const location = useLocation()
  const here = `${location.pathname}${location.search}${location.hash}`

  switch (state.status) {
    case 'authenticated':
      return <Outlet />
    case 'anonymous':
      return <Navigate to={loginPath(here)} replace />
    case 'checking':
      return (
        <StatusCard title={t('requireAuth.checking')} busy>
          <CheckingSession />
        </StatusCard>
      )
    case 'unknown':
      return (
        <StatusCard title={t('requireAuth.unknown')}>
          <SessionUnavailable returnTo={here} />
        </StatusCard>
      )
  }
}
