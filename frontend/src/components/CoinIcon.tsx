/**
 * An original virtual-coin mark: a gold disc, a thin inner rim and the diamond of the app's wordmark.
 * Decorative only (`aria-hidden`); the amount and the word "coins" carry the meaning. Colours come from
 * the design tokens through classes, so the SVG has no inline styles (CSP `style-src 'self'`).
 */
export function CoinIcon({ className = 'size-4' }: { className?: string }) {
  return (
    <svg viewBox="0 0 20 20" aria-hidden="true" focusable="false" className={`shrink-0 ${className}`}>
      <circle cx="10" cy="10" r="9" className="fill-gold" />
      <circle cx="10" cy="10" r="6.6" strokeWidth="1.2" className="fill-none stroke-action-ink/30" />
      <path d="M10 6.4 13.6 10 10 13.6 6.4 10Z" className="fill-gold-soft stroke-action-ink/40" strokeWidth="0.8" />
    </svg>
  )
}
