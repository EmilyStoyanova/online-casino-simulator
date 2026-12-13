import type { ReactNode } from 'react'
import { useLocation } from 'react-router'
import { useAuth } from '../auth/useAuth'
import { LegalAcceptancePage } from './LegalAcceptancePage'

/** The legal documents stay readable while an acceptance is pending. */
const ALWAYS_OPEN = new Set(['/terms', '/privacy'])

/**
 * While a signed-in player still has to accept the current Terms of Use and acknowledge the current Privacy
 * Policy (`legalAcceptanceRequired`), every page except the legal documents shows the acceptance page
 * instead. The server enforces the same rule (`403 LEGAL_ACCEPTANCE_REQUIRED`); this only spares the player
 * pages that would fail.
 */
export function LegalGate({ children }: { children: ReactNode }) {
  const { state } = useAuth()
  const { pathname } = useLocation()
  if (state.status === 'authenticated' && state.user.legalAcceptanceRequired && !ALWAYS_OPEN.has(pathname.replace(/\/+$/, ''))) {
    return <LegalAcceptancePage />
  }
  return <>{children}</>
}
