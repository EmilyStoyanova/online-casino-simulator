/**
 * Whether the Academy's embedded YouTube videos are shown. Off unless the build sets
 * `VITE_ACADEMY_VIDEOS=true`, so a production build keeps them off until the open YouTube compliance
 * questions are resolved (docs/plans/legal-compliance.md). The quizzes never depend on it.
 * Read at call time, so tests can switch it with `vi.stubEnv`.
 */
export function academyVideosEnabled(): boolean {
  return import.meta.env.VITE_ACADEMY_VIDEOS === 'true'
}
