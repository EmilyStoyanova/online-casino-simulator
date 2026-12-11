/**
 * Email verification against the real backend and PostgreSQL of the isolated stack. The backend writes
 * its emails to files (APP_EMAIL_PROVIDER=file); no email is ever sent and Brevo is never contacted.
 */
import { expect, test } from '@playwright/test'
import { createAccount, emailedLink, newAccount, registerInBrowser, signInFromHome } from './support/accounts'
import { queryDatabase } from './support/stack'

const header = (page: import('@playwright/test').Page) => page.getByRole('navigation', { name: 'Account' })

test('a registration link creates the account once, never signs in, and a used link only offers sign-in', async ({ page, context }) => {
  const account = newAccount('ev-flow')

  await registerInBrowser(page, account)
  // No session after the completion.
  expect((await context.cookies()).some((cookie) => cookie.name === 'SESSION')).toBe(false)
  expect(queryDatabase("select count(*), bool_and(email_verified_at is not null) from users where email = :'email'", { email: account.email })[0])
    .toEqual(['1', 't'])

  // The same link again: "already used" as soon as the page opens, without the form; still no session,
  // nothing changed, and no completion is even attempted.
  const completions: number[] = []
  page.on('response', (r) => {
    if (r.request().method() === 'POST' && r.url().endsWith('/api/v1/auth/registration/complete')) completions.push(r.status())
  })
  const link = await emailedLink(account.email, 'complete-registration')
  await page.goto(link)
  const used = page.getByRole('region', { name: 'Link already used' })
  await expect(used).toBeVisible()
  await expect(used.getByRole('link', { name: 'Sign in' })).toBeVisible()
  await expect(page.getByLabel('Display name')).toHaveCount(0)
  expect(completions).toEqual([])
  expect((await context.cookies()).some((cookie) => cookie.name === 'SESSION')).toBe(false)
  expect(queryDatabase("select display_name from users where email = :'email'", { email: account.email })).toEqual([[account.displayName]])

  // Signing in works.
  await page.goto('/login')
  await page.getByLabel('Email').fill(account.email)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(header(page).getByText(account.displayName)).toBeVisible()
})

test('opening a link changes nothing until the form is submitted', async ({ page }) => {
  const account = newAccount('ev-scanner')
  await page.goto('/register')
  await page.getByLabel('Email').fill(account.email)
  await page.getByRole('button', { name: 'Send registration link' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Check your email' })).toBeVisible()
  const link = await emailedLink(account.email, 'complete-registration')

  // A mail scanner (or a curious click) only loads the page.
  const scanner = await page.context().request.get(link)
  expect(scanner.status()).toBe(200)
  await page.goto(link)
  await expect(page.getByRole('heading', { level: 1, name: 'Finish your registration' })).toBeVisible()
  await expect(page).toHaveURL(/\/complete-registration$/)
  // The page checked the link read-only and shows the form; the link is still unused.
  await expect(page.getByLabel('Display name')).toBeVisible()

  expect(queryDatabase("select count(*) from users where email = :'email'", { email: account.email })).toEqual([['0']])
  expect(queryDatabase("select count(*) from email_verification_tokens where email = :'email' and consumed_at is null",
    { email: account.email })).toEqual([['1']])
})

test('a player from before email verification confirms with the current password, then signs in', async ({ page }) => {
  const account = await createAccount('ev-legacy')
  queryDatabase("update users set email_verified_at = null where email = :'email'", { email: account.email })

  await page.goto('/login')
  await page.getByLabel('Email').fill(account.email)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByText('Confirm your email address before you sign in. We can send you a new link.')).toBeVisible()
  await page.getByRole('button', { name: 'Send confirmation link' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Check your email' })).toBeVisible()

  await page.goto(await emailedLink(account.email, 'verify-email'))
  await expect(page).toHaveURL(/\/verify-email$/)
  await page.getByLabel('Password', { exact: true }).fill('wrong-password-123')
  await page.getByRole('button', { name: 'Confirm email address' }).click()
  await expect(page.getByRole('alert')).toContainText('The email or password is incorrect.')
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Confirm email address' }).click()
  const confirmed = page.getByRole('region', { name: 'Email address confirmed' })
  await expect(confirmed).toBeVisible()

  await confirmed.getByRole('link', { name: 'Sign in' }).click()
  await page.getByLabel('Email').fill(account.email)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(header(page).getByText(account.displayName)).toBeVisible()
})

test('a player session from before email verification ends on its next request', async ({ page }) => {
  const account = await createAccount('ev-session')
  await signInFromHome(page, account)
  queryDatabase(
    "delete from spring_session_attributes where attribute_name = 'com.casino.auth.service.SessionSignInService.EMAIL_VERIFICATION_ENFORCED'",
  )

  await page.goto('/profile')

  await expect(page.getByRole('heading', { level: 1, name: 'Sign in' })).toBeVisible()
  await expect(page.getByText('Your session has ended. Sign in again to continue.')).toBeVisible()
})
