/**
 * The colour tokens of `tokens.css`, read from the file itself (ADR-0007): the CSS is the only place
 * where a value is written. Used by the contrast tests and, from R6, by Phaser, which cannot read CSS
 * variables. Importing this module adds the raw text of `tokens.css` (< 3 KB) to the chunk that
 * imports it.
 */

/** Every colour token of `tokens.css`, without the `--color-` prefix. A test checks the list both ways. */
export const THEME_COLOR_NAMES = [
  'navy-950',
  'royal',
  'felt',
  'bronze',
  'gold',
  'cream',
  'navy-900',
  'navy-800',
  'navy-700',
  'royal-900',
  'felt-900',
  'wine-900',
  'glow',
  'lavender',
  'gold-soft',
  'slate-line',
  'surface',
  'surface-raised',
  'surface-overlay',
  'ink',
  'ink-muted',
  'line',
  'line-strong',
  'line-accent',
  'focus',
  'action',
  'action-hover',
  'action-ink',
  'pocket-red',
  'pocket-black',
  'pocket-green',
  'pocket-numeral',
  'chip-1',
  'chip-5',
  'chip-10',
  'chip-25',
  'chip-100',
  'chip-500',
] as const

export type ThemeColorName = (typeof THEME_COLOR_NAMES)[number]

/** A colour as `#rrggbb` (lower case). */
export type HexColor = `#${string}`

const HEX = /^#[0-9a-f]{6}$/
const REFERENCE = /^var\(--color-([a-z0-9-]+)\)$/
const DECLARATION = /--color-([a-z0-9-]+)\s*:\s*([^;]+);/g

/** The raw `--color-*` declarations of a stylesheet (comments removed), by name. */
export function colorDeclarations(css: string): Map<string, string> {
  const withoutComments = css.replace(/\/\*[\s\S]*?\*\//g, '')
  const declarations = new Map<string, string>()
  for (const match of withoutComments.matchAll(DECLARATION)) {
    const name = match[1] ?? ''
    if (declarations.has(name)) throw new Error(`Colour token --color-${name} is declared twice`)
    declarations.set(name, (match[2] ?? '').trim().toLowerCase())
  }
  return declarations
}

/**
 * Every token of {@link THEME_COLOR_NAMES} as a hex colour, with `var(--color-…)` references resolved.
 * Throws when a token is missing, is not a 6-digit hex value or a reference, or refers in a circle.
 */
export function parseThemeColors(css: string): Record<ThemeColorName, HexColor> {
  const declarations = colorDeclarations(css)

  const resolve = (name: string, seen: readonly string[]): HexColor => {
    const value = declarations.get(name)
    if (value === undefined) throw new Error(`Colour token --color-${name} is missing`)
    if (HEX.test(value)) return value as HexColor
    const target = REFERENCE.exec(value)?.[1]
    if (target === undefined) throw new Error(`Colour token --color-${name} must be #rrggbb or var(--color-…), not "${value}"`)
    if (seen.includes(target)) throw new Error(`Colour token --color-${name} refers to itself`)
    return resolve(target, [...seen, target])
  }

  return Object.fromEntries(THEME_COLOR_NAMES.map((name) => [name, resolve(name, [name])])) as Record<
    ThemeColorName,
    HexColor
  >
}

/** `#rrggbb` as the number Phaser expects (`0xrrggbb`). */
export function hexToNumber(hex: HexColor): number {
  return Number.parseInt(hex.slice(1), 16)
}
