import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { PRIVACY_POLICY } from '../features/legal/privacyPolicy'
import { LOCALE_STORAGE_KEY } from '../i18n/locales'
import { upStatus } from '../test/fixtures'
import { jsonResponse, noSession, stubApi } from '../test/http'
import { renderApp } from '../test/renderApp'

function visitor() {
  stubApi({
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': noSession(),
  })
}

describe('Privacy policy', () => {
  it('is reachable without signing in from the footer of every page', async () => {
    visitor()
    renderApp('/login')

    await userEvent.click(within(screen.getByRole('contentinfo')).getByRole('link', { name: 'Privacy Policy' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Privacy Policy' })).toBeInTheDocument()
    for (const name of ['Who is responsible', 'Sign-in, security, cookies and browser storage', 'Deleting your account', 'Embedded YouTube videos', 'Service providers']) {
      expect(screen.getByRole('heading', { level: 2, name })).toBeInTheDocument()
    }
    // A draft until the operator provides the missing information; pseudonymised data is not called anonymous.
    expect(screen.getByRole('region', { name: 'Draft for review, not final' })).toHaveTextContent('The legal grounds for each processing purpose')
    expect(screen.getByRole('main')).toHaveTextContent('That is pseudonymised data, not anonymous data.')
    expect(screen.getByRole('main')).toHaveTextContent('there are no real-money deposits, withdrawals or redeemable prizes')
    expect(screen.getByRole('link', { name: 'Google Privacy Policy' })).toHaveAttribute('href', 'https://policies.google.com/privacy')
    expect(screen.getByRole('link', { name: 'YouTube Terms of Service' })).toHaveAttribute('href', 'https://www.youtube.com/t/terms')
    for (const provider of ['Vercel', 'Render', 'Neon', 'Brevo', 'Google / YouTube']) {
      expect(screen.getByText(new RegExp(`^${provider}:`))).toBeInTheDocument()
    }
  })

  it('is shown in Bulgarian', async () => {
    localStorage.setItem(LOCALE_STORAGE_KEY, 'bg')
    visitor()
    renderApp('/privacy')

    expect(await screen.findByRole('heading', { level: 1, name: 'Политика за поверителност' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'Вградени видеа от YouTube' })).toBeInTheDocument()
  })

  it('has the same sections in both languages', () => {
    const shape = (locale: 'en' | 'bg') =>
      PRIVACY_POLICY[locale].sections.map((section) => [section.items?.length, section.paragraphs?.length, section.links?.map((link) => link.href)])
    expect(shape('bg')).toEqual(shape('en'))
  })
})
