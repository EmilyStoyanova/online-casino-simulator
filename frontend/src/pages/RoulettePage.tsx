import { useCallback, useEffect, useId, useMemo, useReducer, useRef, useState } from 'react'
import { Link } from 'react-router'
import { secondaryButton } from '../components/buttonStyles'
import { card } from '../components/cardStyles'
import { PageHeader } from '../components/layout/PageHeader'
import { Pill } from '../components/Pill'
import { statusTones } from '../components/statusTones'
import { useAuth } from '../features/auth/useAuth'
import { BetSlip } from '../features/roulette/BetSlip'
import { BetSummaryBar } from '../features/roulette/BetSummaryBar'
import { ChipSelector } from '../features/roulette/ChipSelector'
import { OddsInfo } from '../features/roulette/OddsInfo'
import { houseEdgePercent } from '../features/roulette/oddsRules'
import { RouletteBoard } from '../features/roulette/RouletteBoard'
import { RouletteWheel, type RouletteWheelHandle } from '../features/roulette/RouletteWheel'
import { SpinResult } from '../features/roulette/SpinResult'
import {
  betSlipReducer,
  DEFAULT_CHIP,
  EMPTY_BET_SLIP,
  knownBalance,
  reviewBlock,
  type BetSlipAction,
  type ChipValue,
  type ReviewBlock,
} from '../features/roulette/betSlipReducer'
import { useRouletteAvailability } from '../features/roulette/rouletteAvailability'
import type { BetCell } from '../features/roulette/rouletteTable'
import { sceneOf } from '../features/roulette/scene'
import { useSpin, type SpinPhase } from '../features/roulette/useSpin'
import { useResultSound } from '../features/sound/useResultSound'
import { preloadWheel } from '../features/roulette/wheelLoader'
import { BalanceCard } from '../features/wallet/BalanceCard'
import { useWallet } from '../features/wallet/useWallet'
import type { MessageKey } from '../i18n/translate'
import { useI18n } from '../i18n/useI18n'
import type { RouletteSpinResult } from '../types/roulette'

const LOCK_REASON: Partial<Record<SpinPhase['kind'], MessageKey>> = {
  confirming: 'roulette.lock.confirming',
  submitting: 'roulette.lock.submitting',
  revealing: 'roulette.lock.revealing',
  unresolved: 'roulette.lock.unresolved',
}

function Unavailable() {
  const { t, rich } = useI18n()
  return (
    <div role="status" className={`rounded-control border px-3.5 py-3 text-sm leading-relaxed ${statusTones.warning}`}>
      <p className="font-semibold">{t('roulette.unavailable')}</p>
      <p className="mt-1">
        {rich('roulette.unavailableText', {
          link: (
            <Link to="/wallet" className="font-semibold underline underline-offset-2">
              {t('roulette.walletLink')}
            </Link>
          ),
        })}
      </p>
    </div>
  )
}

/**
 * The table of one player (§9.1), as scenes (visual redesign R6b, R6e): the main stage shows the betting
 * table, the wheel or the result; the side column shows the shared balance and, except in the result
 * scene, the bet slip (the bets, the confirmation dialog, the bets in play and an unresolved spin). Chip value and bet slip are
 * local state, the spin attempt is `useSpin`, unchanged.
 *
 * A spin needs "Review bets" and then "Confirm and spin" in the dialog. Only then does the wheel appear:
 * the server draws the number, computes every payout and the balance; the page shows its result after
 * the wheel turned to the server's number. React owns all state and the request; Three.js only draws the
 * wheel and is told the server's number.
 */
function RouletteTable({ userId }: { userId: string }) {
  const [slip, dispatch] = useReducer(betSlipReducer, EMPTY_BET_SLIP)
  const [chip, setChip] = useState<ChipValue>(DEFAULT_CHIP)
  const [dismissed, setDismissed] = useState<RouletteSpinResult | null>(null)
  const { t } = useI18n()
  const { state: wallet } = useWallet()
  const availability = useRouletteAvailability()
  const wheel = useRef<RouletteWheelHandle>(null)
  const tableHeading = useRef<HTMLHeadingElement>(null)
  const spinHeading = useRef<HTMLHeadingElement>(null)
  const reasonId = useId()
  const onSettled = useCallback(() => dispatch({ type: 'reset' }), [])
  const spin = useSpin({ userId, wheel, onSettled })

  const unavailable = availability.status === 'unavailable'
  const phase = spin.state.phase
  const result = spin.state.result
  // W6-5: one short sound when a result is shown, the same for wins and losses; only if switched on.
  useResultSound(result)
  const scene = sceneOf(phase, result, dismissed)
  const block: ReviewBlock = unavailable ? 'unavailable' : reviewBlock(slip.bets, knownBalance(wallet))
  const lockKey = unavailable ? 'roulette.lock.unavailable' : LOCK_REASON[phase.kind]
  const lockedReason = lockKey ? t(lockKey) : null
  const amounts = useMemo(() => new Map(slip.bets.map((bet) => [bet.key, bet.amount])), [slip.bets])

  // The wheel's chunk starts loading while the player reviews the bets, so the spin scene opens ready.
  useEffect(() => {
    if (phase.kind === 'confirming') preloadWheel()
  }, [phase.kind])

  // Focus follows the scene: the wheel when a confirmed spin starts, the table after "Back to the table".
  // The result moves the focus to its own heading (SpinResult).
  const previousScene = useRef(scene)
  useEffect(() => {
    const previous = previousScene.current
    previousScene.current = scene
    if (scene === previous) return
    if (scene === 'spin') spinHeading.current?.focus()
    else if (scene === 'betting' && previous === 'result') tableHeading.current?.focus()
  }, [scene])

  const change = (action: BetSlipAction) => {
    dispatch(action)
    spin.dismissError()
  }
  const review = () => {
    if (block === null && phase.kind === 'editing') spin.review()
  }

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="min-w-0">
          {scene === 'betting' && (
            <section aria-labelledby="roulette-table-heading" className={`${card} min-w-0 animate-fade-in space-y-5 max-sm:p-4`}>
              <h2 id="roulette-table-heading" ref={tableHeading} tabIndex={-1} className="sr-only">
                {t('roulette.placeBets')}
              </h2>
              {unavailable && <Unavailable />}
              <ChipSelector value={chip} onChange={setChip} />
              <RouletteBoard
                amounts={amounts}
                onPlace={(cell: BetCell) => change({ type: 'add', selection: cell.selection, amount: chip })}
                lockedReason={lockedReason}
              />
            </section>
          )}

          {scene === 'spin' && (
            <section aria-labelledby="roulette-wheel-heading" className={`${card} animate-fade-in space-y-4 max-sm:p-4`}>
              <h2 id="roulette-wheel-heading" ref={spinHeading} tabIndex={-1} className="sr-only">
                {t('wheel.heading')}
              </h2>
              <RouletteWheel ref={wheel} />
              {/* Visible to everyone: the request is pending, or the wheel shows the server's number. */}
              <p role="status" className="text-center text-sm font-semibold text-gold">
                {phase.kind === 'revealing' ? t('result.revealing') : t('common.waitingForServer')}
              </p>
            </section>
          )}

          {scene === 'result' && result !== null && (
            <div className="space-y-4">
              <SpinResult result={result} />
              <button type="button" onClick={() => setDismissed(result)} className={`${secondaryButton} w-full sm:w-auto`}>
                {t('result.back')}
              </button>
            </div>
          )}
        </div>

        <div className="space-y-6">
          <BalanceCard />
          {/* The result scene needs no slip: it is empty after a settled round and its actions do nothing there. */}
          {scene !== 'result' && (
            <BetSlip
              bets={slip.bets}
              feedback={slip.feedback}
              wallet={wallet}
              block={block}
              reasonId={reasonId}
              spin={spin.state}
              onRemove={(key) => change({ type: 'remove', key })}
              onClear={() => change({ type: 'clear' })}
              onReview={review}
              onBack={spin.back}
              onConfirm={() => spin.confirm(slip.bets)}
              onRetry={spin.retry}
              onCheckBalance={spin.checkBalance}
            />
          )}
        </div>
      </div>
      {/* Only with the table: in the spin scene it would cover the wheel, whose status is shown under it. */}
      {scene === 'betting' && (
        <BetSummaryBar
          bets={slip.bets}
          feedback={slip.feedback}
          block={block}
          reasonId={reasonId}
          phase={phase.kind}
          onReview={review}
        />
      )}
    </div>
  )
}

/**
 * `/roulette`, inside `RequireAuth` and `PlayerOnly`: the title with the required disclosure, the house
 * edge and "Odds and rules" (everything else is in that dialog), then the scenes of the table. Opening
 * the page sends no game request; a spin is sent only after "Review bets" and "Confirm and spin", and an
 * unresolved one only after "Retry spin".
 *
 * The table is keyed by the player, so local bets and the spin state never carry over to another
 * account (the page also unmounts on sign-out and on an expired session).
 */
export function RoulettePage() {
  const { state } = useAuth()
  const { t, locale } = useI18n()
  const player = state.status === 'authenticated' ? state.user.id : null

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <PageHeader title={t('roulette.title')}>{t('roulette.intro')}</PageHeader>
        <div className="flex flex-wrap items-center gap-3">
          <Pill tone="accent">{t('home.roulette.edge', { percent: houseEdgePercent(locale) })}</Pill>
          <OddsInfo />
        </div>
      </div>
      {player && <RouletteTable key={player} userId={player} />}
    </div>
  )
}
