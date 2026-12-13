import type { UpdateProfileRequest, UserProfile } from '../types/user'
import { apiGet, apiPatch, apiPost, type RequestOptions } from './apiClient'

const CURRENT_USER_PATH = '/api/v1/users/me'

/**
 * The profile of the signed-in user (`Users` tag of `openapi.yaml`). The server identifies the user
 * by the `HttpOnly` session cookie; `401` means that there is no valid session.
 */
export function getCurrentUser(options: RequestOptions = {}): Promise<UserProfile> {
  return apiGet<UserProfile>(CURRENT_USER_PATH, options)
}

/**
 * Changes the display name and/or the interests of the signed-in user and returns the saved profile.
 * Needs the CSRF token like every unsafe request. `409 CONCURRENT_MODIFICATION` when another change of
 * the same profile overlapped.
 */
export function updateCurrentUser(request: UpdateProfileRequest, options: RequestOptions = {}): Promise<UserProfile> {
  return apiPatch<UserProfile>(CURRENT_USER_PATH, request, options)
}

/**
 * Accepts the current Terms of Use and acknowledges the current Privacy Policy (two separate, explicit
 * confirmations made in the form) and returns the profile with `legalAcceptanceRequired: false`.
 */
export function acceptLegalDocuments(options: RequestOptions = {}): Promise<UserProfile> {
  return apiPost<UserProfile>(`${CURRENT_USER_PATH}/legal-acceptance`, { termsAccepted: true, privacyAcknowledged: true }, options)
}

/**
 * Deletes the signed-in player's account with the current password (`204`). The server ends every session
 * of the user; `401 INVALID_CREDENTIALS` for a wrong password.
 */
export function deleteCurrentUser(password: string, options: RequestOptions = {}): Promise<void> {
  return apiPost<void>(`${CURRENT_USER_PATH}/deletion`, { password, confirmed: true }, options)
}
