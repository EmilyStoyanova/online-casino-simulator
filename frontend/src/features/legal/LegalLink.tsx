import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { textLink } from '../../components/linkStyles'

/** A link to a legal document that opens in a new tab, so a half-filled form keeps its values. */
export function LegalLink({ to, children }: { to: '/terms' | '/privacy'; children: ReactNode }) {
  return (
    <Link to={to} target="_blank" rel="noopener" className={textLink}>
      {children}
    </Link>
  )
}
