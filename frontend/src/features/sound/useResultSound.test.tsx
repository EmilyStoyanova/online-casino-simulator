import { render } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { PreferencesContext } from '../preferences/preferencesContext'
import { playResultSound } from './resultSound'
import { useResultSound } from './useResultSound'

vi.mock('./resultSound', () => ({ playResultSound: vi.fn() }))

function Probe({ result }: { result: unknown }) {
  useResultSound(result)
  return null
}

function view(soundEnabled: boolean, result: unknown) {
  const tree = (value: unknown) => (
    <PreferencesContext value={{ reducedMotion: 'SYSTEM', soundEnabled, save: () => Promise.resolve() }}>
      <Probe result={value} />
    </PreferencesContext>
  )
  const rendered = render(tree(result))
  return { show: (next: unknown) => rendered.rerender(tree(next)) }
}

describe('Result sound', () => {
  afterEach(() => {
    vi.mocked(playResultSound).mockClear()
  })

  it('plays once for each new result, the same for wins and losses, only when switched on', () => {
    const won = { winningNumber: 17, totalPayout: 360 }
    const lost = { winningNumber: 8, totalPayout: 0 }
    const { show } = view(true, null)
    expect(playResultSound).not.toHaveBeenCalled()

    show(won)
    show(won)
    show(lost)

    expect(playResultSound).toHaveBeenCalledTimes(2)
    expect(vi.mocked(playResultSound).mock.calls).toEqual([[], []])
  })

  it('stays silent by default', () => {
    const { show } = view(false, null)
    show({ winningNumber: 17, totalPayout: 360 })
    expect(playResultSound).not.toHaveBeenCalled()
  })
})
