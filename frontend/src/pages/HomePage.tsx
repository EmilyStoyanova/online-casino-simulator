import type { ReactNode } from 'react'
import { GameCard } from '../components/GameCard'
import { CardsArt } from '../components/illustrations/CardsArt'
import { LearnArt } from '../components/illustrations/LearnArt'
import { RouletteArt } from '../components/illustrations/RouletteArt'
import { PageHeader } from '../components/layout/PageHeader'
import { Pill } from '../components/Pill'
import { AccountPanel } from '../features/auth/AccountPanel'
import { useAuth } from '../features/auth/useAuth'
import { houseEdgePercent } from '../features/roulette/oddsRules'
import { useRouletteAvailability } from '../features/roulette/rouletteAvailability'
import { SystemStatusCard } from '../features/system-status/SystemStatusCard'
import { BalanceCard } from '../features/wallet/BalanceCard'
import { useI18n } from '../i18n/useI18n'
import type { UserProfile } from '../types/user'

const art = 'size-28 sm:size-32'

/**
 * Account panel and platform status, shown on both versions of the home page; for a player the balance
 * card comes first (AC-W5-04.2). The `null` slot keeps the panel and the status at the same place in the
 * tree in both versions, so they are not remounted.
 */
function AccountAndStatus({ balance }: { balance: ReactNode }) {
  return (
    // grid-cols-1 = minmax(0, 1fr): a long email wraps instead of widening the page.
    <div
      className={`grid w-full grid-cols-1 items-start justify-items-center gap-6 md:grid-cols-2 ${balance ? 'lg:grid-cols-3' : ''}`}
    >
      {balance}
      <AccountPanel />
      <SystemStatusCard />
    </div>
  )
}

/** The introduction for visitors, administrators and while the session is being checked. */
function Welcome({ administrator }: { administrator: boolean }) {
  const { t } = useI18n()
  return (
    <div className="max-w-2xl space-y-4">
      <h1 className="text-4xl font-bold tracking-tight sm:text-5xl">
        {t('home.welcome.lead')} <span className="text-emerald-400">{t('home.welcome.accent')}</span>
      </h1>
      <p className="text-base text-zinc-400 sm:text-lg">{t('home.welcome.intro')}</p>
      {administrator && <p className="text-sm text-zinc-400">{t('home.welcome.admin')}</p>}
    </div>
  )
}

/**
 * The lobby of a signed-in player: the games as cards. Roulette is the one playable game; Blackjack and
 * Learn are previews with their status, without a link. The balance card follows below the games.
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
            status={<Pill>{t('home.blackjack.badge')}</Pill>}
          />
          <GameCard
            id="lobby-learn"
            theme="learn"
            title={t('home.learn.title')}
            art={<LearnArt className={art} />}
            status={<Pill>{t('home.learn.badge')}</Pill>}
          />
        </div>
      </section>
    </div>
  )
}

/**
 * `/`: the player lobby for a signed-in player, otherwise the welcome introduction. The account panel
 * and the platform status keep their place in the tree in both versions, so the switch from
 * "checking" to the lobby neither remounts them nor asks for the platform status again.
 */
export function HomePage() {
  const { state } = useAuth()
  const player = state.status === 'authenticated' && state.user.role === 'PLAYER' ? state.user : null

  return (
    <div className={player ? 'flex flex-col gap-12' : 'flex flex-col items-center gap-10 text-center'}>
      {player ? <PlayerLobby user={player} /> : <Welcome administrator={state.status === 'authenticated'} />}
      <div className={player ? 'w-full' : 'w-full max-w-4xl'}>
        <AccountAndStatus balance={player ? <BalanceCard /> : null} />
      </div>
    </div>
  )
}
