import { focusRing } from './focusRing'

/** At least 44 × 44 CSS px below `md`, where touch is likely (§10.1); desktop keeps the compact size. */
export const touchTarget = 'max-md:min-h-11 max-md:min-w-11'

/**
 * Shared button looks, for `<button>` and for links styled as buttons. Disabled covers both the
 * `disabled` attribute and `aria-disabled` (a control that stays focusable to explain why it is off).
 * A busy button is disabled by its form and says so in its label. Only colours, shadow and a 1 px press
 * move, with the token's short transition (reduced motion: instant).
 */
const shape =
  `inline-flex items-center justify-center gap-2 rounded-control font-semibold transition active:translate-y-px ${focusRing} ` +
  'disabled:cursor-not-allowed disabled:opacity-50 aria-disabled:cursor-not-allowed aria-disabled:opacity-50 aria-disabled:active:translate-y-0 aria-busy:cursor-progress'

// One size per string: two padding utilities on one element would not override each other reliably.
const regular = 'min-h-11 px-5 py-2.5 text-sm'
const compact = `px-3 py-1.5 text-sm ${touchTarget}`

const primary = 'gold-button bg-action text-action-ink shadow-gold hover:bg-action-hover'
const secondary = 'border border-line-accent/60 bg-surface-raised/60 text-ink hover:border-line-accent hover:bg-surface-overlay'
const ghost = 'text-ink-muted hover:bg-surface-overlay/70 hover:text-ink'

/** Gold, dark label: the one main action of a view. */
export const primaryButton = `${shape} ${regular} ${primary}`
/** Gold outline on a dark surface: other actions. */
export const secondaryButton = `${shape} ${regular} ${secondary}`
/** Text only (tertiary): low-emphasis actions and navigation. */
export const ghostButton = `${shape} ${regular} ${ghost}`

/** Smaller variants for toolbars and headers; still 44 px tall below `md`. */
export const compactPrimaryButton = `${shape} ${compact} ${primary}`
export const compactSecondaryButton = `${shape} ${compact} ${secondary}`
export const compactGhostButton = `${shape} ${compact} ${ghost}`
