import type { ReactNode } from 'react'
import { statusTones } from '../statusTones'

const tones = {
  error: statusTones.danger,
  info: statusTones.info,
  success: statusTones.success,
} as const

/** A message above a form. Errors are announced immediately (`role="alert"`), others politely. */
export function FormAlert({ tone, children }: { tone: keyof typeof tones; children: ReactNode }) {
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={`rounded-control border px-3.5 py-3 text-sm leading-relaxed ${tones[tone]}`}
    >
      {children}
    </div>
  )
}
