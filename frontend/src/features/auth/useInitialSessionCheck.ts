import { useState } from 'react'
import { useAuth } from './useAuth'

/**
 * Whether the session is being checked for the first time since the component mounted: on a page load,
 * before the server has answered `GET /api/v1/users/me` once. A later check ("Try again" after a failed
 * check) is not the first: the page the user already sees stays, with its own checking message, so the
 * focus and the content do not disappear. Nothing is stored outside the component (AC-W5-10.4 / A2).
 */
export function useInitialSessionCheck(): boolean {
  const { state } = useAuth()
  const checking = state.status === 'checking'
  const [settled, setSettled] = useState(!checking)
  // Derived from an earlier render (React's documented pattern): set once, the first time it is known.
  if (!settled && !checking) setSettled(true)
  return checking && !settled
}
