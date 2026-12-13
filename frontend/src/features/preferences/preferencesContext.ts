import { createContext } from 'react'
import type { ReducedMotion } from '../../types/preferences'

export interface PreferencesContextValue {
  /** The signed-in user's setting; `SYSTEM` for visitors and until the preferences are loaded. */
  reducedMotion: ReducedMotion
  /** Stores a new setting on the server and applies it; rejects with the `ApiError`, the setting unchanged. */
  setReducedMotion: (value: ReducedMotion) => Promise<void>
}

/** Without a provider (isolated component tests) the operating system decides. */
export const PreferencesContext = createContext<PreferencesContextValue>({
  reducedMotion: 'SYSTEM',
  setReducedMotion: () => Promise.resolve(),
})
