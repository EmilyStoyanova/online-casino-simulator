import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { compactSecondaryButton, primaryButton } from '../components/buttonStyles'
import { card } from '../components/cardStyles'
import { Coins } from '../components/Coins'
import { focusRing } from '../components/focusRing'
import { FormAlert } from '../components/form/FormAlert'
import { textLink } from '../components/linkStyles'
import { PageHeader } from '../components/layout/PageHeader'
import { PageLoading } from '../components/PageLoading'
import { useWallet } from '../features/wallet/useWallet'
import { apiErrorMessage } from '../i18n/serverMessages'
import { msg, type Message } from '../i18n/translate'
import { useI18n } from '../i18n/useI18n'
import { ApiError } from '../services/apiClient'
import { newIdempotencyKey } from '../services/idempotency'
import { getQuiz, submitQuiz } from '../services/learningApi'
import type { LearningQuiz, LearningSubmissionResult } from '../types/learning'

type Loaded = { status: 'loading' } | { status: 'loaded'; quiz: LearningQuiz } | { status: 'error'; message: Message; notFound: boolean }

/**
 * `/academy/quizzes/:quizId`: one quiz. The server sends the questions and options in a random order with
 * stable ids, grades the answers and decides about the reward. No timer, no countdown, neutral wording.
 */
export function QuizPage() {
  const { t, locale } = useI18n()
  const { quizId = '' } = useParams()
  const [loaded, setLoaded] = useState<Loaded>({ status: 'loading' })
  const [generation, setGeneration] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    getQuiz(quizId, { signal: controller.signal })
      .then((quiz) => setLoaded({ status: 'loaded', quiz }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        const notFound = error instanceof ApiError && (error.status === 404 || error.status === 400)
        setLoaded({ status: 'error', notFound, message: error instanceof ApiError ? apiErrorMessage(error) : msg('academy.quiz.failed') })
      })
    return () => controller.abort()
  }, [quizId, generation])

  // A new attempt waits for a freshly shuffled quiz (and the updated attempts left) before showing the form.
  const again = useCallback(() => {
    setLoaded({ status: 'loading' })
    setGeneration((value) => value + 1)
  }, [])

  if (loaded.status === 'loading') return <PageLoading />
  if (loaded.status === 'error') {
    return (
      <div className="space-y-4">
        <PageHeader title={loaded.notFound ? t('academy.quiz.notFound') : t('academy.quiz.failed')} />
        {!loaded.notFound && <FormAlert tone="error">{t(loaded.message)}</FormAlert>}
        <Link to="/academy" className={textLink}>
          {t('academy.back')}
        </Link>
      </div>
    )
  }
  const { quiz } = loaded.quiz
  return (
    <div className="space-y-6">
      <Link to="/academy" className={`${textLink} text-sm`}>
        {t('academy.back')}
      </Link>
      <PageHeader title={locale === 'bg' ? quiz.titleBg : quiz.titleEn}>{locale === 'bg' ? quiz.descriptionBg : quiz.descriptionEn}</PageHeader>
      <QuizForm key={generation} data={loaded.quiz} onAgain={again} />
    </div>
  )
}

function QuizForm({ data, onAgain }: { data: LearningQuiz; onAgain: () => void }) {
  const { t, locale } = useI18n()
  const wallet = useWallet()
  const { quiz, questions } = data
  const [answers, setAnswers] = useState<Record<string, number>>({})
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<Message | null>(null)
  const [result, setResult] = useState<LearningSubmissionResult | null>(null)
  // One key per submission, reused for its retries; new answers get a new key.
  const key = useRef<string | null>(null)
  const resultHeading = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    if (result) resultHeading.current?.focus()
  }, [result])

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (questions.some((question) => answers[question.id] === undefined)) {
      setError(msg('academy.quiz.answerAll'))
      return
    }
    key.current ??= newIdempotencyKey()
    setBusy(true)
    setError(null)
    try {
      const graded = await submitQuiz(
        quiz.id,
        questions.map((question) => ({ questionId: question.id, optionIndex: answers[question.id] as number })),
        key.current,
      )
      if (graded.balance !== null) wallet.applyConfirmedBalance(graded.balance)
      setResult(graded)
    } catch (caught) {
      if (caught instanceof ApiError && caught.code === 'TOO_MANY_ATTEMPTS') setError(msg('academy.quiz.limitReached'))
      else setError(caught instanceof ApiError ? apiErrorMessage(caught) : msg('academy.quiz.failed'))
    } finally {
      setBusy(false)
    }
  }

  if (result) {
    return (
      <div className={`${card} max-w-2xl space-y-4`} role="status">
        <h2 ref={resultHeading} tabIndex={-1} className="text-xl font-semibold text-ink outline-none">
          {result.passed ? t('academy.result.passed') : t('academy.result.notPassed')}
        </h2>
        <p className="text-sm text-ink">{t('academy.result.score', { correct: result.correctCount, total: result.questionCount })}</p>
        <RewardLine result={result} />
        <div className="flex flex-wrap gap-3">
          <button type="button" className={compactSecondaryButton} onClick={onAgain}>
            {t('academy.result.again')}
          </button>
          <Link to="/academy" className={compactSecondaryButton}>
            {t('academy.back')}
          </Link>
        </div>
      </div>
    )
  }

  return (
    <form className="max-w-3xl space-y-6" onSubmit={submit} noValidate>
      <p className="text-sm text-ink-muted">
        {t('academy.quizzes.rules', { count: quiz.questionCount, percent: quiz.passPercent })} ·{' '}
        {quiz.rewarded ? t('academy.quiz.practice') : t('academy.quiz.rewardInfo', { coins: t('common.coins', { count: quiz.rewardCoins }) })}
      </p>
      {questions.map((question, index) => {
        const label = t('academy.quiz.questionNumber', { number: index + 1, total: questions.length })
        return (
          <fieldset key={question.id} className={`${card} space-y-3`}>
            <legend className="sr-only">{label}</legend>
            <p aria-hidden="true" className="text-xs font-semibold uppercase tracking-wide text-gold">
              {label}
            </p>
            <p className="font-semibold text-ink">{locale === 'bg' ? question.promptBg : question.promptEn}</p>
            <div className="space-y-2">
              {question.options.map((option) => (
                <label key={option.index} className="flex min-h-11 cursor-pointer items-center gap-3 rounded-control px-2 py-1 hover:bg-surface-overlay/60">
                  <input
                    type="radio"
                    name={`question-${question.id}`}
                    value={option.index}
                    checked={answers[question.id] === option.index}
                    onChange={() => {
                      key.current = null
                      setAnswers((previous) => ({ ...previous, [question.id]: option.index }))
                    }}
                    className={`size-4 accent-gold ${focusRing}`}
                  />
                  <span className="text-sm text-ink">{locale === 'bg' ? option.bg : option.en}</span>
                </label>
              ))}
            </div>
          </fieldset>
        )
      })}
      {error && <FormAlert tone="error">{t(error)}</FormAlert>}
      <button type="submit" className={primaryButton} disabled={busy} aria-busy={busy}>
        {t('academy.quiz.submit')}
      </button>
    </form>
  )
}

function RewardLine({ result }: { result: LearningSubmissionResult }) {
  const { t, rich } = useI18n()
  switch (result.rewardStatus) {
    case 'GRANTED':
      return <p className="text-sm text-ink">{rich('academy.result.granted', { coins: <Coins amount={result.rewardCoins ?? 0} /> })}</p>
    case 'ALREADY_REWARDED':
      return <p className="text-sm text-ink-muted">{t('academy.result.alreadyRewarded')}</p>
    case 'DAILY_LIMIT_REACHED':
      return <p className="text-sm text-ink-muted">{t('academy.result.dailyLimit')}</p>
    default:
      return <p className="text-sm text-ink-muted">{t('academy.result.tryAgainLater')}</p>
  }
}
