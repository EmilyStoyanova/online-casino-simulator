/*
 * The `[transition-property:…]` part lets everything Tailwind's `transition` covers keep animating
 * except the outline, so the focus ring appears at once instead of fading in. Written out in full:
 * Tailwind only generates classes it finds literally in the source.
 */

/**
 * The keyboard focus indicator of every interactive element: a 2 px gold outline with a 2 px gap,
 * shown immediately. Gold has at least 3:1 against every surface it can appear on
 * (`theme/contrast.test.ts`). For elements focused by code (`tabIndex={-1}` targets), use
 * {@link programmaticFocusRing}.
 */
export const focusRing =
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus ' +
  'focus-visible:[transition-property:color,background-color,border-color,box-shadow,opacity,transform,translate]'

/** The same indicator for elements that receive focus from code, where `:focus-visible` may not apply. */
export const programmaticFocusRing =
  'focus:outline-2 focus:outline-offset-2 focus:outline-focus ' +
  'focus:[transition-property:color,background-color,border-color,box-shadow,opacity,transform,translate]'
