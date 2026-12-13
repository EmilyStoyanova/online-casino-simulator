import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { getPreferences, updatePreferences } from '../../services/preferencesApi'
import type { ReducedMotion } from '../../types/preferences'
import { useAuth } from '../auth/useAuth'
import { PreferencesContext, type PreferencesContextValue } from './preferencesContext'

/** `ON` / `OFF` on `<html data-reduced-motion>`, which `index.css` uses; none for `SYSTEM` (the media query decides). */
function applyToDocument(value: ReducedMotion): void {
  const root = document.documentElement
  if (value === 'SYSTEM') delete root.dataset.reducedMotion
  else root.dataset.reducedMotion = value.toLowerCase()
}

/**
 * The signed-in user's preferences (W6-4): loaded once per signed-in user, `SYSTEM` for visitors and after
 * sign-out. A failed load keeps `SYSTEM`, so the operating system's setting still applies.
 */
export function PreferencesProvider({ children }: { children: ReactNode }) {
  const { state } = useAuth()
  const userId = state.status === 'authenticated' ? state.user.id : null
  const [loaded, setLoaded] = useState<{ userId: string; reducedMotion: ReducedMotion } | null>(null)
  const reducedMotion = loaded !== null && loaded.userId === userId ? loaded.reducedMotion : 'SYSTEM'

  useEffect(() => {
    if (userId === null) return undefined
    const controller = new AbortController()
    getPreferences({ signal: controller.signal })
      .then((preferences) => setLoaded({ userId, reducedMotion: preferences.reducedMotion }))
      .catch(() => undefined)
    return () => controller.abort()
  }, [userId])

  useEffect(() => applyToDocument(reducedMotion), [reducedMotion])

  const setReducedMotion = useCallback(
    async (value: ReducedMotion) => {
      if (userId === null) return
      const stored = await updatePreferences({ reducedMotion: value })
      setLoaded({ userId, reducedMotion: stored.reducedMotion })
    },
    [userId],
  )

  const value = useMemo<PreferencesContextValue>(() => ({ reducedMotion, setReducedMotion }), [reducedMotion, setReducedMotion])
  return <PreferencesContext value={value}>{children}</PreferencesContext>
}
