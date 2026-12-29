import { lazy } from 'react'

/**
 * Route-level code splitting (visual redesign R7): the pages behind a sign-in are separate chunks, so the
 * welcome, sign-in and registration pages (the usual first visit) download only what they need. The
 * entry pages stay in the main bundle, so a first visit never waits for a second request.
 *
 * Each page's import is a module-level function, so the same request can be started early:
 * - `preloadRoute` at start-up for the page in the address bar, in parallel with the session check
 *   (otherwise the page's chunk would only be requested after the check: a waterfall);
 * - `preloadPlayerPages` once the user is signed in, while the browser is idle, so navigating to
 *   another page shows it at once.
 * The browser and Vite share one request per chunk, however often an import is called.
 */
const importProfile = () => import('../pages/ProfilePage')
const importRoulette = () => import('../pages/RoulettePage')
const importBlackjack = () => import('../pages/BlackjackPage')
const importWallet = () => import('../pages/WalletPage')
const importAcademy = () => import('../pages/AcademyPage')
const importAcademyVideo = () => import('../pages/AcademyVideoPage')
const importQuiz = () => import('../pages/QuizPage')

export const ProfilePage = lazy(() => importProfile().then((module) => ({ default: module.ProfilePage })))
export const RoulettePage = lazy(() => importRoulette().then((module) => ({ default: module.RoulettePage })))
export const BlackjackPage = lazy(() => importBlackjack().then((module) => ({ default: module.BlackjackPage })))
export const WalletPage = lazy(() => importWallet().then((module) => ({ default: module.WalletPage })))
export const AcademyPage = lazy(() => importAcademy().then((module) => ({ default: module.AcademyPage })))
export const AcademyVideoPage = lazy(() => importAcademyVideo().then((module) => ({ default: module.AcademyVideoPage })))
export const QuizPage = lazy(() => importQuiz().then((module) => ({ default: module.QuizPage })))

const BY_PATH: Readonly<Record<string, () => Promise<unknown>>> = {
  '/profile': importProfile,
  '/roulette': importRoulette,
  '/blackjack': importBlackjack,
  '/wallet': importWallet,
  '/academy': importAcademy,
}

const ignore = () => undefined

/** Starts loading the chunk of the page at `pathname`, if it is a split page. */
export function preloadRoute(pathname: string): void {
  void BY_PATH[pathname.replace(/\/+$/, '') || '/']?.().catch(ignore)
}

/** Starts loading every page behind the sign-in (called when a user is signed in). */
export function preloadPlayerPages(): void {
  for (const load of Object.values(BY_PATH)) void load().catch(ignore)
}
