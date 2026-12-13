import { createContext } from 'react'
import type { LoginRequest } from '../../types/auth'
import type { UpdateProfileRequest, UserProfile } from '../../types/user'

/**
 * What the SPA knows about the session. Kept in memory only, never in browser storage; the session
 * itself is the `HttpOnly` cookie, which JavaScript cannot read.
 *
 * - `checking`: after a page load, while `GET /api/v1/users/me` asks the server.
 * - `authenticated`: the server confirmed the session (start-up check or login). Registration and
 *   email verification never sign in: only login creates a session.
 * - `anonymous`: the server confirmed that there is no valid session (`401`), or the user signed out.
 *   `session-expired` when the session had ended (`401 SESSION_EXPIRED`).
 * - `unknown`: the start-up check failed (no connection, server error). An earlier session may still
 *   be active, so the SPA claims neither state and offers to check again.
 *
 * `RequireAuth` shows protected pages only for `authenticated` and redirects to the login page only
 * for `anonymous`.
 */
export type AuthState =
  | { status: 'checking' }
  | { status: 'authenticated'; user: UserProfile }
  | { status: 'anonymous'; reason: 'signed-out' | 'session-expired' }
  | { status: 'unknown' }

export interface AuthContextValue {
  state: AuthState
  login: (request: LoginRequest) => Promise<UserProfile>
  /** Ends the session and goes to the home page; on failure the state is unchanged. */
  logout: () => Promise<void>
  /** Asks the server again who is signed in (after `unknown`). */
  checkSession: () => void
  /**
   * Saves profile changes (`PATCH /api/v1/users/me`) and shows the saved profile everywhere (header,
   * account panel, profile page). Rejects with the `ApiError`; the state is then unchanged, except
   * that a `401` ends the signed-in state.
   */
  updateProfile: (request: UpdateProfileRequest) => Promise<UserProfile>
  /**
   * Loads the saved profile again (`GET /api/v1/users/me`) without passing through `checking`, so a
   * page that shows it stays mounted (e.g. after `409 CONCURRENT_MODIFICATION`). Failures as above.
   */
  reloadProfile: () => Promise<UserProfile>
  /**
   * Records that the player accepts the current Terms of Use and acknowledges the current Privacy Policy
   * (`POST /api/v1/users/me/legal-acceptance`) and shows the updated profile. Failures as above.
   */
  acceptLegalDocuments: () => Promise<UserProfile>
  /**
   * Deletes the player's account with the current password; on success the user is signed out and the
   * home page shows a confirmation. Rejects with the `ApiError` (e.g. `401 INVALID_CREDENTIALS`), state unchanged.
   */
  deleteAccount: (password: string) => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
