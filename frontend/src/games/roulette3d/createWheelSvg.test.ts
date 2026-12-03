import { describe, expect, it } from 'vitest'
import { EUROPEAN_WHEEL_ORDER } from '../../features/roulette/rouletteNumbers'
import { restingRotation } from '../roulette/wheelConfig'
import { createWheelGame } from './createWheelSvg'

describe('R6a: SVG fallback without WebGL', () => {
  it('draws 37 pockets with their numerals, no ball before a result, and no inline style', () => {
    const parent = document.createElement('div')
    createWheelGame(parent)

    const svg = parent.querySelector('svg[data-wheel="svg-fallback"]')
    expect(svg).toHaveAttribute('aria-hidden', 'true')
    expect(parent.querySelectorAll('path')).toHaveLength(37)
    expect([...parent.querySelectorAll('text')].map((text) => Number(text.textContent))).toEqual([...EUROPEAN_WHEEL_ORDER])
    expect(parent.querySelector('circle[visibility="hidden"]')).not.toBeNull()
    expect(parent.querySelector('[style]')).toBeNull()
  })

  it.each([0, 17, 32, 26, 36])('shows the server number %i at the front at once, with the ball', async (value) => {
    const parent = document.createElement('div')
    const game = createWheelGame(parent)
    await game.ready
    await game.spinTo(value)

    const angle = (restingRotation(value) * 180) / Math.PI
    expect(parent.querySelector('g')).toHaveAttribute('transform', `rotate(${angle})`)
    expect(parent.querySelector('circle[visibility="visible"]')).not.toBeNull()
  })

  it('rejects anything but 0–36, then nothing once destroyed; destroy removes the SVG', async () => {
    const parent = document.createElement('div')
    const game = createWheelGame(parent)

    await expect(game.spinTo(37)).rejects.toThrow(RangeError)
    game.destroy()
    game.destroy()
    expect(parent.querySelector('svg')).toBeNull()
    await expect(game.spinTo(5)).rejects.toThrow('The wheel is not shown.')
  })
})
