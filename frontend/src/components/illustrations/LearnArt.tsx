const SPARKLE = 'M0-11C1-3 3-1 11 0 3 1 1 3 0 11-1 3-3 1-11 0-3-1-1-3 0-11Z'

/** An original lesson screen with a play symbol and a small spark (decorative, static). */
export function LearnArt({ className = '' }: { className?: string }) {
  return (
    <svg viewBox="0 0 120 120" aria-hidden="true" focusable="false" className={className}>
      <rect x="16" y="30" width="86" height="62" rx="12" className="fill-gold" />
      <rect x="23" y="37" width="72" height="48" rx="7" className="fill-navy-900" />
      <path d="M52 49 70 61 52 73Z" className="fill-cream" />
      <path d={SPARKLE} transform="translate(100 26)" className="fill-gold-soft" />
    </svg>
  )
}
