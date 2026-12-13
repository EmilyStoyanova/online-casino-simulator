import { useContext, useSyncExternalStore } from 'react'
import { PreferencesContext } from '../preferences/preferencesContext'

const QUERY = '(prefers-reduced-motion: reduce)'

function mediaQuery(): MediaQueryList | null {
  return typeof window.matchMedia === 'function' ? window.matchMedia(QUERY) : null
}

function subscribe(onChange: () => void): () => void {
  const query = mediaQuery()
  query?.addEventListener('change', onChange)
  return () => query?.removeEventListener('change', onChange)
}

/**
 * Whether motion is reduced: the in-app setting (`user_preferences`, W6-4) when it is `ON` or `OFF`,
 * otherwise the operating system's "reduce motion" preference, kept up to date while the page is open.
 */
export function usePrefersReducedMotion(): boolean {
  const { reducedMotion } = useContext(PreferencesContext)
  const system = useSyncExternalStore(
    subscribe,
    () => mediaQuery()?.matches ?? false,
    () => false,
  )
  return reducedMotion === 'SYSTEM' ? system : reducedMotion === 'ON'
}
