import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { alice, PASSWORD, upStatus } from '../test/fixtures'
import { csrfEndpoint, jsonResponse, noContent, noSession, problemResponse, signedIn, stubApi } from '../test/http'
import { renderApp } from '../test/renderApp'

const TOKEN = 'T'.repeat(43)
const COMPLETE = 'POST /api/v1/auth/registration/complete'
const CONFIRM = 'POST /api/v1/auth/email-verification/confirm'
const RESEND = 'POST /api/v1/auth/email-verification/resend'
const LOGIN = 'POST /api/v1/auth/login'

type Handler = Parameters<typeof stubApi>[0][string]

function backend(routes: Record<string, Handler>) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': noSession(),
    ...routes,
  })
}

async function completeForm(values: { displayName?: string; password?: string; adult?: boolean } = {}) {
  const user = userEvent.setup()
  const { displayName = 'Alice', password = PASSWORD, adult = true } = values
  if (displayName) await user.type(screen.getByLabelText('Display name'), displayName)
  if (password) await user.type(screen.getByLabelText('Password'), password)
  if (adult) await user.click(screen.getByLabelText(/at least 18 years old/))
  await user.click(screen.getByRole('button', { name: 'Create account' }))
  return user
}

describe('Complete registration', () => {
  it('sends nothing until the user submits, then creates the account and offers sign-in without a session', async () => {
    const api = backend({ [COMPLETE]: () => jsonResponse({ email: 'alice@example.com' }, 201) })
    renderApp(`/complete-registration#token=${TOKEN}`)

    expect(await screen.findByRole('heading', { level: 1, name: 'Finish your registration' })).toBeInTheDocument()
    // A link scanner that only opens the page causes no request to the link operation.
    expect(api.requestsTo(COMPLETE)).toHaveLength(0)

    const user = await completeForm({ displayName: '  Alice ' })

    const done = await screen.findByRole('region', { name: 'Your account is ready' })
    expect(screen.getByRole('heading', { name: 'Your account is ready' })).toHaveFocus()
    expect(api.requestsTo(COMPLETE)).toEqual([
      expect.objectContaining({
        headers: expect.objectContaining({ 'X-XSRF-TOKEN': 'csrf-1' }),
        body: { token: TOKEN, password: PASSWORD, displayName: 'Alice', adultConfirmed: true },
      }),
    ])
    expect(screen.getByRole('navigation', { name: 'Account' })).toHaveTextContent('Sign in')

    // Sign-in is a separate step, with the address filled in.
    await user.click(within(done).getByRole('link', { name: 'Sign in' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Sign in' })).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveValue('alice@example.com')
  })

  it('checks the fields before sending and shows the server field errors', async () => {
    const api = backend({
      [COMPLETE]: () =>
        problemResponse(400, 'VALIDATION_FAILED', { errors: [{ field: 'password', message: 'must not equal the email' }] }),
    })
    renderApp(`/complete-registration#token=${TOKEN}`)

    await completeForm({ displayName: 'Al', adult: false })
    expect(await screen.findByText('Use 3 to 30 characters.')).toBeInTheDocument()
    expect(screen.getByText('Confirm that you are at least 18 years old.')).toBeInTheDocument()
    expect(api.requestsTo(COMPLETE)).toHaveLength(0)

    const user = userEvent.setup()
    await user.clear(screen.getByLabelText('Display name'))
    await user.type(screen.getByLabelText('Display name'), 'Alice')
    await user.click(screen.getByLabelText(/at least 18 years old/))
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText('Must not equal the email.', { exact: false })).toBeInTheDocument()
  })

  it.each([
    ['VERIFICATION_LINK_INVALID', 400, 'Link not valid', 'This link is invalid or has expired. Request a new one.', 'Start again'],
    ['VERIFICATION_LINK_USED', 409, 'Link already used', 'This link has already been used. Sign in to continue.', 'Sign in'],
  ])('replaces the form for %s', async (code, status, title, text, action) => {
    backend({ [COMPLETE]: () => problemResponse(status, code) })
    renderApp(`/complete-registration#token=${TOKEN}`)

    await completeForm()

    const outcome = await screen.findByRole('region', { name: title })
    expect(outcome).toHaveTextContent(text)
    expect(within(outcome).getByRole('link', { name: action })).toBeInTheDocument()
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
  })

  it('without a token explains how to get a link', () => {
    backend({})
    renderApp('/complete-registration')

    expect(screen.getByRole('region', { name: 'Link not valid' })).toHaveTextContent('This page needs the link from your email.')
    expect(screen.getByRole('link', { name: 'Start again' })).toHaveAttribute('href', '/register')
  })
})

describe('Verify email', () => {
  it('confirms with the current password and offers sign-in', async () => {
    const api = backend({ [CONFIRM]: () => noContent() })
    renderApp(`/verify-email#token=${TOKEN}`)
    expect(api.requestsTo(CONFIRM)).toHaveLength(0)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Password'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Confirm email address' }))

    const done = await screen.findByRole('region', { name: 'Email address confirmed' })
    expect(within(done).getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login')
    expect(api.requestsTo(CONFIRM)[0]?.body).toEqual({ token: TOKEN, password: PASSWORD })
  })

  it('keeps the form after a wrong password', async () => {
    backend({ [CONFIRM]: () => problemResponse(401, 'INVALID_CREDENTIALS') })
    renderApp(`/verify-email#token=${TOKEN}`)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Password'), 'wrong-password-123')
    await user.click(screen.getByRole('button', { name: 'Confirm email address' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The email or password is incorrect.')
    expect(screen.getByLabelText('Password')).toBeInTheDocument()
  })

  it('offers a new link for an invalid one and then shows the check-your-email page', async () => {
    const api = backend({ [CONFIRM]: () => problemResponse(400, 'VERIFICATION_LINK_INVALID'), [RESEND]: () => noContent() })
    renderApp(`/verify-email#token=${TOKEN}`)
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Password'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Confirm email address' }))

    const outcome = await screen.findByRole('region', { name: 'Link not valid' })
    await user.type(within(outcome).getByLabelText('Email'), 'alice@example.com')
    await user.click(within(outcome).getByRole('button', { name: 'Get a new link' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Check your email' })).toBeInTheDocument()
    expect(api.requestsTo(RESEND)[0]?.body).toEqual({ email: 'alice@example.com', language: 'en' })
  })
})

describe('Sign in with an unverified address', () => {
  it('explains the state and sends a new confirmation link for the entered address', async () => {
    const api = backend({ [LOGIN]: () => problemResponse(403, 'EMAIL_NOT_VERIFIED'), [RESEND]: () => noContent() })
    renderApp('/login')
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), 'legacy@example.com')
    await user.type(screen.getByLabelText('Password'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Confirm your email address before you sign in. We can send you a new link.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Send confirmation link' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Check your email' })).toBeInTheDocument()
    expect(api.requestsTo(RESEND)[0]?.body).toEqual({ email: 'legacy@example.com', language: 'en' })
  })

  it('signs a verified player in as before', async () => {
    backend({ [LOGIN]: signedIn(alice) })
    renderApp('/login')
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), 'alice@example.com')
    await user.type(screen.getByLabelText('Password'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await within(screen.getByRole('navigation', { name: 'Account' })).findByText('Alice')).toBeInTheDocument()
  })
})
