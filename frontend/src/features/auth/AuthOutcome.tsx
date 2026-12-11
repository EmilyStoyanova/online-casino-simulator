import { useEffect, useRef, type ReactNode } from 'react'
import { statusTones } from '../../components/statusTones'

/**
 * The result of an emailed-link step that replaces its form (success, invalid or used link). Focus moves
 * to the heading, because the button that had it is gone, and screen readers announce the new state.
 */
export function AuthOutcome({
  tone,
  title,
  children,
  action,
}: {
  tone: 'success' | 'info' | 'danger'
  title: string
  children: ReactNode
  action?: ReactNode
}) {
  const headingRef = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    headingRef.current?.focus()
  }, [])

  return (
    <section
      aria-labelledby="auth-outcome-heading"
      className={`space-y-4 rounded-control border px-4 py-4 text-sm leading-relaxed ${statusTones[tone]}`}
    >
      <h2 id="auth-outcome-heading" ref={headingRef} tabIndex={-1} className="text-base font-semibold outline-none">
        {title}
      </h2>
      <div>{children}</div>
      {action}
    </section>
  )
}

/**
 * Shown instead of the form while an emailed link is checked when its page opens: the same quiet line
 * as the page loading state, announced politely.
 */
export function LinkChecking({ label }: { label: string }) {
  return (
    <p role="status" className="flex items-center gap-2 text-sm text-ink-muted">
      <span aria-hidden="true" className="size-2 animate-pulse rounded-full bg-gold/70" />
      {label}
    </p>
  )
}
