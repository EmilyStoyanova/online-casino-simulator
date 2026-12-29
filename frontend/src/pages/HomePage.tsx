import { useId, useState } from 'react'
import { useLocation } from 'react-router'
import { compactGhostButton } from '../components/buttonStyles'
import { FormAlert } from '../components/form/FormAlert'
import { GameCard } from '../components/GameCard'
import { CardsArt } from '../components/illustrations/CardsArt'
import { LearnArt } from '../components/illustrations/LearnArt'
import { RouletteArt } from '../components/illustrations/RouletteArt'
import { PageHeader } from '../components/layout/PageHeader'
import { PageLoading } from '../components/PageLoading'
import { Pill } from '../components/Pill'
import { AccountPanel } from '../features/auth/AccountPanel'
import { useAuth } from '../features/auth/useAuth'
import { useInitialSessionCheck } from '../features/auth/useInitialSessionCheck'
import { houseEdgePercent } from '../features/roulette/oddsRules'
import { useRouletteAvailability } from '../features/roulette/rouletteAvailability'
import { SystemStatusCard } from '../features/system-status/SystemStatusCard'
import { useI18n } from '../i18n/useI18n'
import type { UserProfile } from '../types/user'

const art = 'size-28 sm:size-32'

/**
 * The platform status. Visitors see it as before; in a player's lobby it is a collapsed "Diagnostics"
 * section, still on `/` (AC-W5-03.4) and still mounted, so the status is loaded once and the roulette
 * availability check keeps working. The wrapper and the card keep their place in the tree in both
 * versions (the button slot is `null` for visitors), so nothing is remounted or requested twice.
 */
function Diagnostics({ collapsible }: { collapsible: boolean }) {
  const { t } = useI18n()
  const [open, setOpen] = useState(false)
  const panelId = useId()
  return (
    <div className={collapsible ? 'flex w-full flex-col items-center gap-4 md:col-span-full' : 'contents'}>
      {collapsible ? (
        <button type="button" aria-expanded={open} aria-controls={panelId} onClick={() => setOpen((value) => !value)} className={compactGhostButton}>
          {t('home.diagnostics')}
          <span aria-hidden="true" className={`text-xs transition ${open ? 'rotate-180' : ''}`}>
            ▾
          </span>
        </button>
      ) : null}
      <div id={panelId} hidden={collapsible && !open} className="w-full max-w-md">
        <SystemStatusCard />
      </div>
    </div>
  )
}

/**
 * Below the introduction (visitors, administrators): the account panel and the platform status. In a
 * player's lobby only the collapsed "Diagnostics" remain: the balance is in the header and the balance
 * card on the wallet and roulette pages (AC-W5-04.2 as amended 2026-11-26); account details are on the
 * profile page (W2-16 as amended). The status keeps its place in the tree in both versions, so it is
 * neither remounted nor requested twice.
 */
function AccountAndStatus({ player }: { player: boolean }) {
  return (
    // grid-cols-1 = minmax(0, 1fr): a long email wraps instead of widening the page.
    <div className="grid w-full grid-cols-1 items-start justify-items-center gap-6 md:grid-cols-2">
      {player ? null : <AccountPanel />}
      <Diagnostics collapsible={player} />
    </div>
  )
}

/** The introduction for visitors and administrators, and when the session could not be checked. */
function Welcome({ administrator }: { administrator: boolean }) {
  const { t } = useI18n()
  return (
    <div className="max-w-2xl space-y-6">
      <div className="flex items-end justify-center gap-3 sm:gap-5" aria-hidden="true">
        <CardsArt className="size-16 -rotate-6 sm:size-20" />
        <RouletteArt className="size-24 sm:size-28" />
        <LearnArt className="size-16 rotate-6 sm:size-20" />
      </div>
      <h1 className="text-4xl font-bold tracking-tight text-ink sm:text-5xl">
        {t('home.welcome.lead')} <span className="text-gold">{t('home.welcome.accent')}</span>
      </h1>
      <p className="text-base text-ink-muted sm:text-lg">{t('home.welcome.intro')}</p>
      {administrator && <p className="text-sm text-ink-muted">{t('home.welcome.admin')}</p>}
    </div>
  )
}

/**
 * The lobby of a signed-in player: the games as cards. each links to its page.
 */
function PlayerLobby({ user }: { user: UserProfile }) {
  const { t, locale } = useI18n()
  // No availability claim before the backend has shown it; a known absence is said plainly (§7.7).
  const roulette = useRouletteAvailability()
  const unavailable = roulette.status === 'unavailable'
  return (
    <div className="w-full space-y-10">
      <PageHeader title={t('home.lobby.title', { name: user.displayName })} centered>
        {t('home.lobby.intro')}
      </PageHeader>
      <section aria-label={t('home.games')}>
        <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3">
          <GameCard
            id="lobby-roulette"
            theme="roulette"
            title={t('home.roulette.title')}
            art={<RouletteArt className={art} />}
            to="/roulette"
            status={
              <Pill tone={unavailable ? 'warning' : 'accent'}>
                {unavailable ? t('home.roulette.badgeUnavailable') : t('home.roulette.badge')}
              </Pill>
            }
          >
            <p className="text-sm text-ink-muted">{t('home.roulette.edge', { percent: houseEdgePercent(locale) })}</p>
          </GameCard>
          <GameCard
            id="lobby-blackjack"
            theme="blackjack"
            title={t('home.blackjack.title')}
            art={<CardsArt className={art} />}
            to="/blackjack"
            status={<Pill tone="accent">{t('home.blackjack.badge')}</Pill>}
          >
            <p className="text-sm text-ink-muted">{t('blackjack.edge')}</p>
          </GameCard>
          <GameCard
            id="lobby-learn"
            theme="learn"
            title={t('home.learn.title')}
            art={<LearnArt className={art} />}
            to="/academy"
            status={<Pill tone="accent">{t('home.learn.badge')}</Pill>}
          >
            <p className="text-sm text-ink-muted">{t('home.learn.summary')}</p>
          </GameCard>
        </div>
      </section>
    </div>
  )
}

/**
 * `/`: the player lobby for a signed-in player, otherwise the welcome introduction. While the session
 * is checked on a page load it is neither: the neutral `PageLoading` line stands in, so a returning
 * player never sees the welcome page first and the page does not jump when the lobby replaces it
 * (R7/R8, layout stability). The welcome page follows a confirmed visitor, an administrator, or a check
 * that failed (`unknown`, with its message in the account panel). "Try again" after a failed check keeps
 * the page; the account panel says that the status is being checked. The account panel
 * and the platform status are mounted once the session is known, so the platform status is requested
 * once.
 *
 * The welcome version is at least screen-high, like the loading line: when the navigation row kept for
 * a player closes for a visitor, the footer stays below the fold instead of moving into view together
 * with the page.
 */
export function HomePage() {
  const { state } = useAuth()
  const { t } = useI18n()
  const location = useLocation()
  const initialCheck = useInitialSessionCheck()
  if (initialCheck) return <PageLoading />
  const player = state.status === 'authenticated' && state.user.role === 'PLAYER' ? state.user : null
  // Set by `AuthProvider.deleteAccount` when it ends on this page.
  const accountDeleted = state.status === 'anonymous' && (location.state as { accountDeleted?: boolean } | null)?.accountDeleted === true

  return (
    <div className={player ? 'flex flex-col gap-12' : 'flex min-h-dvh flex-col items-center gap-10 text-center'}>
      {accountDeleted && <FormAlert tone="success">{t('account.delete.done')}</FormAlert>}
      {player ? <PlayerLobby user={player} /> : <Welcome administrator={state.status === 'authenticated'} />}
      <div className={player ? 'mx-auto w-full max-w-4xl' : 'w-full max-w-4xl'}>
        <AccountAndStatus player={player !== null} />
      </div>
    </div>
  )
}
