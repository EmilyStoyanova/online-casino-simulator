import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../services/apiClient'
import { listQuizzes } from '../../services/learningApi'
import type { LearningQuizSummary } from '../../types/learning'

export type QuizzesState =
  | { status: 'loading' }
  | { status: 'loaded'; quizzes: LearningQuizSummary[] }
  | { status: 'error'; error: ApiError }

/** The published quizzes with the player's standing; `reload` refreshes them in the background. */
export function useQuizzes(): { state: QuizzesState; reload: () => void } {
  const [state, setState] = useState<QuizzesState>({ status: 'loading' })
  const [generation, setGeneration] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    listQuizzes({ signal: controller.signal })
      .then((quizzes) => setState({ status: 'loaded', quizzes }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setState({ status: 'error', error: error instanceof ApiError ? error : new ApiError(String(error), 0) })
      })
    return () => controller.abort()
  }, [generation])

  const reload = useCallback(() => setGeneration((value) => value + 1), [])
  return { state, reload }
}
