import type { ReactNode } from 'react'
import { statusTones, type StatusTone } from './statusTones'

const tones = {
  neutral: 'ring-line bg-surface-overlay text-ink-muted',
  accent: 'ring-line-accent/40 bg-gold/10 text-gold',
  ...statusTones,
} as const

export type PillTone = 'neutral' | 'accent' | StatusTone

/**
 * A small rounded label (a status, a progress note, a badge). Text only, never interactive; the words
 * carry the meaning, the colour only supports it.
 */
export function Pill({ tone = 'neutral', className = '', children }: { tone?: PillTone; className?: string; children: ReactNode }) {
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${tones[tone]} ${className}`}>
      {children}
    </span>
  )
}
