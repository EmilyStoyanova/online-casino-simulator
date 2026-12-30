import { expect, test } from '@playwright/test'
import { createAccount, signInFromHome } from './support/accounts'

test('public pages, lobby, account pages and game tables fit desktop, tablet and mobile', async ({ page }) => {
  test.setTimeout(180_000)

  async function checkWidths(view: string) {
    await page.evaluate(() => document.fonts.ready.then(() => undefined))
    for (const width of [1440, 768, 390]) {
      await page.setViewportSize({ width, height: 900 })
      const overflow = () => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      await expect.poll(overflow, `${view} at ${width}px`).toBeLessThanOrEqual(0)
    }
  }

  await page.goto('/')
  await expect(page.getByRole('heading', { name: /Learn the odds/ })).toBeVisible()
  await checkWidths('Welcome')
  for (const path of ['/login', '/register']) {
    await page.goto(path)
    await expect(page.getByLabel('Email', { exact: true })).toBeVisible()
    await checkWidths(path)
  }

  const account = await createAccount('layout')
  await signInFromHome(page, account)
  await expect(page.getByRole('main').getByRole('link', { name: 'Blackjack' })).toBeVisible()
  await checkWidths('Lobby')
  await page.goto('/wallet')
  await expect(page.getByText('Starting balance').first()).toBeVisible()
  await checkWidths('Wallet')
  await page.goto('/profile')
  await expect(page.getByText(account.email, { exact: true })).toBeVisible()
  await checkWidths('Profile')
  await page.goto('/roulette')
  await expect(page.getByRole('region', { name: 'Place your bets' })).toBeVisible()
  await checkWidths('Roulette')
  await page.goto('/blackjack')
  await page.getByRole('button', { name: 'Add 10 coins', exact: true }).click()
  await page.getByRole('button', { name: 'Deal', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Dealer', exact: true })).toBeVisible()
  await checkWidths('Blackjack with cards')
})
