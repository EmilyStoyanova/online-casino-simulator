const CENTRE = 60
const SEGMENTS = 18
const OUTER = 47
const INNER = 31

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

/** An original, stylised roulette wheel (decorative). Colours from the design tokens. */
export function RouletteArt({ className = '' }: { className?: string }) {
  return (
    <svg viewBox="0 0 120 120" aria-hidden="true" focusable="false" className={className}>
      <circle cx={CENTRE} cy={CENTRE} r="56" className="fill-gold" />
      <circle cx={CENTRE} cy={CENTRE} r="51" className="fill-bronze" />
      {pockets.map(({ d, tone }) => (
        <path key={d} d={d} className={`${tone} stroke-gold/60`} strokeWidth="0.8" />
      ))}
      <circle cx={CENTRE} cy={CENTRE} r={INNER} className="fill-royal-900 stroke-gold" strokeWidth="1.5" />
      <circle cx={CENTRE} cy={CENTRE} r="13" className="fill-gold" />
      <circle cx={CENTRE} cy={CENTRE} r="6" className="fill-gold-soft stroke-bronze" strokeWidth="1" />
    </svg>
  )
}
