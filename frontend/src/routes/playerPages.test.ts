import { beforeEach, describe, expect, it, vi } from 'vitest'

/** Records which page modules were requested (each factory runs once per module load). */
const loaded: string[] = []
const page = (name: string) => () => {
  loaded.push(name)
  return { [name]: () => null }
}

describe('R7: route-level code splitting', () => {
  beforeEach(() => {
    loaded.length = 0
    vi.resetModules()
    vi.doMock('../pages/ProfilePage', page('ProfilePage'))
    vi.doMock('../pages/RoulettePage', page('RoulettePage'))
    vi.doMock('../pages/BlackjackPage', page('BlackjackPage'))
    vi.doMock('../pages/WalletPage', page('WalletPage'))
  })

  it('preloads only the split page in the address bar, also with a trailing slash', async () => {
    const { preloadRoute } = await import('./playerPages')

    preloadRoute('/roulette/')
    preloadRoute('/')
    preloadRoute('/login')
    preloadRoute('/unknown')

    await vi.waitFor(() => expect(loaded).toEqual(['RoulettePage']))
  })

  it('preloads every page behind the sign-in, each once', async () => {
    const { preloadPlayerPages, preloadRoute } = await import('./playerPages')

    preloadRoute('/wallet')
    preloadPlayerPages()

    await vi.waitFor(() => expect([...loaded].sort()).toEqual(['BlackjackPage', 'ProfilePage', 'RoulettePage', 'WalletPage']))
  })
})
