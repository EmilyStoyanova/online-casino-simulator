import type { LearningAnswer, LearningQuiz, LearningQuizSummary, LearningSubmissionResult } from '../types/learning'
import { apiGet, apiPost, type RequestOptions } from './apiClient'

const QUIZZES_PATH = '/api/v1/learning/quizzes'

/** Academy quizzes of the signed-in player (`Learning` tag of `openapi.yaml`); the player comes from the session. */
export function listQuizzes(options: RequestOptions = {}): Promise<LearningQuizSummary[]> {
  return apiGet<LearningQuizSummary[]>(QUIZZES_PATH, options)
}

/** A quiz to answer: questions and options in a random order, never the answers. */
export function getQuiz(quizId: string, options: RequestOptions = {}): Promise<LearningQuiz> {
  return apiGet<LearningQuiz>(`${QUIZZES_PATH}/${encodeURIComponent(quizId)}`, options)
}

/**
 * Submits one answer per question. `idempotencyKey` is a new UUID per submission and is reused unchanged
 * for its retries, so a repeated request returns the stored result.
 */
export function submitQuiz(
  quizId: string,
  answers: LearningAnswer[],
  idempotencyKey: string,
  options: RequestOptions = {},
): Promise<LearningSubmissionResult> {
  return apiPost<LearningSubmissionResult>(`${QUIZZES_PATH}/${encodeURIComponent(quizId)}/submissions`, { answers }, {
    ...options,
    headers: { ...options.headers, 'Idempotency-Key': idempotencyKey },
  })
}
