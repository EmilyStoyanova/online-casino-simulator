import type {
  CompleteRegistrationRequest,
  ConfirmEmailVerificationRequest,
  EmailLinkCheckRequest,
  LoginRequest,
  RegisterRequest,
  RegistrationAccepted,
  RegistrationCompleted,
  ResendEmailVerificationRequest,
} from '../types/auth'
import type { UserProfile } from '../types/user'
import { apiPost, refreshCsrfToken, sessionChanged } from './apiClient'
import { deleteCurrentUser } from './userApi'

const REGISTER_PATH = '/api/v1/auth/register'
const COMPLETE_PATH = '/api/v1/auth/registration/complete'
const CONFIRM_PATH = '/api/v1/auth/email-verification/confirm'
const CHECK_REGISTRATION_PATH = '/api/v1/auth/registration/check'
const CHECK_VERIFICATION_PATH = '/api/v1/auth/email-verification/check'
const RESEND_PATH = '/api/v1/auth/email-verification/resend'
const LOGIN_PATH = '/api/v1/auth/login'
const LOGOUT_PATH = '/api/v1/auth/logout'

/**
 * Registration, email verification, login and logout (`Authentication` tag of `openapi.yaml`). The
 * session lives in an `HttpOnly` cookie set by the server; nothing is stored in the browser by this code.
 *
 * Only login creates a session. Login and logout delete the `XSRF-TOKEN` cookie on the server side, so a
 * new token is fetched right away, as the contract requires, and a late `SESSION_EXPIRED` of an earlier
 * request is no longer reported ({@link sessionChanged}). The registration and link operations change
 * no session.
 */
export function register(request: RegisterRequest): Promise<RegistrationAccepted> {
  return apiPost<RegistrationAccepted>(REGISTER_PATH, request)
}

export function completeRegistration(request: CompleteRegistrationRequest): Promise<RegistrationCompleted> {
  return apiPost<RegistrationCompleted>(COMPLETE_PATH, request)
}

/**
 * Whether a registration link can still be used (`204`), checked read-only when the page opens: the link
 * is not used up and no account or session is created. The token goes only in the body.
 */
export function checkRegistrationLink(request: EmailLinkCheckRequest): Promise<void> {
  return apiPost<void>(CHECK_REGISTRATION_PATH, request)
}

/** Whether an email verification link can still be used; read-only like {@link checkRegistrationLink}. */
export function checkEmailVerificationLink(request: EmailLinkCheckRequest): Promise<void> {
  return apiPost<void>(CHECK_VERIFICATION_PATH, request)
}

export function confirmEmailVerification(request: ConfirmEmailVerificationRequest): Promise<void> {
  return apiPost<void>(CONFIRM_PATH, request)
}

export function resendEmailVerification(request: ResendEmailVerificationRequest): Promise<void> {
  return apiPost<void>(RESEND_PATH, request)
}

export async function login(request: LoginRequest): Promise<UserProfile> {
  const profile = await apiPost<UserProfile>(LOGIN_PATH, request)
  sessionChanged()
  await renewCsrfToken()
  return profile
}

/**
 * Deletes the signed-in player's account (`POST /api/v1/users/me/deletion`); the server ends every session of
 * the user, so the session changes like at logout.
 */
export async function deleteAccount(password: string): Promise<void> {
  await deleteCurrentUser(password)
  sessionChanged()
  await renewCsrfToken()
}

/** Ends the session, if there is one (`204` also without a session). */
export async function logout(): Promise<void> {
  await apiPost<void>(LOGOUT_PATH)
  sessionChanged()
  await renewCsrfToken()
}

async function renewCsrfToken(): Promise<void> {
  try {
    await refreshCsrfToken()
  } catch {
    // Not fatal: the next unsafe request fetches a token itself.
  }
}
