import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { alice, defaultPreferences, PREFERENCES, startingWallet, upStatus } from '../../test/fixtures'
import { csrfEndpoint, jsonResponse, problemResponse, stubApi } from '../../test/http'
import { renderApp } from '../../test/renderApp'

const RESTORE = 'POST /api/v1/wallet/restore'
const low = { balance: 40, updatedAt: '2026-12-18T09:00:00Z', restoreAvailable: true }
const restored = { balance: 1000, updatedAt: '2026-12-18T09:01:00Z', restoreAvailable: false }

function backend(wallet: Parameters<typeof stubApi>[0][string], extra: Parameters<typeof stubApi>[0] = {}) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': () => jsonResponse(alice),
    [PREFERENCES]: () => jsonResponse(defaultPreferences),
    'GET /api/v1/wallet': wallet,
    'GET /api/v1/wallet/transactions?limit=20': () => jsonResponse({ items: [], nextCursor: null }),
    ...extra,
  })
}

describe('Free balance restore', () => {
  it('is offered only while the server says it is available', async () => {
    backend(() => jsonResponse(startingWallet))
    renderApp('/wallet')

    expect(await screen.findByRole('link', { name: 'Balance 1,000 coins' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Free balance restore' })).not.toBeInTheDocument()
  })

  it('restores a low balance with the CSRF token and shows the server balance', async () => {
    const api = backend([() => jsonResponse(low), () => jsonResponse(restored)], { [RESTORE]: () => jsonResponse(restored) })
    renderApp('/wallet')

    await userEvent.click(await screen.findByRole('button', { name: 'Restore balance' }))

    expect(await screen.findByText('Your balance was restored.')).toBeInTheDocument()
    expect(api.requestsTo(RESTORE)).toHaveLength(1)
    expect(api.requestsTo(RESTORE)[0]?.body).toBeUndefined()
    expect(api.requestsTo(RESTORE)[0]?.headers['X-XSRF-TOKEN']).toMatch(/^csrf-/)
    await waitFor(() => expect(screen.getByRole('link', { name: 'Balance 1,000 coins' })).toBeInTheDocument())
    expect(screen.queryByRole('button', { name: 'Restore balance' })).not.toBeInTheDocument()
  })

  it('explains that the restore was already used today', async () => {
    backend(() => jsonResponse(low), { [RESTORE]: () => problemResponse(429, 'TOO_MANY_ATTEMPTS', {}, { 'Retry-After': '3600' }) })
    renderApp('/wallet')

    await userEvent.click(await screen.findByRole('button', { name: 'Restore balance' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The balance was already restored today.')
  })
})
