import type { ChipValue } from './betSlipReducer'

/** The chip's colour (design tokens); its numeral is always shown as well, so value never depends on colour. */
const chipFill: Record<ChipValue, string> = {
  1: 'fill-chip-1',
  5: 'fill-chip-5',
  10: 'fill-chip-10',
  25: 'fill-chip-25',
  100: 'fill-chip-100',
  500: 'fill-chip-500',
}

/** Light chips get dark edge marks and a dark numeral, dark chips light ones (`theme/contrast.test.ts`). */
const LIGHT_CHIPS: ReadonlySet<ChipValue> = new Set([1, 100])

// Eight edge marks on a ring of radius 20: circumference 125.66, so each mark and gap is 15.71 long.
const EDGE_RADIUS = 20
const EDGE_DASH = '7 8.71'

/**
 * An original, flat casino chip that fills its (relative, square) parent: a coloured disc, eight edge
 * marks, a fine inner ring, an outline and the numeral as text on top. Decorative (`aria-hidden`): the
 * control that shows it names the value. Colours are token classes, so nothing needs an inline style
 * (CSP `style-src 'self'`).
 */
export function ChipGraphic({ value }: { value: ChipValue }) {
  const light = LIGHT_CHIPS.has(value)
  const marks = light ? 'stroke-navy-950/45' : 'stroke-cream/75'
  const inner = light ? 'stroke-navy-950/30' : 'stroke-cream/40'
  const numeral = light ? 'text-action-ink' : 'text-ink'
  return (
    <>
      <svg viewBox="0 0 48 48" aria-hidden="true" focusable="false" className="absolute inset-0 size-full">
        <circle cx="24" cy="24" r="23" className={chipFill[value]} />
        <circle
          cx="24"
          cy="24"
          r={EDGE_RADIUS}
          fill="none"
          strokeWidth="5"
          strokeDasharray={EDGE_DASH}
          transform="rotate(-11.25 24 24)"
          className={marks}
        />
        <circle cx="24" cy="24" r="15" fill="none" strokeWidth="1" strokeDasharray="2 2" className={inner} />
        <circle cx="24" cy="24" r="23.25" fill="none" strokeWidth="1.5" className="stroke-navy-950/50" />
      </svg>
      <span aria-hidden="true" className={`relative text-[13px] font-extrabold tabular-nums sm:text-sm ${numeral}`}>
        {value}
      </span>
    </>
  )
}
