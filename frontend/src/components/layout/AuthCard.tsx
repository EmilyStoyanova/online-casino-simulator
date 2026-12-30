import type { ReactNode } from 'react'
import { card } from '../cardStyles'

/** Centred card for the sign-in and registration pages. */
export function AuthCard({
  title,
  description,
  children,
  footer,
}: {
  title: string
  description: ReactNode
  children: ReactNode
  footer: ReactNode
}) {
  return (
    <div className="flex flex-1 items-start justify-center sm:items-center">
      <section aria-labelledby="auth-heading" className={`${card} accent-panel max-w-md sm:p-8`}>
        <div className="mb-6 space-y-2">
          <h1 id="auth-heading" className="text-3xl font-bold tracking-tight text-gold">
            {title}
          </h1>
          <div className="text-sm leading-relaxed text-ink-muted">{description}</div>
        </div>
        {children}
        <div className="mt-6 border-t border-line pt-5 text-center text-sm text-ink-muted">{footer}</div>
      </section>
    </div>
  )
}
