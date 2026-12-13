/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Base URL of the backend API; empty means same origin (Vite proxy, Vercel rewrite). */
  readonly VITE_API_BASE_URL?: string
  /** `true` shows the Academy's embedded YouTube videos; anything else keeps them off (default). */
  readonly VITE_ACADEMY_VIDEOS?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
