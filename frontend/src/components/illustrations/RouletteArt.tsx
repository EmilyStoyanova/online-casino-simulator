import { useSvgIds } from './svgIds'

const CENTRE = 58
const SEGMENTS = 18
const OUTER = 45
const INNER = 30

const point = (radius: number, angle: number) =>
  `${(CENTRE + radius * Math.cos(angle)).toFixed(2)} ${(CENTRE + radius * Math.sin(angle)).toFixed(2)}`

/** The pockets as ring segments, computed once: the first is green, the rest alternate red and black. */
const pockets = Array.from({ length: SEGMENTS }, (_, i) => {
  const start = (i * 2 * Math.PI) / SEGMENTS - Math.PI / 2
  const end = start + (2 * Math.PI) / SEGMENTS
  const d = `M${point(OUTER, start)} A${OUTER} ${OUTER} 0 0 1 ${point(OUTER, end)} L${point(INNER, end)} A${INNER} ${INNER} 0 0 0 ${point(INNER, start)}Z`
  const tone = i === 0 ? 'fill-pocket-green' : i % 2 === 1 ? 'fill-pocket-red' : 'fill-pocket-black'
  return { d, tone }
})

/**
 * An original, stylised roulette wheel (decorative): a metallic rim, the pocket ring, a deep bowl and a
 * polished hub, with a soft shadow below. Colours from the design tokens.
 */
export function RouletteArt({ className = '' }: { className?: string }) {
  const ids = useSvgIds('rim', 'bowl', 'hub', 'sheen')
  return (
    <svg viewBox="0 0 116 124" aria-hidden="true" focusable="false" className={className}>
      <defs>
        <linearGradient id={ids.rim.id} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" className="[stop-color:var(--color-gold-soft)]" />
          <stop offset="0.5" className="[stop-color:var(--color-gold)]" />
          <stop offset="1" className="[stop-color:var(--color-bronze)]" />
        </linearGradient>
        <radialGradient id={ids.bowl.id} cx="0.4" cy="0.35" r="0.7">
          <stop offset="0" className="[stop-color:var(--color-royal)]" />
          <stop offset="1" className="[stop-color:var(--color-royal-900)]" />
        </radialGradient>
        <radialGradient id={ids.hub.id} cx="0.35" cy="0.3" r="0.8">
          <stop offset="0" className="[stop-color:var(--color-cream)]" />
          <stop offset="0.45" className="[stop-color:var(--color-gold-soft)]" />
          <stop offset="1" className="[stop-color:var(--color-bronze)]" />
        </radialGradient>
        <linearGradient id={ids.sheen.id} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" className="[stop-color:var(--color-cream)] [stop-opacity:0.35]" />
          <stop offset="0.6" className="[stop-color:var(--color-cream)] [stop-opacity:0]" />
        </linearGradient>
      </defs>
      <ellipse cx={CENTRE} cy="117" rx="40" ry="5" className="fill-navy-950/45" />
      <circle cx={CENTRE} cy={CENTRE} r="54" fill={ids.rim.url} />
      <circle cx={CENTRE} cy={CENTRE} r="49" className="fill-bronze" />
      {pockets.map(({ d, tone }) => (
        <path key={d} d={d} className={`${tone} stroke-gold/60`} strokeWidth="0.8" />
      ))}
      <circle cx={CENTRE} cy={CENTRE} r={INNER} fill={ids.bowl.url} className="stroke-gold" strokeWidth="1.5" />
      <circle cx={CENTRE} cy={CENTRE} r="13" fill={ids.hub.url} />
      <circle cx={CENTRE} cy={CENTRE} r="4" className="fill-gold-soft stroke-bronze" strokeWidth="1" />
      <path d={`M${CENTRE - 46} ${CENTRE - 6}A47 47 0 0 1 ${CENTRE + 46} ${CENTRE - 6}A60 60 0 0 0 ${CENTRE - 46} ${CENTRE - 6}Z`} fill={ids.sheen.url} />
    </svg>
  )
}
