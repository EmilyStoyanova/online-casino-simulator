/**
 * Blackjack browser scenario (docs/plans/blackjack.md) against the real backend and PostgreSQL of the
 * isolated stack. Nothing is mocked and no card is forced: the tests follow whatever the server deals and
 * check it against the published rules and the ledger. The lost answers reach the real server first.
 */
import { expect, test, type Page } from '@playwright/test'
import { createAccount, signInFromHome } from './support/accounts'
import { queryDatabase } from './support/stack'

interface Hand {
  cards: { rank: string; suit: string }[]
  total: number
}
interface Round {
  roundId: string
  status: 'PLAYER_TURN' | 'SETTLED'
  step: number
  bet: number
  totalStake: number
  playerHand: Hand
  dealerHand: Hand
  outcome: 'BLACKJACK' | 'WIN' | 'PUSH' | 'LOSS' | 'BUST' | null
  totalPayout: number | null
  balance: number
}

const ROUNDS = '**/api/v1/games/blackjack/rounds'
const ACTIONS = '**/api/v1/games/blackjack/rounds/*/actions'
const TITLES = { BLACKJACK: 'Blackjack', WIN: 'You win', PUSH: 'Push: a tie', LOSS: 'The dealer wins', BUST: 'Bust: more than 21' } as const
const coins = (n: number) => `${new Intl.NumberFormat('en-GB').format(n)} ${n === 1 ? 'coin' : 'coins'}`
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })

async function openTable(page: Page, label: string): Promise<void> {
  await signInFromHome(page, await createAccount(label))
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Blackjack' }).click()
  await expect(button(page, 'Deal')).toBeVisible()
}

async function deal(page: Page): Promise<Round> {
  await button(page, 'Add 10 coins').click()
  const answer = page.waitForResponse((r) => r.request().method() === 'POST' && r.url().endsWith('/blackjack/rounds'))
  await button(page, 'Deal').click()
  const response = await answer
  expect(response.status()).toBe(200)
  return (await response.json()) as Round
}

/** Deals until a round stays open: about one in eleven settles at once with a natural. */
async function dealOpenRound(page: Page): Promise<Round> {
  for (let attempt = 0; attempt < 12; attempt++) {
    const round = await deal(page)
    if (round.status === 'PLAYER_TURN') return round
    await expectResult(page, round)
  }
  throw new Error('Twelve naturals in a row')
}

/** The page shows the server's result, and it follows the published payouts. */
async function expectResult(page: Page, round: Round): Promise<void> {
  if (round.outcome === null) throw new Error('The round is still open')
  const factor = { BLACKJACK: 2.5, WIN: 2, PUSH: 1, LOSS: 0, BUST: 0 }[round.outcome]
  expect(round.totalPayout).toBe(round.totalStake * factor)
  await expect(page.getByRole('heading', { level: 2, name: TITLES[round.outcome], exact: true })).toBeVisible()
  await expect(page.getByText(`Staked ${coins(round.totalStake)}, returned ${coins(round.totalPayout ?? 0)}`)).toBeVisible()
  await expect(page.locator('header').getByText(/^Balance/).locator('xpath=..')).toContainText(coins(round.balance))
}

function ledger(roundId: string): string[][] {
  return queryDatabase("select type, amount from wallet_transactions where reference = :'id' order by id", { id: roundId })
}

test.describe('Blackjack against the real backend', () => {
  test('a round survives a reload with the dealer’s card hidden, then settles once', async ({ page }) => {
    await openTable(page, 'bj-round')
    const opened = await dealOpenRound(page)
    expect(opened.dealerHand.cards).toHaveLength(1)
    expect(ledger(opened.roundId)).toEqual([['BLACKJACK_STAKE', '-10']])

    await page.reload()
    await expect(page.getByText(`Your turn. You have ${opened.playerHand.total}, the dealer shows ${opened.dealerHand.total}.`)).toBeVisible()
    await expect(page.getByText('Hidden card')).toHaveCount(1)
    await expect(button(page, 'Deal')).toHaveCount(0)

    const answer = page.waitForResponse(ACTIONS)
    await button(page, 'Stand').click()
    const settled = (await (await answer).json()) as Round
    expect(settled.roundId).toBe(opened.roundId)
    expect(settled.dealerHand.total).toBeGreaterThanOrEqual(17)
    await expectResult(page, settled)
    const payout = settled.totalPayout ?? 0
    expect(ledger(opened.roundId)).toEqual([['BLACKJACK_STAKE', '-10'], ...(payout > 0 ? [['BLACKJACK_PAYOUT', String(payout)]] : [])])

    await expect(page.getByRole('region', { name: 'Your last rounds' }).getByRole('listitem').first()).toContainText(
      `Stake ${coins(settled.totalStake)}, payout ${coins(payout)}`,
    )
    await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Wallet' }).click()
    await expect(page.getByRole('table', { name: 'Wallet entries, newest first' }).getByRole('row').nth(1)).toContainText(
      payout > 0 ? 'Blackjack payout' : 'Blackjack stake',
    )
  })

  test('double down takes the second stake and exactly one card', async ({ page }) => {
    await openTable(page, 'bj-double')
    const opened = await dealOpenRound(page)
    const answer = page.waitForResponse(ACTIONS)
    await button(page, 'Double down').click()
    const settled = (await (await answer).json()) as Round

    expect(settled.playerHand.cards).toHaveLength(3)
    expect(settled.totalStake).toBe(20)
    await expectResult(page, settled)
    expect(ledger(opened.roundId).slice(0, 2)).toEqual([['BLACKJACK_STAKE', '-10'], ['BLACKJACK_STAKE', '-10']])
  })

  test('a deal whose answer is lost is repeated with the same key and charged once', async ({ page }) => {
    await openTable(page, 'bj-lost-deal')
    let lost: { key: string; round: Round } | undefined
    await page.route(ROUNDS, async (route) => {
      const upstream = await route.fetch()
      lost = { key: route.request().headers()['idempotency-key'], round: (await upstream.json()) as Round }
      await route.abort('connectionreset')
    }, { times: 1 })
    await button(page, 'Add 10 coins').click()
    await button(page, 'Deal').click()
    await expect(button(page, 'Try again')).toBeVisible()

    const retried = page.waitForResponse((r) => r.request().method() === 'POST' && r.url().endsWith('/blackjack/rounds'))
    await button(page, 'Try again').click()
    const response = await retried
    expect(response.request().headers()['idempotency-key']).toBe(lost!.key)
    expect(await response.json()).toEqual(lost!.round)
    expect(ledger(lost!.round.roundId).filter(([type]) => type === 'BLACKJACK_STAKE')).toHaveLength(1)
  })

  test('an action whose answer is lost is read back, never sent again', async ({ page }) => {
    await openTable(page, 'bj-lost-action')
    const opened = await dealOpenRound(page)
    let actions = 0
    let settled: Round | undefined
    await page.route(ACTIONS, async (route) => {
      actions++
      settled = (await (await route.fetch()).json()) as Round
      await route.abort('connectionreset')
    })
    await button(page, 'Stand').click()

    await expect.poll(() => settled?.status).toBe('SETTLED')
    await expectResult(page, settled!)
    expect(actions).toBe(1)
    expect(ledger(opened.roundId).filter(([type]) => type === 'BLACKJACK_STAKE')).toHaveLength(1)
  })
})
