/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Base URL of the backend API; empty means same origin (Vite proxy, Vercel rewrite). */
  readonly VITE_API_BASE_URL?: string
  /** `phaser` builds the previous Phaser wheel instead of the Three.js one, until R6d (`features/roulette/wheelLoader.ts`). */
  readonly VITE_WHEEL_RENDERER?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
