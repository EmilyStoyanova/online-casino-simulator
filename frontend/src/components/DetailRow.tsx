import type { ReactNode } from 'react'

/** One label/value pair of a `<dl>`. */
export function DetailRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-4 py-2">
      <dt className="text-sm text-ink-muted">{label}</dt>
      <dd className="min-w-0 text-right text-sm font-medium [overflow-wrap:anywhere] text-ink">{children}</dd>
    </div>
  )
}
