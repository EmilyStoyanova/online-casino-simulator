/**
 * Legal pages, acceptance and account deletion in a real Chrome against the real backend and PostgreSQL of
 * the isolated e2e stack: the Terms of Use and the Privacy Policy are public; an existing player who has not
 * accepted them sees only the acceptance page until both separate confirmations are given; a player deletes
 * the account and can never sign in with it again.
 */
import { expect, test } from '@playwright/test'
import { createAccount, signIn, signInFromHome } from './support/accounts'
import { queryDatabase } from './support/stack'

test.describe('Legal documents and account deletion', () => {
  test('the documents are public and an existing player accepts them once before playing', async ({ page }) => {
    await page.goto('/')
    await page.getByRole('contentinfo').getByRole('link', { name: 'Terms of Use' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Terms of Use' })).toBeVisible()
    await page.getByRole('contentinfo').getByRole('link', { name: 'Privacy Policy' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Privacy Policy' })).toBeVisible()

    // An account from before V13: no recorded acceptance.
    const account = await createAccount('legal')
    queryDatabase(`UPDATE users SET terms_version = NULL, terms_accepted_at = NULL, privacy_version = NULL,
      privacy_acknowledged_at = NULL WHERE email = '${account.email}'`)
    await signInFromHome(page, account)

    await page.goto('/wallet')
    await expect(page.getByRole('heading', { level: 1, name: 'Before you continue' })).toBeVisible()
    await page.getByLabel(/I accept the Terms of Use/).check()
    await page.getByLabel(/I have read the Privacy Policy/).check()
    await page.getByRole('button', { name: 'Accept and continue' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Wallet' })).toBeVisible()
    await expect(page.getByRole('link', { name: /Balance 1,000 coins/ })).toBeVisible()
  })

  test('a player deletes the account, every session ends and the account cannot sign in again', async ({ page }) => {
    const account = await createAccount('delete')
    await signInFromHome(page, account)

    await page.goto('/profile')
    const section = page.getByRole('region', { name: 'Delete account' })
    await section.getByLabel('Current password').fill(account.password)
    await section.getByLabel(/deleted permanently/).check()
    await section.getByRole('button', { name: 'Delete my account' }).click()

    await expect(page.getByText('Your account has been deleted.')).toBeVisible()
    await expect(page.getByRole('navigation', { name: 'Account' })).toContainText('Sign in')

    await page.goto('/login')
    await signIn(page, account)
    await expect(page.getByRole('alert')).toContainText('The email or password is incorrect.')
  })
})
