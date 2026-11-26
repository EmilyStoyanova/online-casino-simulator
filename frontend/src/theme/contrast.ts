import type { HexColor } from './themeColors'

/** One sRGB channel (0–255) as linear light, per WCAG 2.x. */
function linear(channel: number): number {
  const c = channel / 255
  return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
}

/** The WCAG 2.x relative luminance of `#rrggbb` (0 for black, 1 for white). */
export function relativeLuminance(hex: HexColor): number {
  const value = Number.parseInt(hex.slice(1), 16)
  const r = linear((value >> 16) & 0xff)
  const g = linear((value >> 8) & 0xff)
  const b = linear(value & 0xff)
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** The WCAG 2.x contrast ratio of two colours, from 1 (same) to 21 (black on white). */
export function contrastRatio(a: HexColor, b: HexColor): number {
  const la = relativeLuminance(a)
  const lb = relativeLuminance(b)
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05)
}

/**
 * `fg` at `alpha` (0–1) over an opaque `bg`, as a solid colour: what a translucent tint such as
 * `bg-gold/15` looks like on that surface. Mixed in sRGB; Tailwind mixes in oklab, which differs by a
 * few units per channel, far less than the margins the tests require.
 */
export function blend(fg: HexColor, bg: HexColor, alpha: number): HexColor {
  const f = Number.parseInt(fg.slice(1), 16)
  const b = Number.parseInt(bg.slice(1), 16)
  const channel = (shift: number) =>
    Math.round(((f >> shift) & 0xff) * alpha + ((b >> shift) & 0xff) * (1 - alpha))
      .toString(16)
      .padStart(2, '0')
  return `#${channel(16)}${channel(8)}${channel(0)}`
}

/** WCAG 2.2 AA minimums: normal text; large text, borders, focus indicators and other UI parts. */
export const AA_TEXT = 4.5
export const AA_NON_TEXT = 3
