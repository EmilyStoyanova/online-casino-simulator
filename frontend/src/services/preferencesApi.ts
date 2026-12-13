import type { UserPreferences } from '../types/preferences'
import { apiGet, apiPut, type RequestOptions } from './apiClient'

const PREFERENCES_PATH = '/api/v1/users/me/preferences'

/** The signed-in user's preferences; the defaults if they were never changed. */
export function getPreferences(options: RequestOptions = {}): Promise<UserPreferences> {
  return apiGet<UserPreferences>(PREFERENCES_PATH, options)
}

/** Replaces the signed-in user's preferences (CSRF header) and returns them as stored. */
export function updatePreferences(preferences: UserPreferences, options: RequestOptions = {}): Promise<UserPreferences> {
  return apiPut<UserPreferences>(PREFERENCES_PATH, preferences, options)
}
