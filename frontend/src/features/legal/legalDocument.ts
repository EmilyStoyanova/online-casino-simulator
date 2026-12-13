export const GOOGLE_PRIVACY_POLICY_URL = 'https://policies.google.com/privacy'
export const YOUTUBE_TERMS_URL = 'https://www.youtube.com/t/terms'

export interface LegalSection {
  readonly heading: string
  readonly paragraphs?: readonly string[]
  readonly items?: readonly string[]
  readonly links?: readonly { readonly label: string; readonly href: string }[]
}

/**
 * A public legal document in one language. `version` must equal the backend's `app.legal.*` value of the
 * document (application.yml): players accept or acknowledge exactly that version. `pending` lists what is
 * still missing (decisions and information of the operator); while it is not empty the page shows the
 * document as a draft, which is not ready for production.
 */
export interface LegalDocument {
  readonly version: string
  readonly updated: string
  readonly intro: string
  readonly pending: readonly string[]
  readonly sections: readonly LegalSection[]
}
