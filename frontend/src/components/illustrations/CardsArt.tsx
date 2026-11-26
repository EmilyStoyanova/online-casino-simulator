import { useSvgIds } from './svgIds'

const HEART = 'M10 18C-4 9 1-1 10 5 19-1 24 9 10 18Z'
const SPADE = 'M10 1C24 11 19 19 11 14L13 20H7L9 14C1 19-4 11 10 1Z'

/** Two original playing cards, a spade behind a heart, with a soft shadow below (decorative). */
export function CardsArt({ className = '' }: { className?: string }) {
  const ids = useSvgIds('face', 'edge')
  return (
    <svg viewBox="0 0 116 124" aria-hidden="true" focusable="false" className={className}>
      <defs>
        <linearGradient id={ids.face.id} x1="0" y1="0" x2="0.6" y2="1">
          <stop offset="0" className="[stop-color:var(--color-cream)]" />
          <stop offset="1" className="[stop-color:var(--color-gold-soft)] [stop-opacity:0.85]" />
        </linearGradient>
        <linearGradient id={ids.edge.id} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" className="[stop-color:var(--color-gold-soft)]" />
          <stop offset="1" className="[stop-color:var(--color-bronze)]" />
        </linearGradient>
      </defs>
      <ellipse cx="58" cy="117" rx="38" ry="5" className="fill-navy-950/45" />
      <g transform="rotate(-12 44 64)">
        <rect x="21" y="30" width="44" height="64" rx="7" className="fill-cream" />
        <rect x="21" y="30" width="44" height="64" rx="7" fill={ids.face.url} stroke={ids.edge.url} strokeWidth="2" />
        <path d={SPADE} transform="translate(33 50) scale(1.1)" className="fill-navy-950" />
      </g>
      <g transform="rotate(10 76 62)">
        <rect x="50" y="26" width="46" height="66" rx="7" className="fill-cream" />
        <rect x="50" y="26" width="46" height="66" rx="7" fill={ids.face.url} stroke={ids.edge.url} strokeWidth="2" />
        <path d={HEART} transform="translate(62 46) scale(1.2)" className="fill-pocket-red" />
      </g>
    </svg>
  )
}
