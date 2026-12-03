import { useSvgIds } from './svgIds'

const SPARKLE = 'M0-11C1-3 3-1 11 0 3 1 1 3 0 11-1 3-3 1-11 0-3-1-1-3 0-11Z'

/** An original lesson screen with a play symbol and a small spark, with a soft shadow (decorative, static). */
export function LearnArt({ className = '' }: { className?: string }) {
  const ids = useSvgIds('frame', 'screen')
  return (
    <svg viewBox="0 0 116 124" aria-hidden="true" focusable="false" className={className}>
      <defs>
        <linearGradient id={ids.frame.id} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" className="[stop-color:var(--color-gold-soft)]" />
          <stop offset="0.55" className="[stop-color:var(--color-gold)]" />
          <stop offset="1" className="[stop-color:var(--color-bronze)]" />
        </linearGradient>
        <radialGradient id={ids.screen.id} cx="0.5" cy="0.4" r="0.75">
          <stop offset="0" className="[stop-color:var(--color-royal-900)]" />
          <stop offset="1" className="[stop-color:var(--color-navy-950)]" />
        </radialGradient>
      </defs>
      <ellipse cx="58" cy="117" rx="40" ry="5" className="fill-navy-950/45" />
      <rect x="14" y="30" width="88" height="64" rx="12" fill={ids.frame.url} />
      <rect x="21" y="37" width="74" height="50" rx="7" fill={ids.screen.url} />
      <path d="M51 50 69 62 51 74Z" className="fill-cream" />
      <path d={SPARKLE} transform="translate(98 26)" className="fill-gold-soft" />
    </svg>
  )
}
