import { NavLink, useLocation } from 'react-router'
import { useAuth } from '../../features/auth/useAuth'
import { useInitialSessionCheck } from '../../features/auth/useInitialSessionCheck'
import { useI18n } from '../../i18n/useI18n'
import { focusRing } from '../focusRing'
import { currentPageStyle } from '../selectedStyles'

const destinations = [
  { to: '/', label: 'nav.lobby', end: true },
  { to: '/roulette', label: 'nav.roulette', end: false },
  { to: '/blackjack', label: 'nav.blackjack', end: false },
  { to: '/academy', label: 'nav.academy', end: false },
  { to: '/wallet', label: 'nav.wallet', end: false },
] as const

/**
 * The pages where the navigation's row is kept while the session is checked: the lobby and the pages
 * behind the sign-in, which are mostly reloaded by signed-in players. When the check ends otherwise
 * (a visitor on `/`, an administrator), the empty row closes again.
 */
const RESERVED_PAGES = ['/', '/profile', '/roulette', '/blackjack', '/wallet', '/academy']

const link =
  'rounded-control px-1 py-3 sm:px-4 sm:py-2 text-center text-xs sm:text-sm font-semibold text-ink-muted transition hover:bg-surface-overlay/70 hover:text-ink ' +
  `${focusRing} ${currentPageStyle}`

/**
 * The main navigation of the player experience: Lobby, Roulette, Blackjack, Academy, Wallet. Rendered only for a confirmed
 * `PLAYER` session; visitors, administrators and an unconfirmed session (`checking`, `unknown`) get
 * none, so no link leads to a page they cannot use. `NavLink` marks the current destination with
 * `aria-current="page"`. Hiding links is interface only: the routes are guarded by `RequireAuth` and
 * `PlayerOnly`, and the backend checks every request.
 *
 * While the session of one of `RESERVED_PAGES` is checked on a page load (not on "Try again"), an empty
 * row of the same height keeps the navigation's place (no links, hidden from assistive technology), so a
 * player's page does not move down when the check ends (R7/R8, layout stability).
 */
export function MainNav() {
  const { state } = useAuth()
  const { t } = useI18n()
  const { pathname } = useLocation()
  const initialCheck = useInitialSessionCheck()
  if (initialCheck && RESERVED_PAGES.includes(pathname.replace(/(.)\/+$/, '$1'))) {
    return <div aria-hidden="true" className="h-23 min-[390px]:h-12 sm:h-11" />
  }
  if (state.status !== 'authenticated' || state.user.role !== 'PLAYER') return null

  return (
    <nav aria-label={t('nav.main')}>
      {/* Wrapping links on small screens (the empty row above is as high), one compact row from `sm` up; nothing is hidden behind a toggle. */}
      <ul className="flex flex-wrap justify-center gap-1 border-t border-line/70 pt-2 sm:justify-start sm:gap-2">
        {destinations.map(({ to, label, end }) => (
          <li key={to}>
            <NavLink to={to} end={end} className={`block ${link}`}>
              {t(label)}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
