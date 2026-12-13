import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { admin, alice, defaultPreferences, PREFERENCES, startingWallet, upStatus } from '../test/fixtures'
import { jsonResponse, noSession, stubApi } from '../test/http'
import { renderApp } from '../test/renderApp'

type Handlers = Parameters<typeof stubApi>[0][string]

/** No roulette route: the lobby must not request it. */
function backend(currentUser: Handlers = noSession()) {
  return stubApi({
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': currentUser,
    [PREFERENCES]: () => jsonResponse(defaultPreferences),
    'GET /api/v1/wallet': () => jsonResponse(startingWallet),
  })
}

const lobbyLinks = () => [screen.queryByRole('region', { name: 'Games' }), screen.queryByRole('link', { name: 'European roulette' })]

describe('Home page', () => {
  it('keeps the welcome page for visitors: introduction, account panel and platform status', async () => {
    backend()
    renderApp('/')

    // After the session check (until then `/` shows only a loading status, R7/R8).
    expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent('Learn the odds. Play without risk.')
    const account = screen.getByRole('region', { name: 'Your account' })
    expect(await within(account).findByText(/You are signed out\./)).toBeInTheDocument()
    expect(within(account).getByRole('link', { name: 'Create account' })).toHaveAttribute('href', '/register')
    expect(screen.getByRole('region', { name: 'Platform status' })).toBeInTheDocument()
    expect(lobbyLinks()).toEqual([null, null])
  })

  it('shows a signed-in player the game lobby: roulette, the Academy, one preview, the server balance in the header, the account panel and the status', async () => {
    const api = backend(() => jsonResponse(alice))
    renderApp('/')

    expect(await screen.findByRole('heading', { level: 1, name: 'Welcome back, Alice' })).toBeInTheDocument()
    expect(screen.getByText(/Your casino lobby\./)).toHaveTextContent('virtual coins with no monetary value')

    const games = screen.getByRole('region', { name: 'Games' })
    const roulette = within(games).getByRole('region', { name: 'European roulette' })
    // No availability claim (§7.7): the house edge and "virtual coins", not "play now".
    expect(within(roulette).getByText('Virtual coins')).toBeInTheDocument()
    expect(within(roulette).queryByText(/Not available/)).not.toBeInTheDocument()
    expect(within(roulette).getByText('House edge 1/37 · about 2.70 %')).toBeInTheDocument()
    expect(within(roulette).getByRole('link', { name: 'European roulette' })).toHaveAttribute('href', '/roulette')

    // The Academy links to its page and says that coins come only from quizzes.
    const academy = within(games).getByRole('region', { name: 'Academy' })
    expect(within(academy).getByRole('link', { name: 'Academy' })).toHaveAttribute('href', '/academy')
    expect(within(academy).getByText(/Coins come only from passed quizzes/)).toBeInTheDocument()

    // The preview: its status in words, and nothing to activate (no link, no button, no focus stop).
    const preview = within(games).getByRole('region', { name: 'Blackjack' })
    expect(within(preview).getByText('Planned after MVP')).toBeInTheDocument()
    expect(within(preview).queryByRole('link')).not.toBeInTheDocument()
    expect(within(preview).queryByRole('button')).not.toBeInTheDocument()
    expect(preview.querySelector('[tabindex]')).toBeNull()
    expect(within(games).getAllByRole('link')).toHaveLength(2)

    // Account details live on the profile page (W2-16 as amended 2026-11-26): no account panel here; the
    // header still names the player.
    expect(screen.queryByRole('region', { name: 'Your account' })).not.toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Account' })).toHaveTextContent('Signed in as Alice')
    // The platform status stays on `/` (AC-W5-03.4), collapsed under "Diagnostics" for a player.
    const diagnostics = screen.getByRole('button', { name: 'Diagnostics' })
    expect(diagnostics).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('region', { name: 'Platform status' })).not.toBeInTheDocument()
    await userEvent.setup().click(diagnostics)
    expect(diagnostics).toHaveAttribute('aria-expanded', 'true')
    expect(await within(screen.getByRole('region', { name: 'Platform status' })).findAllByText('UP')).not.toHaveLength(0)
    // The balance is the server's, in the header (a link to the wallet; AC-W5-04.2 as amended 2026-11-26):
    // no balance card in the lobby, and no other coin amount.
    expect(await screen.findByRole('link', { name: 'Balance 1,000 coins' })).toHaveAttribute('href', '/wallet')
    expect(screen.queryByRole('region', { name: 'Your balance' })).not.toBeInTheDocument()
    expect(screen.getAllByText(/\d[\d,]* coins/).map((element) => element.textContent)).toEqual(['1,000 coins'])
    expect(api.requests.map((request) => `${request.method} ${request.path}`).sort()).toEqual([
      'GET /api/v1/system/status',
      'GET /api/v1/users/me',
      PREFERENCES,
      'GET /api/v1/wallet',
    ].sort())
  })

  it('asks for the platform status once, also when the welcome page turns into the lobby', async () => {
    const api = backend(() => jsonResponse(alice))
    renderApp('/')

    await screen.findByRole('heading', { level: 1, name: 'Welcome back, Alice' })
    // Loaded while "Diagnostics" is still collapsed (the roulette availability check depends on it).
    await waitFor(() => expect(api.requestsTo('GET /api/v1/system/status')).toHaveLength(1))
    await userEvent.setup().click(screen.getByRole('button', { name: 'Diagnostics' }))
    expect(await within(screen.getByRole('region', { name: 'Platform status' })).findAllByText('UP')).not.toHaveLength(0)

    expect(api.requestsTo('GET /api/v1/system/status')).toHaveLength(1)
  })

  it('leads from the lobby to the roulette page', async () => {
    backend(() => jsonResponse(alice))
    renderApp('/')

    await userEvent.setup().click(await screen.findByRole('link', { name: 'European roulette' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'European roulette' })).toBeInTheDocument()
  })

  it('shows an administrator the welcome page with a note and no player actions', async () => {
    backend(() => jsonResponse(admin))
    renderApp('/')

    expect(await screen.findByText(/signed in as an administrator/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Learn the odds.')
    expect(within(screen.getByRole('region', { name: 'Your account' })).getByText('admin@example.com')).toBeInTheDocument()
    expect(lobbyLinks()).toEqual([null, null])
  })
})
