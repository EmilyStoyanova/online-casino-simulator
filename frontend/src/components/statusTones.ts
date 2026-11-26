/**
 * Status colours, kept from the existing interface: success emerald, warning amber, danger rose, info
 * sky (Tailwind hues, not design tokens, so that their meaning stays recognisable). Each string serves
 * a bordered box (`border`, `FormAlert`) and a ringed pill (`ring-1`, `Pill`); the unused colour class
 * has no effect.
 */
export const statusTones = {
  success: 'border-emerald-500/40 ring-emerald-500/40 bg-emerald-500/10 text-emerald-200',
  warning: 'border-amber-400/40 ring-amber-400/40 bg-amber-400/10 text-amber-200',
  danger: 'border-rose-500/40 ring-rose-500/40 bg-rose-500/10 text-rose-200',
  info: 'border-sky-500/40 ring-sky-500/40 bg-sky-500/10 text-sky-200',
} as const

export type StatusTone = keyof typeof statusTones
