import { describe, expect, it } from 'vitest'
import { WHEEL_COLORS } from '../games/roulette/wheelConfig'
import tokensCss from './tokens.css?raw'
import { colorDeclarations, hexToNumber, parseThemeColors, THEME_COLOR_NAMES } from './themeColors'

/** A complete token file in which every colour is black, except the overrides. */
function tokenFile(overrides: Record<string, string> = {}, omit: readonly string[] = []): string {
  const lines = THEME_COLOR_NAMES.filter((name) => !omit.includes(name)).map(
    (name) => `  --color-${name}: ${overrides[name] ?? '#000000'};`,
  )
  return `@theme static {\n${lines.join('\n')}\n}`
}

describe('parseThemeColors', () => {
  it('reads hex values, lower-cased, and resolves references', () => {
    const colors = parseThemeColors(tokenFile({ gold: '#E5B85C', focus: 'var(--color-gold)', action: 'var(--color-focus)' }))
    expect(colors.gold).toBe('#e5b85c')
    expect(colors.focus).toBe('#e5b85c')
    expect(colors.action).toBe('#e5b85c')
  })

  it('ignores comments', () => {
    expect(parseThemeColors(`/* --color-gold: #ffffff; */\n${tokenFile({ gold: '#e5b85c' })}`).gold).toBe('#e5b85c')
  })

  it('rejects a missing token', () => {
    expect(() => parseThemeColors(tokenFile({}, ['gold']))).toThrow('--color-gold is missing')
  })

  it('rejects anything but #rrggbb or a reference', () => {
    for (const value of ['#fff', 'oklch(0.7 0.1 80)', 'rgb(0 0 0)', 'var(--gold)']) {
      expect(() => parseThemeColors(tokenFile({ gold: value }))).toThrow('--color-gold must be')
    }
  })

  it('rejects a reference to a missing token and a circular reference', () => {
    expect(() => parseThemeColors(tokenFile({ focus: 'var(--color-nowhere)' }))).toThrow('--color-nowhere is missing')
    expect(() => parseThemeColors(tokenFile({ focus: 'var(--color-action)', action: 'var(--color-focus)' }))).toThrow(
      'refers to itself',
    )
  })

  it('rejects a token declared twice', () => {
    expect(() => parseThemeColors(`${tokenFile()}\n--color-gold: #ffffff;`)).toThrow('declared twice')
  })

  it('converts hex to the number Phaser expects', () => {
    expect(hexToNumber('#be123c')).toBe(0xbe123c)
  })
})

describe('tokens.css', () => {
  const colors = parseThemeColors(tokensCss)

  it('declares exactly the listed colour tokens', () => {
    expect([...colorDeclarations(tokensCss).keys()].sort()).toEqual([...THEME_COLOR_NAMES].sort())
  })

  it('keeps the approved palette', () => {
    expect([colors['navy-950'], colors.royal, colors.felt, colors.bronze, colors.gold, colors.cream]).toEqual([
      '#12162e',
      '#4d2b73',
      '#155448',
      '#75491f',
      '#e5b85c',
      '#fff0ce',
    ])
  })

  it('keeps the roulette colours of the wheel unchanged', () => {
    expect(hexToNumber(colors['pocket-red'])).toBe(WHEEL_COLORS.pocket.RED)
    expect(hexToNumber(colors['pocket-black'])).toBe(WHEEL_COLORS.pocket.BLACK)
    expect(hexToNumber(colors['pocket-green'])).toBe(WHEEL_COLORS.pocket.GREEN)
    expect(colors['pocket-numeral']).toBe(WHEEL_COLORS.numeral)
  })
})
