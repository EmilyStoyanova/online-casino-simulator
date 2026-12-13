/** Mirrors the authentication schemas of `openapi.yaml` (0.8.0). */

/** Language of the emails the server sends for a request (`EmailLanguage`). */
export type EmailLanguage = 'en' | 'bg'

/** Start of a registration: the email address only (`RegisterRequest`). */
export interface RegisterRequest {
  email: string
  language?: EmailLanguage
}

/** `202` of the registration start: the same for every address (`RegistrationAccepted`). */
export interface RegistrationAccepted {
  email: string
}

/** Completion from the emailed link (`CompleteRegistrationRequest`). */
export interface CompleteRegistrationRequest {
  token: string
  password: string
  displayName: string
  adultConfirmed: boolean
  termsAccepted: boolean
  privacyAcknowledged: boolean
}

/** `201` of the completion; the user signs in afterwards (`RegistrationCompleted`). */
export interface RegistrationCompleted {
  email: string
}

/** The token of an emailed link, checked without using it (`EmailLinkCheckRequest`). */
export interface EmailLinkCheckRequest {
  token: string
}

/** Verification of an existing account's address with its current password. */
export interface ConfirmEmailVerificationRequest {
  token: string
  password: string
}

export interface ResendEmailVerificationRequest {
  email: string
  language?: EmailLanguage
}

export interface LoginRequest {
  email: string
  password: string
}
