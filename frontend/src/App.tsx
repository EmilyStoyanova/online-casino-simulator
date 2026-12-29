import { Suspense, useEffect } from 'react'
import { Route, Routes } from 'react-router'
import { AppLayout } from './components/layout/AppLayout'
import { PageLoading } from './components/PageLoading'
import { AuthProvider } from './features/auth/AuthProvider'
import { PlayerOnly } from './features/auth/PlayerOnly'
import { RequireAuth } from './features/auth/RequireAuth'
import { useAuth } from './features/auth/useAuth'
import { WalletProvider } from './features/wallet/WalletProvider'
import { LegalGate } from './features/legal/LegalGate'
import { PreferencesProvider } from './features/preferences/PreferencesProvider'
import { LocaleProvider } from './i18n/LocaleProvider'
import { HomePage } from './pages/HomePage'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PrivacyPage } from './pages/PrivacyPage'
import { TermsPage } from './pages/TermsPage'
import { RegisterPage } from './pages/RegisterPage'
import { CheckEmailPage } from './pages/CheckEmailPage'
import { CompleteRegistrationPage } from './pages/CompleteRegistrationPage'
import { VerifyEmailPage } from './pages/VerifyEmailPage'
import {
  AcademyPage,
  AcademyVideoPage,
  BlackjackPage,
  preloadPlayerPages,
  ProfilePage,
  QuizPage,
  RoulettePage,
  WalletPage,
} from './routes/playerPages'

/** Once a user is signed in, the pages behind the sign-in are loaded while the browser is idle (R7). */
function PreloadPlayerPages() {
  const { state } = useAuth()
  const signedIn = state.status === 'authenticated'
  useEffect(() => {
    if (!signedIn) return undefined
    const idle = window.requestIdleCallback ?? ((run: () => void) => window.setTimeout(run, 200))
    const cancel = window.cancelIdleCallback ?? window.clearTimeout
    const handle = idle(() => preloadPlayerPages())
    return () => cancel(handle)
  }, [signedIn])
  return null
}

/**
 * The application inside a router (`BrowserRouter` in `main.tsx`, `MemoryRouter` in tests). Pages that
 * need a signed-in user go under `<Route element={<RequireAuth />}>`; pages only players can use go
 * one level deeper, under `<Route element={<PlayerOnly />}>`. `WalletProvider` sits above the layout and
 * the routes, so the header and every page share one balance and navigation never reloads it.
 * `LocaleProvider` is outermost: changing the language re-renders the texts and keeps every other state.
 *
 * The pages behind the sign-in are separate chunks (`routes/playerPages`); while one loads, the layout
 * stays and `PageLoading` stands in for the page.
 */
export function App() {
  return (
    <LocaleProvider>
      <AuthProvider>
        <PreferencesProvider>
        <WalletProvider>
          <PreloadPlayerPages />
          <AppLayout>
            <Suspense fallback={<PageLoading />}>
              <LegalGate>
                <Routes>
                  <Route path="/" element={<HomePage />} />
                  <Route path="/login" element={<LoginPage />} />
                  <Route path="/register" element={<RegisterPage />} />
                  <Route path="/check-email" element={<CheckEmailPage />} />
                  <Route path="/complete-registration" element={<CompleteRegistrationPage />} />
                  <Route path="/verify-email" element={<VerifyEmailPage />} />
                  <Route path="/privacy" element={<PrivacyPage />} />
                  <Route path="/terms" element={<TermsPage />} />
                  <Route element={<RequireAuth />}>
                    <Route path="/profile" element={<ProfilePage />} />
                    <Route element={<PlayerOnly />}>
                      <Route path="/roulette" element={<RoulettePage />} />
                      <Route path="/blackjack" element={<BlackjackPage />} />
                      <Route path="/wallet" element={<WalletPage />} />
                      <Route path="/academy" element={<AcademyPage />} />
                      <Route path="/academy/videos/:youtubeId" element={<AcademyVideoPage />} />
                      <Route path="/academy/quizzes/:quizId" element={<QuizPage />} />
                    </Route>
                  </Route>
                  <Route path="*" element={<NotFoundPage />} />
                </Routes>
              </LegalGate>
            </Suspense>
          </AppLayout>
        </WalletProvider>
        </PreferencesProvider>
      </AuthProvider>
    </LocaleProvider>
  )
}
