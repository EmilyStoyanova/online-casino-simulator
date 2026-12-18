import { createContext } from 'react'
import { DEFAULT_PREFERENCES, type UserPreferences } from '../../types/preferences'

export interface PreferencesContextValue extends UserPreferences {
  /**
   * Stores the preferences with these changes on the server (the API replaces all of them) and applies them;
   * rejects with the `ApiError`, the preferences unchanged.
   */
  save: (changes: Partial<UserPreferences>) => Promise<void>
}

/** Without a provider (isolated component tests): the defaults, so the operating system decides and no sound plays. */
export const PreferencesContext = createContext<PreferencesContextValue>({
  ...DEFAULT_PREFERENCES,
  save: () => Promise.resolve(),
})
