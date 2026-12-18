import { afterEach, describe, expect, it, vi } from 'vitest'

describe('playResultSound', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.resetModules()
  })

  it('does nothing without Web Audio', async () => {
    vi.stubGlobal('AudioContext', undefined)
    const { playResultSound } = await import('./resultSound')
    expect(() => playResultSound()).not.toThrow()
  })

  it('plays one short, quiet sine tone through a gain envelope', async () => {
    const param = () => ({ setValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn() })
    const oscillator = { type: '', frequency: param(), connect: vi.fn((node: unknown) => node), start: vi.fn(), stop: vi.fn() }
    const gain = { gain: param(), connect: vi.fn() }
    const audio = { state: 'running', currentTime: 1, destination: {}, resume: vi.fn(), createOscillator: () => oscillator, createGain: () => gain }
    vi.stubGlobal('AudioContext', vi.fn(function AudioContextStub() {
      return audio
    }))
    const { playResultSound } = await import('./resultSound')

    playResultSound()

    expect(oscillator.type).toBe('sine')
    expect(oscillator.start).toHaveBeenCalledWith(1)
    expect(oscillator.stop).toHaveBeenCalledWith(1.26)
    expect(Math.max(...gain.gain.exponentialRampToValueAtTime.mock.calls.map(([value]) => value as number))).toBeLessThanOrEqual(0.08)
    expect(gain.connect).toHaveBeenCalledWith(audio.destination)
  })
})
