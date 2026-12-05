import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { upStatus } from '../../test/fixtures'
import { csrfEndpoint, jsonResponse, noContent, noSession, problemResponse, stubApi } from '../../test/http'
import { renderApp } from '../../test/renderApp'

vi.mock('./resendCooldown', () => ({ RESEND_COOLDOWN_SECONDS: 3 }))

const REGISTER = 'POST /api/v1/auth/register'
const RESEND = 'POST /api/v1/auth/email-verification/resend'

function backend(register: Parameters<typeof stubApi>[0][string], resend: Parameters<typeof stubApi>[0][string] = noContent) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': noSession(),
    [REGISTER]: register,
    [RESEND]: resend,
  })
}

async function start(email = 'alice@example.com') {
  const user = userEvent.setup()
  if (email) await user.type(screen.getByLabelText('Email'), email)
  await user.click(screen.getByRole('button', { name: 'Send registration link' }))
  return user
}

describe('Registration start', () => {
  it('asks for the email only, sends no password and shows the check-your-email page without signing in', async () => {
    const api = backend(() => jsonResponse({ email: 'alice@example.com' }, 202))
    renderApp('/register')
    expect(screen.getByText(/cannot be bought, withdrawn or exchanged/)).toBeInTheDocument()
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Display name')).not.toBeInTheDocument()

    await start('  Alice@Example.com ')

    expect(await screen.findByRole('heading', { level: 1, name: 'Check your email' })).toBeInTheDocument()
    expect(screen.getByText('If alice@example.com can receive one, a link is on its way.')).toBeInTheDocument()
    expect(api.requestsTo(REGISTER)).toEqual([
      expect.objectContaining({
        headers: expect.objectContaining({ 'X-XSRF-TOKEN': 'csrf-1' }),
        body: { email: 'Alice@Example.com', language: 'en' },
      }),
    ])
    // Not signed in: the header still offers sign-in, no new CSRF token was needed.
    expect(screen.getByRole('navigation', { name: 'Account' })).toHaveTextContent('Sign in')
    expect(api.requestsTo('GET /api/v1/auth/csrf')).toHaveLength(1)
    expect(localStorage).toHaveLength(0)
    expect(sessionStorage).toHaveLength(0)
  })

  it('checks the email before sending and focuses it', async () => {
    const api = backend(() => jsonResponse({ email: 'x' }, 202))
    renderApp('/register')

    await start('not-an-email')

    expect(await screen.findByText('Enter a valid email address, e.g. alice@example.com.')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveFocus()
    expect(api.requestsTo(REGISTER)).toHaveLength(0)
  })

  it('replaces the form when registration is closed', async () => {
    backend(() => problemResponse(403, 'REGISTRATION_DISABLED'))
    renderApp('/register')

    await start()

    const closed = await screen.findByRole('region', { name: 'Registration is closed' })
    expect(within(closed).getByRole('link', { name: 'Go to sign in' })).toHaveAttribute('href', '/login')
    expect(screen.getByRole('heading', { name: 'Registration is closed' })).toHaveFocus()
  })

  it('shows the waiting time of 429 and disables the form meanwhile', async () => {
    backend(() => problemResponse(429, 'TOO_MANY_ATTEMPTS', {}, { 'Retry-After': '3600' }))
    renderApp('/register')

    await start()

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Too many registration attempts from this network. Try again in 60 minutes.',
    )
    expect(screen.getByRole('button', { name: 'Send registration link' })).toBeDisabled()
  })

  it('sends the email language of the interface', async () => {
    const api = backend(() => jsonResponse({ email: 'ivan@example.com' }, 202))
    renderApp('/register')
    const user = userEvent.setup()
    await user.click(within(screen.getByRole('group', { name: 'Language' })).getByRole('button', { name: 'BG Български' }))
    await user.type(screen.getByLabelText('Имейл'), 'ivan@example.com')
    await user.click(screen.getByRole('button', { name: 'Изпратете линк за регистрация' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Проверете имейла си' })).toBeInTheDocument()
    expect(api.requestsTo(REGISTER)[0]?.body).toEqual({ email: 'ivan@example.com', language: 'bg' })
  })
})

describe('Check your email', () => {
  it('offers a new link after a cooldown and says the same whatever the answer', { timeout: 20_000 }, async () => {
    // The cooldown is 3 s in this file (mocked above) instead of 60 s, so real timers can be used.
    const api = backend(() => jsonResponse({ email: 'alice@example.com' }, 202))
    renderApp('/register')
    const user = await start()

    const resend = await screen.findByRole('button', { name: 'Send a new link' })
    expect(resend).toBeDisabled()
    expect(screen.getByText(/You can request another link in \d+ s\./)).toBeInTheDocument()
    await waitFor(() => expect(resend).toBeEnabled(), { timeout: 8000 })

    await user.click(resend)

    expect(await screen.findByText('A new link is on its way.')).toBeInTheDocument()
    expect(api.requestsTo(RESEND)[0]?.body).toEqual({ email: 'alice@example.com', language: 'en' })
    // The cooldown starts again.
    expect(screen.getByRole('button', { name: 'Send a new link' })).toBeDisabled()
  })

  it('without an address offers to start again instead of a resend button', () => {
    backend(() => jsonResponse({}, 202))
    renderApp('/check-email')

    expect(screen.getByText('If the address can receive one, a link is on its way.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Send a new link' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Use a different address' })).toHaveAttribute('href', '/register')
  })
})
