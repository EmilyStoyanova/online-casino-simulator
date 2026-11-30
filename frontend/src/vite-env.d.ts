/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Base URL of the backend API; empty means same origin (Vite proxy, Vercel rewrite). */
  readonly VITE_API_BASE_URL?: string
  /** R6a prototype only: `three` builds the Three.js wheel instead of Phaser (`features/roulette/wheelLoader.ts`). */
  readonly VITE_WHEEL_RENDERER?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
