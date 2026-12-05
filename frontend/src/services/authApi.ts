import type {
  CompleteRegistrationRequest,
  ConfirmEmailVerificationRequest,
  LoginRequest,
  RegisterRequest,
  RegistrationAccepted,
  RegistrationCompleted,
  ResendEmailVerificationRequest,
} from '../types/auth'
import type { UserProfile } from '../types/user'
import { apiPost, refreshCsrfToken, sessionChanged } from './apiClient'

const REGISTER_PATH = '/api/v1/auth/register'
const COMPLETE_PATH = '/api/v1/auth/registration/complete'
const CONFIRM_PATH = '/api/v1/auth/email-verification/confirm'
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
