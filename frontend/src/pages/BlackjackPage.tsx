import { useEffect, useRef } from 'react'
import { primaryButton } from '../components/buttonStyles'
import { card } from '../components/cardStyles'
import { FormAlert } from '../components/form/FormAlert'
import { PageHeader } from '../components/layout/PageHeader'
import { Pill } from '../components/Pill'
import { useAuth } from '../features/auth/useAuth'
import { ActionBar } from '../features/blackjack/ActionBar'
import { BettingPanel } from '../features/blackjack/BettingPanel'
import { BlackjackHistory } from '../features/blackjack/BlackjackHistory'
import { BlackjackRules } from '../features/blackjack/BlackjackRules'
import { HandView } from '../features/blackjack/HandView'
import { RoundResult } from '../features/blackjack/RoundResult'
import { useBlackjack } from '../features/blackjack/useBlackjack'
import { useResultSound } from '../features/sound/useResultSound'
import { BalanceCard } from '../features/wallet/BalanceCard'
import { useWallet } from '../features/wallet/useWallet'
import { useI18n } from '../i18n/useI18n'

/**
 * The table of one player: the hands as the server last sent them and, below, exactly one set of controls: the
 * allowed actions of an open round, a retry after a lost answer, or the bet for the next round.
 */
function BlackjackTable() {
  const { t, coins } = useI18n()
  const { state: wallet } = useWallet()
  const { state, start, retryStart, act, reload } = useBlackjack()
  const { status, round, busy, message, pendingStart, unconfirmed } = state
  const table = useRef<HTMLHeadingElement>(null)
  const balance = wallet.status === 'loaded' ? wallet.balance : null
  const open = round?.status === 'PLAYER_TURN'
  const settledId = round?.status === 'SETTLED' ? round.roundId : null
  useResultSound(settledId)

  // "Deal" disappears when a round opens: the focus moves to the table (a result takes the focus itself).
  const openId = open ? round.roundId : null
  useEffect(() => {
    if (openId !== null) table.current?.focus()
  }, [openId])

  if (status === 'unavailable') return <FormAlert tone="info">{t('blackjack.unavailable')}</FormAlert>

  return (
    <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
      <div className="min-w-0 space-y-6">
        <div className={`${card} space-y-5 max-sm:p-4`} aria-busy={busy || status === 'loading'}>
          <h2 ref={table} tabIndex={-1} className="sr-only">
            {t('blackjack.table')}
          </h2>
          <div className="felt blackjack-felt rounded-card bg-theme-blackjack p-4 sm:p-5">
            {round === null ? (
              <p role="status" className="empty-table flex min-h-56 flex-col items-center justify-center gap-5 text-center text-ink">
                <span aria-hidden="true" className="text-3xl tracking-widest text-gold">&#9824; &#9829; &#9830; &#9827;</span>
                {t(status === 'loading' ? 'blackjack.loading' : 'blackjack.empty')}
              </p>
            ) : (
              <div key={round.roundId} className="space-y-3">
                <HandView title={t('blackjack.dealer')} hand={round.dealerHand} hidden={round.holeCardHidden} order={1} />
                <HandView title={t('blackjack.player')} hand={round.playerHand} order={0} />
                <p className="text-center text-sm font-semibold text-ink">{t('blackjack.stake', { amount: coins(round.totalStake) })}</p>
                {round.outcome === null ? (
                  <p role="status" className="text-center text-sm text-ink">
                    {t('blackjack.turn', { player: round.playerHand.total, dealer: round.dealerHand.total })}
                  </p>
                ) : (
                  <RoundResult round={round} outcome={round.outcome} />
                )}
              </div>
            )}
          </div>

          {message !== null && <FormAlert tone="info">{t(message)}</FormAlert>}

          {status === 'failed' && (
            <div className="space-y-3">
              <FormAlert tone="error">{t('blackjack.loadFailed')}</FormAlert>
              <button type="button" disabled={busy} onClick={reload} className={primaryButton}>
                {t('common.tryAgain')}
              </button>
            </div>
          )}
          {status === 'ready' && unconfirmed && (
            <button type="button" disabled={busy} onClick={reload} className={primaryButton}>
              {t('blackjack.checkRound')}
            </button>
          )}
          {status === 'ready' && pendingStart !== null && (
            <div className="space-y-3">
              <h2 className="text-lg font-semibold text-ink">{t('blackjack.pendingHeading')}</h2>
              <p className="text-sm text-ink-muted">{t('blackjack.bet', { amount: coins(pendingStart.bet) })}</p>
              <button type="button" disabled={busy} onClick={retryStart} className={primaryButton}>
                {t('blackjack.retryStart')}
              </button>
            </div>
          )}
          {status === 'ready' && !unconfirmed && open && <ActionBar round={round} balance={balance} busy={busy} onAct={act} />}
          {status === 'ready' && !unconfirmed && !open && pendingStart === null && (
            <BettingPanel key={settledId} balance={balance} busy={busy} onDeal={start} />
          )}
        </div>
        <BlackjackHistory latest={settledId} />
      </div>
      <BalanceCard />
    </div>
  )
}

/**
 * `/blackjack`, inside `RequireAuth` and `PlayerOnly`. Opening the page only reads the open round and the
 * history; a round starts only with "Deal". The table is keyed by the player, so nothing carries over to
 * another account.
 */
export function BlackjackPage() {
  const { state } = useAuth()
  const { t } = useI18n()
  const player = state.status === 'authenticated' ? state.user.id : null

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <PageHeader title={t('blackjack.title')}>{t('blackjack.intro')}</PageHeader>
        <div className="flex flex-wrap items-center gap-3">
          <Pill tone="accent">{t('blackjack.edge')}</Pill>
          <BlackjackRules />
        </div>
      </div>
      {player && <BlackjackTable key={player} />}
    </div>
  )
}
