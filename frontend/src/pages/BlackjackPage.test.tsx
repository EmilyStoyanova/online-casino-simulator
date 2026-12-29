import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as resultSound from '../features/sound/resultSound'
import { alice, defaultPreferences, openBlackjackRound, PREFERENCES, startingWallet, upStatus, wonBlackjackRound } from '../test/fixtures'
import { csrfEndpoint, jsonResponse, problemResponse, stubApi } from '../test/http'
import { renderApp } from '../test/renderApp'
import type { BlackjackRound } from '../types/blackjack'

const START = 'POST /api/v1/games/blackjack/rounds'
const ACTIVE = 'GET /api/v1/games/blackjack/rounds/active'
const ROUND = `GET /api/v1/games/blackjack/rounds/${openBlackjackRound.roundId}`
const ACTIONS = `POST /api/v1/games/blackjack/rounds/${openBlackjackRound.roundId}/actions`
const HISTORY = 'GET /api/v1/games/blackjack/history?limit=10'

type Routes = Parameters<typeof stubApi>[0]

const hitRound: BlackjackRound = {
  ...openBlackjackRound,
  step: 1,
  playerHand: {
    cards: [...openBlackjackRound.playerHand.cards, { rank: 'TWO', suit: 'CLUBS' }],
    total: 18,
    soft: true,
  },
  allowedActions: ['HIT', 'STAND'],
}

function backend(routes: Routes = {}) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': () => jsonResponse(alice),
    [PREFERENCES]: () => jsonResponse(defaultPreferences),
    'GET /api/v1/wallet': () => jsonResponse(startingWallet),
    [ACTIVE]: () => jsonResponse({ round: null }),
    [HISTORY]: () => jsonResponse({ items: [], nextCursor: null }),
    ...routes,
  })
}

const networkFailure = () => Promise.reject(new TypeError('Failed to fetch'))
const button = (name: string | RegExp) => screen.findByRole('button', { name })
const cardsOf = (name: string) =>
  within(screen.getByRole('region', { name }))
    .getAllByRole('listitem')
    .map((card) => card.textContent)

async function placeBet(user: ReturnType<typeof userEvent.setup>, ...chips: number[]) {
  for (const chip of chips) await user.click(await button(`Add ${chip} coins`))
}

describe('Blackjack page', () => {
  beforeEach(() => {
    vi.spyOn(resultSound, 'playResultSound').mockImplementation(() => undefined)
  })

  it('collects a bet from chips within the limits and sends nothing before "Deal"', async () => {
    const api = backend()
    renderApp('/blackjack')
    const user = userEvent.setup()

    expect(await screen.findByRole('heading', { level: 1, name: 'Blackjack' })).toBeInTheDocument()
    expect(await screen.findByText('Place a bet and the server deals the cards.')).toBeInTheDocument()
    expect(await button('Deal')).toHaveAttribute('aria-disabled', 'true')
    await user.click(await button('Deal'))

    await placeBet(user, 100, 10, 10)
    expect(screen.getByText('Bet: 120 coins')).toBeInTheDocument()
    expect(await button('Add 500 coins')).toBeDisabled()
    expect(await button('Deal')).toHaveAttribute('aria-disabled', 'false')
    await user.click(await button('Clear'))
    expect(screen.getByText('Bet: 0 coins')).toBeInTheDocument()
    expect(api.requestsTo(START)).toHaveLength(0)
  })

  it('plays a round: deal, double down, the server’s result and the confirmed balance', async () => {
    const api = backend({
      [START]: () => jsonResponse(openBlackjackRound),
      [ACTIONS]: () => jsonResponse(wonBlackjackRound),
      'GET /api/v1/wallet': [
        () => jsonResponse(startingWallet),
        () => jsonResponse({ ...startingWallet, balance: 950 }),
        () => jsonResponse({ ...startingWallet, balance: 1100 }),
      ],
      [HISTORY]: [
        () => jsonResponse({ items: [], nextCursor: null }),
        () => jsonResponse({ items: [wonBlackjackRound], nextCursor: null }),
      ],
    })
    renderApp('/blackjack')
    const user = userEvent.setup()
    await placeBet(user, 10, 10, 10, 10, 10)
    await user.click(await button('Deal'))

    expect(await screen.findByText('Your turn. You have 16, the dealer shows 10.')).toBeInTheDocument()
    expect(cardsOf('You')).toEqual([expect.stringContaining('Ace of spades'), expect.stringContaining('5 of hearts')])
    expect(cardsOf('Dealer')).toEqual([expect.stringContaining('10 of diamonds'), 'Hidden card'])
    expect(screen.getByText('Soft 16')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Blackjack table' })).toHaveFocus()
    expect(await screen.findByRole('link', { name: 'Balance 950 coins' })).toBeInTheDocument()
    const [start] = api.requestsTo(START)
    expect(start?.body).toEqual({ bet: 50 })
    expect(start?.headers['Idempotency-Key']).toMatch(/^[0-9a-f-]{36}$/)
    expect(resultSound.playResultSound).not.toHaveBeenCalled()

    await user.click(await button('Double down'))

    const result = await screen.findByRole('heading', { name: 'You win' })
    expect(result).toHaveFocus()
    expect(screen.getByText(/Staked 100 coins, returned 200 coins, net \+100 coins\./)).toBeInTheDocument()
    expect(cardsOf('Dealer')).toEqual([expect.stringContaining('10 of diamonds'), expect.stringContaining('8 of spades')])
    expect(api.requestsTo(ACTIONS).map((request) => request.body)).toEqual([{ action: 'DOUBLE_DOWN', step: 0 }])
    expect(await screen.findByRole('link', { name: 'Balance 1,100 coins' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hit' })).not.toBeInTheDocument()
    // A new round is a new decision: the bet is empty again.
    expect(screen.getByText('Bet: 0 coins')).toBeInTheDocument()
    const history = screen.getByRole('region', { name: 'Your last rounds' })
    expect(await within(history).findByText('Stake 100 coins, payout 200 coins')).toBeInTheDocument()
  })

  it('plays the result sound only when the player has switched sound on', async () => {
    backend({
      [PREFERENCES]: () => jsonResponse({ ...defaultPreferences, soundEnabled: true }),
      [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }),
      [ACTIONS]: () => jsonResponse(wonBlackjackRound),
    })
    renderApp('/blackjack')
    await userEvent.setup().click(await button('Stand'))

    await screen.findByRole('heading', { name: 'You win' })
    expect(resultSound.playResultSound).toHaveBeenCalledTimes(1)
  })

  it('continues an open round after a reload and offers only the allowed actions', async () => {
    const api = backend({ [ACTIVE]: () => jsonResponse({ round: hitRound }) })
    renderApp('/blackjack')

    expect(await button('Hit')).toBeInTheDocument()
    expect(await button('Stand')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Double down' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deal' })).not.toBeInTheDocument()
    expect(api.requestsTo(START)).toHaveLength(0)
  })

  it('sends one request for a double click', async () => {
    const api = backend({ [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }), [ACTIONS]: () => jsonResponse(hitRound) })
    renderApp('/blackjack')
    await userEvent.setup().dblClick(await button('Hit'))

    expect(await screen.findByText('Soft 18')).toBeInTheDocument()
    expect(api.requestsTo(ACTIONS).filter((request) => (request.body as { step: number }).step === 0)).toHaveLength(1)
  })

  it('does not offer a double down that the balance cannot cover', async () => {
    const api = backend({
      [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }),
      'GET /api/v1/wallet': () => jsonResponse({ ...startingWallet, balance: 40 }),
    })
    renderApp('/blackjack')

    expect(await screen.findByText('Double down needs another 50 coins, more than your balance.')).toBeInTheDocument()
    await userEvent.setup().click(await button('Double down'))
    expect(api.requestsTo(ACTIONS)).toHaveLength(0)
  })

  it('repeats a start without an answer only on request, with the same key and bet', async () => {
    const api = backend({ [START]: [networkFailure, () => jsonResponse(openBlackjackRound)] })
    renderApp('/blackjack')
    const user = userEvent.setup()
    await placeBet(user, 10)
    await user.click(await button('Deal'))

    expect(await screen.findByText(/never charged twice/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deal' })).not.toBeInTheDocument()
    expect(api.requestsTo(START)).toHaveLength(1)
    await user.click(await button('Try again'))

    expect(await button('Hit')).toBeInTheDocument()
    const [first, second] = api.requestsTo(START)
    expect(second?.body).toEqual(first?.body)
    expect(second?.headers['Idempotency-Key']).toBe(first?.headers['Idempotency-Key'])
  })

  it('shows the open round when another tab already started one', async () => {
    backend({
      [START]: () => problemResponse(409, 'BLACKJACK_ROUND_ACTIVE'),
      [ACTIVE]: [() => jsonResponse({ round: null }), () => jsonResponse({ round: openBlackjackRound })],
    })
    renderApp('/blackjack')
    const user = userEvent.setup()
    await placeBet(user, 10)
    await user.click(await button('Deal'))

    expect(await screen.findByText(/You already had an open round/)).toBeInTheDocument()
    expect(await button('Hit')).toBeInTheDocument()
  })

  it('reads and shows the round when it moved on elsewhere, without repeating the action', async () => {
    const api = backend({
      [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }),
      [ACTIONS]: () => problemResponse(409, 'CONCURRENT_MODIFICATION'),
      [ROUND]: () => jsonResponse(hitRound),
    })
    renderApp('/blackjack')
    await userEvent.setup().click(await button('Stand'))

    expect(await screen.findByText(/had already moved on/)).toBeInTheDocument()
    expect(screen.getByText('Soft 18')).toBeInTheDocument()
    expect(api.requestsTo(ACTIONS)).toHaveLength(1)
  })

  it('checks the round after an action without an answer; until that works it offers nothing else', async () => {
    const api = backend({
      [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }),
      [ACTIONS]: networkFailure,
      [ROUND]: [networkFailure, () => jsonResponse(wonBlackjackRound)],
    })
    renderApp('/blackjack')
    const user = userEvent.setup()
    await user.click(await button('Stand'))

    const check = await button('Check the round')
    expect(screen.queryByRole('button', { name: 'Hit' })).not.toBeInTheDocument()
    await user.click(check)

    expect(await screen.findByRole('heading', { name: 'You win' })).toBeInTheDocument()
    expect(api.requestsTo(ACTIONS)).toHaveLength(1)
  })

  it('explains a rejected bet and keeps the table usable', async () => {
    backend({ [START]: () => problemResponse(409, 'INSUFFICIENT_FUNDS') })
    renderApp('/blackjack')
    const user = userEvent.setup()
    await placeBet(user, 10)
    await user.click(await button('Deal'))

    expect(await screen.findByText('Your balance is too low for this. Nothing was charged.')).toBeInTheDocument()
    expect(await button('Deal')).toBeInTheDocument()
  })

  it('offers no game when the server does not have it, and a retry when the table cannot be loaded', async () => {
    backend({ [ACTIVE]: () => problemResponse(404, 'NOT_FOUND') })
    const { unmount } = renderApp('/blackjack')
    expect(await screen.findByText(/not available on this server yet/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deal' })).not.toBeInTheDocument()
    unmount()

    backend({ [ACTIVE]: [() => problemResponse(500, 'INTERNAL_ERROR'), () => jsonResponse({ round: openBlackjackRound })] })
    renderApp('/blackjack')
    await userEvent.setup().click(await button('Try again'))
    expect(await button('Hit')).toBeInTheDocument()
  })

  it('animates new cards, but not with reduced motion', async () => {
    backend({ [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }) })
    const { container, unmount } = renderApp('/blackjack')
    await button('Hit')
    expect(container.querySelectorAll('.animate-deal')).toHaveLength(4)
    unmount()

    backend({
      [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }),
      [PREFERENCES]: () => jsonResponse({ ...defaultPreferences, reducedMotion: 'ON' }),
    })
    const reduced = renderApp('/blackjack')
    await button('Hit')
    await waitFor(() => expect(reduced.container.querySelectorAll('.animate-deal')).toHaveLength(0))
  })

  it('explains the rules in a dialog and speaks Bulgarian', async () => {
    localStorage.setItem('casino.locale', 'bg')
    backend({ [ACTIVE]: () => jsonResponse({ round: openBlackjackRound }) })
    renderApp('/blackjack')
    expect(await button('Удвои')).toBeInTheDocument()
    expect(cardsOf('Вие')[0]).toContain('Асо пика')

    await userEvent.setup().click(await button('Правила'))
    const dialog = await screen.findByRole('dialog', { name: 'Правила' })
    expect(within(dialog).getByText(/25 монети при залог 10 монети/)).toBeInTheDocument()
    expect(within(dialog).getByText(/спира на всяко 17/)).toBeInTheDocument()
  })
})
