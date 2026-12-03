import { describe, expect, it } from 'vitest'
import { AA_NON_TEXT, AA_TEXT, blend, contrastRatio, relativeLuminance } from './contrast'
import tokensCss from './tokens.css?raw'
import { parseThemeColors, type ThemeColorName } from './themeColors'

describe('contrastRatio (WCAG 2.x)', () => {
  it('matches the reference values', () => {
    expect(relativeLuminance('#000000')).toBe(0)
    expect(relativeLuminance('#ffffff')).toBe(1)
    expect(contrastRatio('#000000', '#ffffff')).toBe(21)
    expect(contrastRatio('#ffffff', '#000000')).toBe(21)
    expect(contrastRatio('#12162e', '#12162e')).toBe(1)
    // #767676 is the lightest grey with 4.5:1 on white; #777777 just misses it.
    expect(contrastRatio('#767676', '#ffffff')).toBeGreaterThanOrEqual(4.5)
    expect(contrastRatio('#777777', '#ffffff')).toBeLessThan(4.5)
  })

  it('blends a translucent colour over a surface', () => {
    expect(blend('#ffffff', '#000000', 0.5)).toBe('#808080')
    expect(blend('#e5b85c', '#12162e', 0)).toBe('#12162e')
    expect(blend('#e5b85c', '#12162e', 1)).toBe('#e5b85c')
  })
})

/**
 * Every foreground/background pairing the design allows (plan §3). A gradient is checked against both
 * of its ends. A failing pair means a token value must change, not this table's minimum.
 */
const PAIRS: readonly { fg: ThemeColorName; on: readonly ThemeColorName[]; min: number; use: string }[] = [
  { fg: 'ink', on: ['surface', 'surface-raised', 'surface-overlay', 'glow'], min: AA_TEXT, use: 'body text' },
  { fg: 'ink-muted', on: ['surface', 'surface-raised', 'surface-overlay', 'glow'], min: AA_TEXT, use: 'secondary text' },
  { fg: 'gold', on: ['surface', 'surface-raised', 'glow', 'royal', 'royal-900'], min: AA_TEXT, use: 'titles and labels' },
  {
    fg: 'ink',
    on: ['royal', 'royal-900', 'felt', 'felt-900', 'bronze', 'wine-900'],
    min: AA_TEXT,
    use: 'text on the game themes',
  },
  {
    fg: 'focus',
    on: ['surface', 'surface-raised', 'surface-overlay', 'glow', 'royal', 'royal-900', 'felt-900', 'wine-900'],
    min: AA_NON_TEXT,
    use: 'focus ring',
  },
  {
    fg: 'line-accent',
    on: ['surface', 'surface-raised', 'surface-overlay', 'royal-900', 'felt-900', 'wine-900'],
    min: AA_NON_TEXT,
    use: 'gold outline',
  },
  { fg: 'action-ink', on: ['action', 'action-hover'], min: AA_TEXT, use: 'primary button label, also on hover' },
  {
    fg: 'line-strong',
    on: ['surface', 'surface-raised', 'surface-overlay'],
    min: AA_NON_TEXT,
    use: 'form field border (identifies the field)',
  },
  { fg: 'pocket-numeral', on: ['pocket-red', 'pocket-black', 'pocket-green'], min: AA_TEXT, use: 'roulette numerals' },
]

describe('design token contrast', () => {
  const colors = parseThemeColors(tokensCss)

  for (const { fg, on, min, use } of PAIRS) {
    for (const bg of on) {
      it(`${fg} on ${bg} (${use}) is at least ${min}:1`, () => {
        expect(contrastRatio(colors[fg], colors[bg])).toBeGreaterThanOrEqual(min)
      })
    }
  }

  // Translucent states of the header and navigation (R3), on the surfaces they appear on.
  for (const base of ['surface', 'surface-raised'] as const) {
    it(`gold text on the selected tint (gold/15) over ${base} is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors.gold, blend(colors.gold, colors[base], 0.15))).toBeGreaterThanOrEqual(AA_TEXT)
    })
    it(`gold text on the hover tint (gold/10) over ${base} is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors.gold, blend(colors.gold, colors[base], 0.1))).toBeGreaterThanOrEqual(AA_TEXT)
    })
    it(`ink on the hover surface (surface-overlay/70) over ${base} is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors.ink, blend(colors['surface-overlay'], colors[base], 0.7))).toBeGreaterThanOrEqual(AA_TEXT)
    })
  }

  // Lobby game cards (R4): the roulette card's muted fact line and its gold "accent" Pill (gold/10),
  // against both ends of the roulette gradient. Preview Pills are opaque (`surface-overlay`).
  for (const end of ['royal', 'royal-900'] as const) {
    it(`ink-muted on the roulette card (${end}) is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors['ink-muted'], colors[end])).toBeGreaterThanOrEqual(AA_TEXT)
    })
    it(`gold text on the accent Pill (gold/10) over ${end} is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors.gold, blend(colors.gold, colors[end], 0.1))).toBeGreaterThanOrEqual(AA_TEXT)
    })
  }

  // Roulette table (R6e). The board is a felt gradient (felt → felt-900); the gaps between cells are
  // at least as wide as the focus outline and its offset, so the gold outline only ever touches felt.
  for (const felt of ['felt', 'felt-900'] as const) {
    it(`the gold focus outline on the table (${felt}) is at least ${AA_NON_TEXT}:1`, () => {
      expect(contrastRatio(colors.focus, colors[felt])).toBeGreaterThanOrEqual(AA_NON_TEXT)
    })
    it(`ink on an outside-bet cell (${felt}, and its hover tint gold/10) is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors.ink, colors[felt])).toBeGreaterThanOrEqual(AA_TEXT)
      expect(contrastRatio(colors.ink, blend(colors.gold, colors[felt], 0.1))).toBeGreaterThanOrEqual(AA_TEXT)
    })
    it(`the gold group names on the table (${felt}) are at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors.gold, colors[felt])).toBeGreaterThanOrEqual(AA_TEXT)
    })
  }

  it('gold alone is below 3:1 on the green pocket, so a focused cell also gets a dark inner ring', () => {
    expect(contrastRatio(colors.focus, colors['pocket-green'])).toBeLessThan(AA_NON_TEXT)
    expect(contrastRatio(colors['navy-950'], colors['pocket-green'])).toBeGreaterThanOrEqual(AA_NON_TEXT)
    expect(contrastRatio(colors.focus, colors['navy-950'])).toBeGreaterThanOrEqual(AA_NON_TEXT)
  })

  it('the amount placed on a cell (navy on gold) is at least 4.5:1', () => {
    expect(contrastRatio(colors['action-ink'], colors.gold)).toBeGreaterThanOrEqual(AA_TEXT)
  })

  // Chips: the numeral is the value, so it needs text contrast on its chip; the selected chip's gold
  // ring sits on the panel behind a gap of that panel.
  const CHIP_NUMERALS = [
    ['chip-1', 'action-ink'],
    ['chip-5', 'ink'],
    ['chip-10', 'ink'],
    ['chip-25', 'ink'],
    ['chip-100', 'action-ink'],
    ['chip-500', 'ink'],
  ] as const satisfies readonly (readonly [ThemeColorName, ThemeColorName])[]
  for (const [chip, numeral] of CHIP_NUMERALS) {
    it(`the numeral of ${chip} (${numeral}) is at least ${AA_TEXT}:1`, () => {
      expect(contrastRatio(colors[numeral], colors[chip])).toBeGreaterThanOrEqual(AA_TEXT)
    })
  }
  it(`the selected chip's gold ring on the panel (surface-raised) is at least ${AA_NON_TEXT}:1`, () => {
    expect(contrastRatio(colors.gold, colors['surface-raised'])).toBeGreaterThanOrEqual(AA_NON_TEXT)
  })

  it('gold is not a text colour on bronze (below AA), so text on the learn theme is cream', () => {
    expect(contrastRatio(colors.gold, colors.bronze)).toBeLessThan(AA_TEXT)
  })
})
