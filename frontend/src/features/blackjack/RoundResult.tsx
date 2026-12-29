import { useEffect, useRef } from 'react'
import { useI18n } from '../../i18n/useI18n'
import type { BlackjackOutcome, BlackjackRound } from '../../types/blackjack'

/**
 * The server's result of a settled round. Wins and losses have the same layout, colour and weight; there is
 * no celebration and no "play again". The focus moves here when a round ends.
 */
export function RoundResult({ round, outcome }: { round: BlackjackRound; outcome: BlackjackOutcome }) {
  const { t, coins, signedCoins } = useI18n()
  const heading = useRef<HTMLHeadingElement>(null)
  const payout = round.totalPayout ?? 0

  useEffect(() => {
    heading.current?.focus()
  }, [round.roundId])

  return (
    <div className="space-y-1 rounded-control border border-line-accent/40 bg-navy-950/60 px-4 py-3">
      <h2 ref={heading} tabIndex={-1} className="text-xl font-bold text-gold focus:outline-none">
        {t(`blackjack.outcome.${outcome}`)}
      </h2>
      <p role="status" className="text-sm leading-relaxed text-ink">
        {t('blackjack.resultTotals', { player: round.playerHand.total, dealer: round.dealerHand.total })}{' '}
        {t('result.summary', {
          stake: coins(round.totalStake),
          payout: coins(payout),
          net: signedCoins(payout - round.totalStake),
        })}
      </p>
    </div>
  )
}
