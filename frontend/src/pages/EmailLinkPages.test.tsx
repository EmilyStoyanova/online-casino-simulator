import { screen, waitFor, within } from '@testing-library/react'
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
const CHECK_REGISTRATION = 'POST /api/v1/auth/registration/check'
const CHECK_VERIFICATION = 'POST /api/v1/auth/email-verification/check'

type Handler = Parameters<typeof stubApi>[0][string]

function backend(routes: Record<string, Handler>) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': noSession(),
    // The pages check their link when they open: usable unless a test says otherwise.
    [CHECK_REGISTRATION]: () => noContent(),
    [CHECK_VERIFICATION]: () => noContent(),
    ...routes,
  })
}

/** A response the test releases itself, to see the page while a request is pending. */
function deferred() {
  let resolve: (response: Response) => void = () => {}
  const promise = new Promise<Response>((settle) => {
    resolve = settle
  })
  return { promise, resolve: (response: Response) => resolve(response) }
}

async function completeForm(values: { displayName?: string; password?: string; adult?: boolean; legal?: boolean } = {}) {
  const user = userEvent.setup()
  const { displayName = 'Alice', password = PASSWORD, adult = true, legal = true } = values
  // The form appears once the link check has answered.
  await screen.findByRole('button', { name: 'Create account' })
  if (displayName) await user.type(screen.getByLabelText('Display name'), displayName)
  if (password) await user.type(screen.getByLabelText('Password'), password)
  if (adult) await user.click(screen.getByLabelText(/at least 18 years old/))
  if (legal) {
    await user.click(screen.getByLabelText(/I accept the Terms of Use/))
    await user.click(screen.getByLabelText(/I have read the Privacy Policy/))
  }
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
        body: { token: TOKEN, password: PASSWORD, displayName: 'Alice', adultConfirmed: true, termsAccepted: true, privacyAcknowledged: true },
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

    // The two legal controls are separate, start unchecked and link to the documents in a new tab.
    await screen.findByRole('button', { name: 'Create account' })
    expect(screen.getByLabelText(/I accept the Terms of Use/)).not.toBeChecked()
    expect(screen.getByLabelText(/I have read the Privacy Policy/)).not.toBeChecked()
    expect(within(screen.getByRole('main')).getByRole('link', { name: 'Terms of Use' })).toHaveAttribute('target', '_blank')
    expect(within(screen.getByRole('main')).getByRole('link', { name: 'Privacy Policy' })).toHaveAttribute('href', '/privacy')

    await completeForm({ displayName: 'Al', adult: false, legal: false })
    expect(await screen.findByText('Use 3 to 30 characters.')).toBeInTheDocument()
    expect(screen.getByText('Confirm that you are at least 18 years old.')).toBeInTheDocument()
    expect(screen.getByText('Accept the Terms of Use to continue.')).toBeInTheDocument()
    expect(screen.getByText('Confirm that you have read the Privacy Policy.')).toBeInTheDocument()
    expect(api.requestsTo(COMPLETE)).toHaveLength(0)

    const user = userEvent.setup()
    await user.clear(screen.getByLabelText('Display name'))
    await user.type(screen.getByLabelText('Display name'), 'Alice')
    await user.click(screen.getByLabelText(/at least 18 years old/))
    await user.click(screen.getByLabelText(/I accept the Terms of Use/))
    await user.click(screen.getByLabelText(/I have read the Privacy Policy/))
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

  it('checks the link read-only when the page opens and shows the form only once it can be used', async () => {
    const pending = deferred()
    const api = backend({ [CHECK_REGISTRATION]: () => pending.promise })
    renderApp(`/complete-registration#token=${TOKEN}`)

    expect(await screen.findByText('Checking your link…')).toBeInTheDocument()
    expect(screen.queryByLabelText('Display name')).not.toBeInTheDocument()
    await waitFor(() => expect(api.requestsTo(CHECK_REGISTRATION)).toHaveLength(1))
    expect(api.requestsTo(CHECK_REGISTRATION)[0]).toEqual(
      expect.objectContaining({ headers: expect.objectContaining({ 'X-XSRF-TOKEN': 'csrf-1' }), body: { token: TOKEN } }),
    )
    // The token travels only in the body, never in a URL.
    expect(api.requests.every((request) => !request.path.includes(TOKEN))).toBe(true)

    pending.resolve(noContent())
    expect(await screen.findByLabelText('Display name')).toBeInTheDocument()
    expect(screen.queryByText('Checking your link…')).not.toBeInTheDocument()
    expect(api.requestsTo(COMPLETE)).toHaveLength(0)
  })

  it.each([
    ['VERIFICATION_LINK_USED', 409, 'Link already used', 'This link has already been used. Sign in to continue.', 'Sign in'],
    ['VERIFICATION_LINK_INVALID', 400, 'Link not valid', 'This link is invalid or has expired. Request a new one.', 'Start again'],
  ])('shows %s as soon as the page opens, without the form', async (code, status, title, text, action) => {
    const api = backend({ [CHECK_REGISTRATION]: () => problemResponse(status, code) })
    renderApp(`/complete-registration#token=${TOKEN}`)

    const outcome = await screen.findByRole('region', { name: title })
    expect(outcome).toHaveTextContent(text)
    expect(within(outcome).getByRole('link', { name: action })).toBeInTheDocument()
    expect(screen.queryByLabelText('Display name')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
    expect(api.requestsTo(COMPLETE)).toHaveLength(0)
  })

  it('shows that registration is closed as soon as the page opens', async () => {
    backend({ [CHECK_REGISTRATION]: () => problemResponse(403, 'REGISTRATION_DISABLED') })
    renderApp(`/complete-registration#token=${TOKEN}`)

    expect(await screen.findByRole('region', { name: 'Registration is closed' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Display name')).not.toBeInTheDocument()
  })

  it('offers to try again when the link cannot be checked, and shows the form once it can', async () => {
    const api = backend({ [CHECK_REGISTRATION]: [() => problemResponse(429, 'TOO_MANY_ATTEMPTS'), () => noContent()] })
    renderApp(`/complete-registration#token=${TOKEN}`)

    const outcome = await screen.findByRole('region', { name: 'Link could not be checked' })
    expect(screen.queryByLabelText('Display name')).not.toBeInTheDocument()
    await userEvent.setup().click(within(outcome).getByRole('button', { name: 'Try again' }))

    expect(await screen.findByLabelText('Display name')).toBeInTheDocument()
    expect(api.requestsTo(CHECK_REGISTRATION)).toHaveLength(2)
    expect(api.requestsTo(COMPLETE)).toHaveLength(0)
  })
})

describe('Verify email', () => {
  it('confirms with the current password and offers sign-in', async () => {
    const api = backend({ [CONFIRM]: () => noContent() })
    renderApp(`/verify-email#token=${TOKEN}`)
    expect(api.requestsTo(CONFIRM)).toHaveLength(0)
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Password'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Confirm email address' }))

    const done = await screen.findByRole('region', { name: 'Email address confirmed' })
    expect(within(done).getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login')
    expect(api.requestsTo(CONFIRM)[0]?.body).toEqual({ token: TOKEN, password: PASSWORD })
  })

  it('keeps the form after a wrong password', async () => {
    backend({ [CONFIRM]: () => problemResponse(401, 'INVALID_CREDENTIALS') })
    renderApp(`/verify-email#token=${TOKEN}`)
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Password'), 'wrong-password-123')
    await user.click(screen.getByRole('button', { name: 'Confirm email address' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The email or password is incorrect.')
    expect(screen.getByLabelText('Password')).toBeInTheDocument()
  })

  it('offers a new link for an invalid one and then shows the check-your-email page', async () => {
    const api = backend({ [CONFIRM]: () => problemResponse(400, 'VERIFICATION_LINK_INVALID'), [RESEND]: () => noContent() })
    renderApp(`/verify-email#token=${TOKEN}`)
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Password'), PASSWORD)
    await user.click(screen.getByRole('button', { name: 'Confirm email address' }))

    const outcome = await screen.findByRole('region', { name: 'Link not valid' })
    await user.type(within(outcome).getByLabelText('Email'), 'alice@example.com')
    await user.click(within(outcome).getByRole('button', { name: 'Get a new link' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Check your email' })).toBeInTheDocument()
    expect(api.requestsTo(RESEND)[0]?.body).toEqual({ email: 'alice@example.com', language: 'en' })
  })

  it('checks the link when the page opens and asks for the password only once it can be used', async () => {
    const api = backend({})
    renderApp(`/verify-email#token=${TOKEN}`)

    expect(await screen.findByLabelText('Password')).toBeInTheDocument()
    expect(api.requestsTo(CHECK_VERIFICATION)[0]?.body).toEqual({ token: TOKEN })
    expect(api.requestsTo(CONFIRM)).toHaveLength(0)
  })

  it('shows a used link as soon as the page opens, without asking for the password', async () => {
    const api = backend({ [CHECK_VERIFICATION]: () => problemResponse(409, 'VERIFICATION_LINK_USED') })
    renderApp(`/verify-email#token=${TOKEN}`)

    const outcome = await screen.findByRole('region', { name: 'Link already used' })
    expect(within(outcome).getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login')
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
    expect(api.requestsTo(CONFIRM)).toHaveLength(0)
  })

  it('offers a new link as soon as the page opens for an invalid or expired one', async () => {
    backend({ [CHECK_VERIFICATION]: () => problemResponse(400, 'VERIFICATION_LINK_INVALID') })
    renderApp(`/verify-email#token=${TOKEN}`)

    const outcome = await screen.findByRole('region', { name: 'Link not valid' })
    expect(within(outcome).getByRole('button', { name: 'Get a new link' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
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
