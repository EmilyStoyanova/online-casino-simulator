/**
 * The keyboard focus indicator of every interactive element: a 2 px gold outline with a 2 px gap.
 * Gold has at least 3:1 against every surface it can appear on (`theme/contrast.test.ts`).
 * For elements focused by code (`tabIndex={-1}` targets), use {@link programmaticFocusRing}.
 */
export const focusRing = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus'

/** The same indicator for elements that receive focus from code, where `:focus-visible` may not apply. */
export const programmaticFocusRing = 'focus:outline-2 focus:outline-offset-2 focus:outline-focus'
