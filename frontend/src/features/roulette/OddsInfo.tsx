import { useId, useState } from 'react'
import { compactSecondaryButton, secondaryButton } from '../../components/buttonStyles'
import { ModalDialog } from '../../components/ModalDialog'
import { useI18n } from '../../i18n/useI18n'
import { ROULETTE_LIMITS } from '../../types/roulette'
import { CATEGORY_RULES, chanceText, houseEdgePercent, POCKETS, returnToPlayerPercent } from './oddsRules'
import { PocketList } from './PocketList'

const sectionHeading = 'font-semibold text-ink'

/**
 * "Odds and rules" (§5.8, Q8, AC-W5-08.5), as progressive disclosure: a button on the table opens a
 * modal dialog with everything the table itself no longer spells out.
 * - how a round is played;
 * - the five categories: what each covers, the chance of a win, the odds and what a win returns;
 * - the role of zero, the house edge of 1/37 and the independence of spins;
 * - the betting limits;
 * - that the server decides every result;
 * - the pocket order.
 * Static text from the contract; it explains the rules and computes nothing for the player's bets.
 */
export function OddsInfo() {
  const { t, locale, coins } = useI18n()
  const [open, setOpen] = useState(false)
  const headingId = useId()

  return (
    <>
      <button type="button" aria-haspopup="dialog" onClick={() => setOpen(true)} className={compactSecondaryButton}>
        {t('odds.summary')}
      </button>
      {open && (
        <ModalDialog labelledBy={headingId} onClose={() => setOpen(false)}>
          <div className="space-y-5 text-sm leading-relaxed text-ink-muted">
            <h2 id={headingId} tabIndex={-1} className="text-xl font-bold tracking-tight text-gold focus:outline-none">
              {t('odds.summary')}
            </h2>
            <p className="text-ink">{t('roulette.howTo')}</p>
            <p>{t('odds.intro', { pockets: POCKETS })}</p>
            <ul aria-label={t('odds.betTypes')} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {CATEGORY_RULES.map((rule) => (
                <li key={rule.category} className="rounded-control border border-line px-3 py-2">
                  <h3 className={sectionHeading}>{t(rule.nameKey)}</h3>
                  <dl className="mt-1 grid grid-cols-[auto_minmax(0,1fr)] gap-x-3 gap-y-0.5 text-xs">
                    <dt>{t('odds.covers')}</dt>
                    <dd className="text-ink">{t(rule.coversKey)}</dd>
                    <dt>{t('odds.chance')}</dt>
                    <dd className="text-ink">{chanceText(rule.winningNumbers, locale)}</dd>
                    <dt>{t('odds.odds')}</dt>
                    <dd className="text-ink">{t('odds.toOne', { odds: rule.netOdds })}</dd>
                    <dt>{t('odds.returns')}</dt>
                    <dd className="text-ink">{t('odds.returnValue', { times: rule.returnedPerCoin })}</dd>
                  </dl>
                </li>
              ))}
            </ul>
            <div>
              <h3 className={sectionHeading}>{t('odds.zeroHeading')}</h3>
              <p>{t('odds.zeroText')}</p>
            </div>
            <div>
              <h3 className={sectionHeading}>{t('odds.edgeHeading')}</h3>
              <p>
                {t('odds.edgeText', {
                  edge: houseEdgePercent(locale),
                  back: POCKETS - 1,
                  pockets: POCKETS,
                  rtp: returnToPlayerPercent(locale),
                })}
              </p>
            </div>
            <p>{t('odds.independent')}</p>
            <div>
              <h3 className={sectionHeading}>{t('rules.limitsHeading')}</h3>
              <p>
                {t('slip.limits', {
                  maxBets: ROULETTE_LIMITS.maxBets,
                  min: coins(ROULETTE_LIMITS.minAmount),
                  max: coins(ROULETTE_LIMITS.maxAmount),
                  total: coins(ROULETTE_LIMITS.maxTotalStake),
                })}
              </p>
            </div>
            <div>
              <h3 className={sectionHeading}>{t('rules.resultsHeading')}</h3>
              <p>{t('wheel.note')}</p>
            </div>
            <div className="space-y-2">
              <h3 className={sectionHeading}>{t('wheel.pocketOrder')}</h3>
              <PocketList />
            </div>
            <button type="button" onClick={() => setOpen(false)} className={`${secondaryButton} w-full`}>
              {t('rules.close')}
            </button>
          </div>
        </ModalDialog>
      )}
    </>
  )
}
