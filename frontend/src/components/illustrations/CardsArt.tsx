const HEART = 'M10 18C-4 9 1-1 10 5 19-1 24 9 10 18Z'
const SPADE = 'M10 1C24 11 19 19 11 14L13 20H7L9 14C1 19-4 11 10 1Z'

/** Two original playing cards, a spade behind a heart (decorative). Colours from the design tokens. */
export function CardsArt({ className = '' }: { className?: string }) {
  return (
    <svg viewBox="0 0 120 120" aria-hidden="true" focusable="false" className={className}>
      <g transform="rotate(-12 44 64)">
        <rect x="22" y="30" width="44" height="64" rx="7" className="fill-cream stroke-gold" strokeWidth="2" />
        <path d={SPADE} transform="translate(34 50) scale(1.1)" className="fill-navy-950" />
      </g>
      <g transform="rotate(10 76 62)">
        <rect x="52" y="26" width="46" height="66" rx="7" className="fill-cream stroke-gold" strokeWidth="2" />
        <path d={HEART} transform="translate(64 46) scale(1.2)" className="fill-pocket-red" />
      </g>
    </svg>
  )
}
