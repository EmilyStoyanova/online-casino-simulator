import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { getPreferences, updatePreferences } from '../../services/preferencesApi'
import { DEFAULT_PREFERENCES, type ReducedMotion, type UserPreferences } from '../../types/preferences'
import { useAuth } from '../auth/useAuth'
import { PreferencesContext, type PreferencesContextValue } from './preferencesContext'

/** `ON` / `OFF` on `<html data-reduced-motion>`, which `index.css` uses; none for `SYSTEM` (the media query decides). */
function applyToDocument(value: ReducedMotion): void {
  const root = document.documentElement
  if (value === 'SYSTEM') delete root.dataset.reducedMotion
  else root.dataset.reducedMotion = value.toLowerCase()
}

/**
 * The signed-in user's preferences (W6-4, W6-5): loaded once per signed-in user, the defaults for visitors and
 * after sign-out. A failed load keeps the defaults (the operating system's motion setting, no sound).
 */
export function PreferencesProvider({ children }: { children: ReactNode }) {
  const { state } = useAuth()
  const userId = state.status === 'authenticated' ? state.user.id : null
  const [loaded, setLoaded] = useState<{ userId: string; preferences: UserPreferences } | null>(null)
  const preferences = loaded !== null && loaded.userId === userId ? loaded.preferences : DEFAULT_PREFERENCES

  useEffect(() => {
    if (userId === null) return undefined
    const controller = new AbortController()
    getPreferences({ signal: controller.signal })
      .then((stored) => setLoaded({ userId, preferences: stored }))
      .catch(() => undefined)
    return () => controller.abort()
  }, [userId])

  useEffect(() => applyToDocument(preferences.reducedMotion), [preferences.reducedMotion])

  const save = useCallback(
    async (changes: Partial<UserPreferences>) => {
      if (userId === null) return
      const stored = await updatePreferences({ ...preferences, ...changes })
      setLoaded({ userId, preferences: stored })
    },
    [userId, preferences],
  )

  const value = useMemo<PreferencesContextValue>(() => ({ ...preferences, save }), [preferences, save])
  return <PreferencesContext value={value}>{children}</PreferencesContext>
}
