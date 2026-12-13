import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { alice, interestCatalog, startingWallet, upStatus } from '../../test/fixtures'
import { csrfEndpoint, jsonResponse, noContent, problemResponse, stubApi } from '../../test/http'
import { renderApp } from '../../test/renderApp'
import { PRIVACY_POLICY, PRIVACY_VERSION } from './privacyPolicy'
import { TERMS_OF_USE, TERMS_VERSION } from './termsOfUse'

const ACCEPT = 'POST /api/v1/users/me/legal-acceptance'
const DELETE = 'POST /api/v1/users/me/deletion'
const pending = { ...alice, legalAcceptanceRequired: true }

function backend(user: typeof alice, extra: Parameters<typeof stubApi>[0] = {}) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': () => jsonResponse(user),
    'GET /api/v1/interests': () => jsonResponse(interestCatalog),
    'GET /api/v1/wallet': () => jsonResponse(startingWallet),
    'GET /api/v1/wallet/transactions?limit=20': () => jsonResponse({ items: [], nextCursor: null }),
    ...extra,
  })
}

describe('Terms of Use', () => {
  it('is public, linked from the footer, states the product rules and marks itself as a draft', async () => {
    stubApi({
      'GET /api/v1/system/status': () => jsonResponse(upStatus),
      'GET /api/v1/users/me': () => problemResponse(401, 'AUTHENTICATION_REQUIRED'),
    })
    renderApp('/login')

    await userEvent.click(within(screen.getByRole('contentinfo')).getByRole('link', { name: 'Terms of Use' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Terms of Use' })).toBeInTheDocument()
    const main = screen.getByRole('main')
    expect(main).toHaveTextContent('educational and entertainment casino simulator')
    expect(main).toHaveTextContent('at least 18 years old')
    expect(main).toHaveTextContent('Virtual coins have no monetary value.')
    expect(main).toHaveTextContent('There are no real-money deposits, withdrawals, purchases or redeemable prizes.')
    expect(main).toHaveTextContent('It does not provide real-money gambling.')
    expect(screen.getByRole('region', { name: 'Draft for review, not final' })).toHaveTextContent("The operator's identity and contact details")
  })

  it('has the same structure and version in both languages, matching the backend', () => {
    const shape = (document: (typeof TERMS_OF_USE)['en']) =>
      [document.version, document.pending.length, document.sections.map((s) => [s.items?.length, s.paragraphs?.length, s.links?.map((l) => l.href)])]
    expect(shape(TERMS_OF_USE.bg)).toEqual(shape(TERMS_OF_USE.en))
    expect(shape(PRIVACY_POLICY.bg as never)).toEqual(shape(PRIVACY_POLICY.en as never))
    // application.yml: app.legal.terms-version and app.legal.privacy-version.
    expect([TERMS_VERSION, PRIVACY_VERSION]).toEqual(['2026-12-13', '2026-12-13'])
  })
})

describe('Acceptance of the legal documents', () => {
  it('stops a player who has not accepted before any player page, without wallet requests, and lets the documents be read', async () => {
    const api = backend(pending)
    renderApp('/wallet')

    expect(await screen.findByRole('heading', { level: 1, name: 'Before you continue' })).toBeInTheDocument()
    expect(api.requestsTo('GET /api/v1/wallet')).toHaveLength(0)
    expect(screen.getByLabelText(/I accept the Terms of Use/)).not.toBeChecked()
    expect(screen.getByLabelText(/I have read the Privacy Policy/)).not.toBeChecked()
    // Signing out stays in the header.
    expect(within(screen.getByRole('navigation', { name: 'Account' })).getByRole('button', { name: 'Sign out' })).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Delete account' })).toBeInTheDocument()

    await userEvent.click(within(screen.getByRole('main')).getByRole('link', { name: 'Terms of Use' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Terms of Use' })).toBeInTheDocument()
  })

  it('needs both separate confirmations, records them on the server and then shows the requested page', async () => {
    const api = backend(pending, { [ACCEPT]: () => jsonResponse(alice) })
    renderApp('/wallet')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Accept and continue' }))
    expect(screen.getByText('Accept the Terms of Use to continue.')).toBeInTheDocument()
    expect(screen.getByText('Confirm that you have read the Privacy Policy.')).toBeInTheDocument()
    expect(api.requestsTo(ACCEPT)).toHaveLength(0)

    await user.click(screen.getByLabelText(/I accept the Terms of Use/))
    await user.click(screen.getByLabelText(/I have read the Privacy Policy/))
    await user.click(screen.getByRole('button', { name: 'Accept and continue' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Wallet' })).toBeInTheDocument()
    expect(api.requestsTo(ACCEPT)[0]?.body).toEqual({ termsAccepted: true, privacyAcknowledged: true })
    await waitFor(() => expect(api.requestsTo('GET /api/v1/wallet').length).toBeGreaterThan(0))
  })
})

describe('Account deletion', () => {
  it('needs the confirmation and the current password, keeps the session on a wrong password, then signs out', async () => {
    const api = backend(alice, {
      [DELETE]: [() => problemResponse(401, 'INVALID_CREDENTIALS'), () => noContent()],
    })
    renderApp('/profile')
    const user = userEvent.setup()
    const section = await screen.findByRole('region', { name: 'Delete account' })

    await user.click(within(section).getByRole('button', { name: 'Delete my account' }))
    expect(within(section).getByText('Enter your password.')).toBeInTheDocument()
    expect(within(section).getByText('Confirm that you want to delete your account.')).toBeInTheDocument()
    expect(api.requestsTo(DELETE)).toHaveLength(0)

    await user.type(within(section).getByLabelText('Current password'), 'not-the-password')
    await user.click(within(section).getByLabelText(/deleted permanently/))
    await user.click(within(section).getByRole('button', { name: 'Delete my account' }))
    expect(await within(section).findByText('The password is incorrect.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'My profile' })).toBeInTheDocument()

    await user.clear(within(section).getByLabelText('Current password'))
    await user.type(within(section).getByLabelText('Current password'), 'correct-horse-battery-staple')
    await user.click(within(section).getByRole('button', { name: 'Delete my account' }))

    expect(await screen.findByText('Your account has been deleted.')).toBeInTheDocument()
    expect(api.requestsTo(DELETE)[1]?.body).toEqual({ password: 'correct-horse-battery-staple', confirmed: true })
    expect(api.requestsTo(DELETE)[1]?.headers['X-XSRF-TOKEN']).toMatch(/^csrf-/)
    expect(screen.getByRole('navigation', { name: 'Account' })).toHaveTextContent('Sign in')
  })
})
