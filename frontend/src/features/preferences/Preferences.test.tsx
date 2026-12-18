import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { alice, interestCatalog, startingWallet, upStatus } from '../../test/fixtures'
import { csrfEndpoint, jsonResponse, problemResponse, stubApi } from '../../test/http'
import { renderApp } from '../../test/renderApp'
import { usePrefersReducedMotion } from '../roulette/usePrefersReducedMotion'
import { PreferencesContext } from './preferencesContext'

const PREFERENCES = '/api/v1/users/me/preferences'

function backend(extra: Parameters<typeof stubApi>[0] = {}) {
  return stubApi({
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': () => jsonResponse(alice),
    'GET /api/v1/interests': () => jsonResponse(interestCatalog),
    'GET /api/v1/wallet': () => jsonResponse(startingWallet),
    [`GET ${PREFERENCES}`]: () => jsonResponse({ reducedMotion: 'OFF', soundEnabled: false }),
    ...extra,
  })
}

function Probe() {
  return <p>{usePrefersReducedMotion() ? 'reduced' : 'full'}</p>
}

function withSystemReduce(matches: boolean) {
  vi.stubGlobal('matchMedia', () => ({ matches, addEventListener: () => undefined, removeEventListener: () => undefined }))
}

describe('Reduced-motion preference', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    delete document.documentElement.dataset.reducedMotion
  })

  it('shows the stored setting on the profile and saves a new choice at once', async () => {
    const api = backend({ [`PUT ${PREFERENCES}`]: () => jsonResponse({ reducedMotion: 'ON', soundEnabled: false }) })
    renderApp('/profile')
    const section = await screen.findByRole('region', { name: 'Display' })
    const group = within(section).getByRole('group', { name: 'Reduce motion' })

    expect(await within(group).findByRole('radio', { name: 'Off: always show the animations' })).toBeChecked()
    expect(document.documentElement.dataset.reducedMotion).toBe('off')

    await userEvent.click(within(group).getByRole('radio', { name: 'On: always reduce motion' }))

    expect(await within(section).findByText('Setting saved.')).toBeInTheDocument()
    expect(within(group).getByRole('radio', { name: 'On: always reduce motion' })).toBeChecked()
    // The API replaces all preferences: the unchanged sound setting is sent along.
    expect(api.requestsTo(`PUT ${PREFERENCES}`)[0]?.body).toEqual({ reducedMotion: 'ON', soundEnabled: false })
    expect(api.requestsTo(`PUT ${PREFERENCES}`)[0]?.headers['X-XSRF-TOKEN']).toMatch(/^csrf-/)
    expect(document.documentElement.dataset.reducedMotion).toBe('on')
  })

  it('keeps the previous choice and explains a failed save', async () => {
    backend({ [`PUT ${PREFERENCES}`]: () => problemResponse(503, 'SERVICE_UNAVAILABLE') })
    renderApp('/profile')
    const group = await screen.findByRole('group', { name: 'Reduce motion' })
    await within(group).findByRole('radio', { name: 'Off: always show the animations', checked: true })

    await userEvent.click(within(group).getByRole('radio', { name: 'Use the device setting' }))

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(within(group).getByRole('radio', { name: 'Off: always show the animations' })).toBeChecked()
  })

  it('switches the sound effects on, off by default, keeping the motion setting', async () => {
    const api = backend({ [`PUT ${PREFERENCES}`]: () => jsonResponse({ reducedMotion: 'OFF', soundEnabled: true }) })
    renderApp('/profile')
    const sound = await screen.findByRole('checkbox', { name: 'Sound effects' })
    await screen.findByRole('radio', { name: 'Off: always show the animations', checked: true })
    expect(sound).not.toBeChecked()

    await userEvent.click(sound)

    expect(await screen.findByText('Setting saved.')).toBeInTheDocument()
    expect(sound).toBeChecked()
    expect(api.requestsTo(`PUT ${PREFERENCES}`)[0]?.body).toEqual({ reducedMotion: 'OFF', soundEnabled: true })
  })

  it.each([
    ['SYSTEM', false, 'full'],
    ['SYSTEM', true, 'reduced'],
    ['ON', false, 'reduced'],
    ['OFF', true, 'full'],
  ] as const)('%s with the device setting %s means %s motion', (reducedMotion, systemReduce, expected) => {
    withSystemReduce(systemReduce)
    render(
      <PreferencesContext value={{ reducedMotion, soundEnabled: false, save: () => Promise.resolve() }}>
        <Probe />
      </PreferencesContext>,
    )
    expect(screen.getByText(expected)).toBeInTheDocument()
  })
})
