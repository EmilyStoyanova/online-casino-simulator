import type { ReactNode } from 'react'

/** The page title (the page's only `h1`, gold) and a short description below it; centred for the lobby. */
export function PageHeader({ title, children, centered = false }: { title: ReactNode; children?: ReactNode; centered?: boolean }) {
  return (
    <div className={centered ? 'mx-auto max-w-2xl space-y-2 text-center' : 'space-y-2'}>
      <h1 className="text-3xl sm:text-4xl font-bold text-balance break-words tracking-tight text-gold">{title}</h1>
      {children && <p className="max-w-3xl text-sm leading-relaxed text-ink-muted">{children}</p>}
    </div>
  )
}
