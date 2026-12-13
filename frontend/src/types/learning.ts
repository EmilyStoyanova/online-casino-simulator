/**
 * Mirrors the `Learning` schemas of `openapi.yaml` (0.9.0). Scores and rewards are decided by the server;
 * the SPA never receives the correct answers.
 */

export type LearningTopic = 'SPORTS' | 'AUTOMOTIVE' | 'GEOGRAPHY'

/** `GET /api/v1/learning/quizzes`: a published quiz and the player's standing. */
export interface LearningQuizSummary {
  id: string
  slug: string
  topic: LearningTopic | (string & {})
  titleEn: string
  titleBg: string
  descriptionEn: string
  descriptionBg: string
  questionCount: number
  passPercent: number
  rewardCoins: number
  rewarded: boolean
  submissionsLeftToday: number
}

/** An option; `index` is its stable identifier, independent of the shown order. */
export interface LearningOption {
  index: number
  en: string
  bg: string
}

export interface LearningQuestion {
  id: string
  promptEn: string
  promptBg: string
  options: LearningOption[]
}

/** `GET /api/v1/learning/quizzes/{id}`: questions and options in a random order, without answers. */
export interface LearningQuiz {
  quiz: LearningQuizSummary
  questions: LearningQuestion[]
}

export interface LearningAnswer {
  questionId: string
  optionIndex: number
}

export type LearningRewardStatus = 'GRANTED' | 'ALREADY_REWARDED' | 'DAILY_LIMIT_REACHED' | 'NOT_PASSED'

/** `POST /api/v1/learning/quizzes/{id}/submissions`: the graded result. */
export interface LearningSubmissionResult {
  submissionId: string
  quizId: string
  correctCount: number
  questionCount: number
  passed: boolean
  rewardStatus: LearningRewardStatus | (string & {})
  /** Coins credited by this submission; `null` unless `GRANTED`. */
  rewardCoins: number | null
  /** Balance right after the reward; `null` unless this request granted it. */
  balance: number | null
}
