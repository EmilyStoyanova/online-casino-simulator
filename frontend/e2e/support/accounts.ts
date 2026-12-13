import { randomBytes } from 'node:crypto'
import { expect, type Page } from '@playwright/test'
import { existsSync, readdirSync, readFileSync } from 'node:fs'
import { request as httpRequest } from 'node:http'
import { join } from 'node:path'
import { BACKEND_PORT, MAIL_DIR } from './stack'

export interface Account {
  email: string
  password: string
  displayName: string
}

/** A unique, disposable account (random password, never printed). */
export function newAccount(label: string): Account {
  const id = `${Date.now().toString(36)}${randomBytes(3).toString('hex')}`
  return {
    email: `e2e-${label}-${id}@example.test`,
    password: `E2e-${randomBytes(12).toString('base64url')}-pw`,
    displayName: `E2E ${label}`.slice(0, 30),
  }
}

/**
 * One HTTP exchange with the backend from `localAddress` (a loopback address other than 127.0.0.1): the
 * backend sees that address as the client IP. Returns the status and the `Set-Cookie` values.
 */
function exchange(localAddress: string, method: string, path: string, headers: Record<string, string>, body?: unknown):
    Promise<{ status: number; cookies: string[] }> {
  return new Promise((resolve, reject) => {
    const payload = body === undefined ? undefined : JSON.stringify(body)
    const req = httpRequest({ host: '127.0.0.1', port: BACKEND_PORT, localAddress, method, path,
      headers: { ...headers, ...(payload ? { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(payload) } : {}) } },
    (res) => {
      res.resume()
      res.on('end', () => resolve({ status: res.statusCode ?? 0, cookies: res.headers['set-cookie'] ?? [] }))
    })
    req.on('error', reject)
    if (payload) req.write(payload)
    req.end()
  })
}

/** A random loopback address other than 127.0.0.1 (the browser's, through the Vite proxy). */
function fixtureClientAddress(): string {
  const [a, b, c] = randomBytes(3)
  return `127.${(a % 250) + 1}.${b % 256}.${(c % 250) + 2}`
}

/**
 * The newest emailed link of `kind` for `email`, read from the files the backend writes
 * (APP_EMAIL_PROVIDER=file, {@link MAIL_DIR}). The outbox worker sends within seconds; this waits for it.
 */
export async function emailedLink(email: string, kind: 'complete-registration' | 'verify-email'): Promise<string> {
  const pattern = new RegExp(`https?://\\S+/${kind}#token=[A-Za-z0-9_-]{43}`)
  const deadline = Date.now() + 30_000
  while (Date.now() < deadline) {
    const files = existsSync(MAIL_DIR) ? readdirSync(MAIL_DIR).filter((name) => name.endsWith('.txt')).sort().reverse() : []
    for (const name of files) {
      const text = readFileSync(join(MAIL_DIR, name), 'utf8')
      const link = pattern.exec(text)?.[0]
      if (text.startsWith(`To: ${email}\n`) && link) return link
    }
    await new Promise((resolve) => setTimeout(resolve, 250))
  }
  throw new Error(`No ${kind} link was emailed to the test address within 30 s`)
}

/**
 * Registers an account through the real API: start, emailed link, completion (as the address owner does).
 * Each fixture connects from its own loopback client address (127.x.y.z), so fixtures never use up the
 * registration limit (10 per client IP and hour) of each other or of the browser tests, and the limit
 * itself stays as configured.
 */
export async function createAccount(label: string): Promise<Account> {
  const account = newAccount(label)
  const from = fixtureClientAddress()
  const csrf = await exchange(from, 'GET', '/api/v1/auth/csrf', {})
  const cookie = csrf.cookies.map((c) => c.split(';')[0]).find((c) => c.startsWith('XSRF-TOKEN=')) ?? ''
  const headers = { Cookie: cookie, 'X-XSRF-TOKEN': decodeURIComponent(cookie.slice('XSRF-TOKEN='.length)) }
  const started = await exchange(from, 'POST', '/api/v1/auth/register', headers, { email: account.email })
  expect(started.status, 'fixture registration start').toBe(202)
  const link = await emailedLink(account.email, 'complete-registration')
  const completed = await exchange(from, 'POST', '/api/v1/auth/registration/complete', headers, {
    token: link.split('#token=')[1], password: account.password, displayName: account.displayName, adultConfirmed: true,
    termsAccepted: true, privacyAcknowledged: true,
  })
  expect(completed.status, 'fixture registration completion').toBe(201)
  return account
}

/** Registers through the browser as a user does: email, emailed link, completion form; ends on the sign-in page. */
export async function registerInBrowser(page: Page, account: Account): Promise<void> {
  await page.goto('/register')
  await page.getByLabel('Email').fill(account.email)
  await page.getByRole('button', { name: 'Send registration link' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Check your email' })).toBeVisible()
  await page.goto(await emailedLink(account.email, 'complete-registration'))
  // The page removed the token fragment from the address at once.
  await expect(page).toHaveURL(/\/complete-registration$/)
  await page.getByLabel('Display name').fill(account.displayName)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByLabel(/at least 18 years old/).check()
  await page.getByLabel(/I accept the Terms of Use/).check()
  await page.getByLabel(/I have read the Privacy Policy/).check()
  await page.getByRole('button', { name: 'Create account' }).click()
  await expect(page.getByRole('heading', { name: 'Your account is ready' })).toBeVisible()
  await page.getByRole('region', { name: 'Your account is ready' }).getByRole('link', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Sign in' })).toBeVisible()
  await expect(page.getByLabel('Email')).toHaveValue(account.email)
}

/** Fills and submits the login form of the current page. */
export async function signIn(page: Page, account: Account): Promise<void> {
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
  await page.getByLabel('Email').fill(account.email)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Sign in' }).click()
}

/** Opens the login page directly and signs in; ends on the home page. */
export async function signInFromHome(page: Page, account: Account): Promise<void> {
  await page.goto('/login')
  await signIn(page, account)
  await expect(page.getByRole('navigation', { name: 'Account' }).getByText(account.displayName)).toBeVisible()
}

/** Status codes of the profile updates the page sends (real responses, nothing is mocked). */
export function recordProfileUpdates(page: Page): number[] {
  const statuses: number[] = []
  page.on('response', (response) => {
    if (response.request().method() === 'PATCH' && response.url().endsWith('/api/v1/users/me')) {
      statuses.push(response.status())
    }
  })
  return statuses
}
