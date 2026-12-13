import { describe, expect, it } from 'vitest'
import { alice, PASSWORD } from '../test/fixtures'
import { csrfEndpoint, deleteCookie, jsonResponse, noContent, problemResponse, signedIn, stubApi } from '../test/http'
import { readCsrfToken } from './csrf'
import {
  checkEmailVerificationLink,
  checkRegistrationLink,
  completeRegistration,
  confirmEmailVerification,
  login,
  logout,
  register,
  resendEmailVerification,
} from './authApi'

describe('authApi', () => {
  it('starts a registration with the email only and changes no session or token', async () => {
    const api = stubApi({
      'GET /api/v1/auth/csrf': csrfEndpoint(),
      'POST /api/v1/auth/register': () => jsonResponse({ email: 'alice@example.com' }, 202),
    })

    await expect(register({ email: 'alice@example.com', language: 'bg' })).resolves.toEqual({ email: 'alice@example.com' })

    expect(api.requests.map((r) => `${r.method} ${r.path}`)).toEqual(['GET /api/v1/auth/csrf', 'POST /api/v1/auth/register'])
    expect(api.requestsTo('POST /api/v1/auth/register')[0]).toMatchObject({
      headers: { 'X-XSRF-TOKEN': 'csrf-1' },
      body: { email: 'alice@example.com', language: 'bg' },
    })
    expect(readCsrfToken()).toBe('csrf-1')
  })

  it('sends the link operations with the token in the body only', async () => {
    const api = stubApi({
      'GET /api/v1/auth/csrf': csrfEndpoint(),
      'POST /api/v1/auth/registration/complete': () => jsonResponse({ email: 'alice@example.com' }, 201),
      'POST /api/v1/auth/email-verification/confirm': () => noContent(),
      'POST /api/v1/auth/email-verification/resend': () => noContent(),
      'POST /api/v1/auth/registration/check': () => noContent(),
      'POST /api/v1/auth/email-verification/check': () => noContent(),
    })
    const token = 'T'.repeat(43)

    await expect(checkRegistrationLink({ token })).resolves.toBeUndefined()
    await expect(checkEmailVerificationLink({ token })).resolves.toBeUndefined()

    await expect(completeRegistration({ token, password: PASSWORD, displayName: 'Alice', adultConfirmed: true, termsAccepted: true, privacyAcknowledged: true })).resolves.toEqual({
      email: 'alice@example.com',
    })
    await expect(confirmEmailVerification({ token, password: PASSWORD })).resolves.toBeUndefined()
    await expect(resendEmailVerification({ email: 'alice@example.com' })).resolves.toBeUndefined()

    expect(api.requests.every((r) => !r.path.includes(token))).toBe(true)
    expect(api.requestsTo('POST /api/v1/auth/email-verification/confirm')[0]?.body).toEqual({ token, password: PASSWORD })
    expect(api.requestsTo('POST /api/v1/auth/registration/check')[0]?.body).toEqual({ token })
    expect(api.requestsTo('POST /api/v1/auth/email-verification/check')[0]?.body).toEqual({ token })
  })

  it('logs in and replaces the deleted token', async () => {
    const api = stubApi({
      'GET /api/v1/auth/csrf': csrfEndpoint(),
      'POST /api/v1/auth/login': signedIn(alice),
    })

    await expect(login({ email: 'alice@example.com', password: PASSWORD })).resolves.toEqual(alice)

    expect(api.requestsTo('POST /api/v1/auth/login')[0]?.body).toEqual({ email: 'alice@example.com', password: PASSWORD })
    expect(readCsrfToken()).toBe('csrf-2')
  })

  it('logs out with the token and fetches a new one', async () => {
    const api = stubApi({
      'GET /api/v1/auth/csrf': csrfEndpoint(),
      'POST /api/v1/auth/logout': () => {
        deleteCookie('XSRF-TOKEN')
        return noContent()
      },
    })

    await expect(logout()).resolves.toBeUndefined()

    expect(api.requestsTo('POST /api/v1/auth/logout')[0]?.headers['X-XSRF-TOKEN']).toBe('csrf-1')
    expect(readCsrfToken()).toBe('csrf-2')
  })

  it('does not fail a successful login when the new token cannot be fetched', async () => {
    stubApi({
      'GET /api/v1/auth/csrf': [csrfEndpoint(), () => problemResponse(500, 'INTERNAL_ERROR')],
      'POST /api/v1/auth/login': signedIn(alice),
    })

    await expect(login({ email: 'alice@example.com', password: PASSWORD })).resolves.toEqual(alice)
    expect(readCsrfToken()).toBeNull()
  })

  it('passes failures on and keeps the token', async () => {
    const api = stubApi({
      'GET /api/v1/auth/csrf': csrfEndpoint(),
      'POST /api/v1/auth/login': () => problemResponse(401, 'INVALID_CREDENTIALS'),
    })

    await expect(login({ email: 'alice@example.com', password: 'wrong' })).rejects.toMatchObject({
      status: 401,
      code: 'INVALID_CREDENTIALS',
    })
    expect(api.requestsTo('GET /api/v1/auth/csrf')).toHaveLength(1)
    expect(readCsrfToken()).toBe('csrf-1')
  })
})
