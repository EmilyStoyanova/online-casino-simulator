import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { alice, startingWallet, upStatus } from '../test/fixtures'
import { csrfEndpoint, jsonResponse, problemResponse, stubApi } from '../test/http'
import { renderApp } from '../test/renderApp'
import type { LearningQuiz, LearningQuizSummary, LearningSubmissionResult } from '../types/learning'

const QUIZ_ID = '0b7f3c2e-1d4a-4e5b-8c6d-7e8f9a0b1c2d'
const Q1 = '11111111-1111-4111-8111-111111111111'
const Q2 = '22222222-2222-4222-8222-222222222222'

const summary: LearningQuizSummary = {
  id: QUIZ_ID,
  slug: 'geography',
  topic: 'GEOGRAPHY',
  titleEn: 'World geography',
  titleBg: 'География',
  descriptionEn: 'Rivers, seas and mountains.',
  descriptionBg: 'Реки, морета и планини.',
  questionCount: 2,
  passPercent: 80,
  rewardCoins: 100,
  rewarded: false,
  submissionsLeftToday: 3,
}

/** As the server sends it: shuffled options, each with its stable index; no answer key. */
const quiz: LearningQuiz = {
  quiz: summary,
  questions: [
    {
      id: Q2,
      promptEn: 'Do past spins change the next spin?',
      promptBg: 'Променят ли минали завъртания следващото?',
      options: [
        { index: 2, en: 'Only after red', bg: 'Само след червено' },
        { index: 0, en: 'No', bg: 'Не' },
        { index: 3, en: 'Only after zero', bg: 'Само след нула' },
        { index: 1, en: 'Yes', bg: 'Да' },
      ],
    },
    {
      id: Q1,
      promptEn: 'What is the chance of a 5 on a fair die?',
      promptBg: 'Какъв е шансът за 5 на честен зар?',
      options: [
        { index: 3, en: '5/6', bg: '5/6' },
        { index: 1, en: '1/5', bg: '1/5' },
        { index: 0, en: '1/6', bg: '1/6' },
        { index: 2, en: '1/2', bg: '1/2' },
      ],
    },
  ],
}

const granted: LearningSubmissionResult = {
  submissionId: '5a6b7c8d-9e0f-4a1b-8c2d-3e4f5a6b7c8d',
  quizId: QUIZ_ID,
  correctCount: 2,
  questionCount: 2,
  passed: true,
  rewardStatus: 'GRANTED',
  rewardCoins: 100,
  balance: 1100,
}

const SUBMIT = `POST /api/v1/learning/quizzes/${QUIZ_ID}/submissions`

function backend(extra: Parameters<typeof stubApi>[0] = {}) {
  return stubApi({
    'GET /api/v1/system/status': () => jsonResponse(upStatus),
    'GET /api/v1/users/me': () => jsonResponse(alice),
    'GET /api/v1/wallet': [() => jsonResponse(startingWallet), () => jsonResponse({ ...startingWallet, balance: 1100 })],
    'GET /api/v1/auth/csrf': csrfEndpoint(),
    'GET /api/v1/learning/quizzes': () => jsonResponse([summary]),
    [`GET /api/v1/learning/quizzes/${QUIZ_ID}`]: () => jsonResponse(quiz),
    ...extra,
  })
}

describe('Educational Academy', () => {
  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('keeps the YouTube videos switched off unless the build enables them; the quizzes stay', async () => {
    backend()
    renderApp('/academy')

    expect(await screen.findByRole('heading', { name: 'World geography', level: 3 })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Video library' })).not.toBeInTheDocument()
  })

  it('answers every video address with "not found" while the videos are off', async () => {
    backend()
    renderApp('/academy/videos/ZQvfHyfgBtA')

    expect(await screen.findByRole('heading', { name: 'Video not found' })).toBeInTheDocument()
    expect(document.querySelector('iframe')).toBeNull()
  })

  it('lists the quizzes and an optional video library that promises no coins', async () => {
    vi.stubEnv('VITE_ACADEMY_VIDEOS', 'true')
    backend()
    renderApp('/academy')

    expect(await screen.findByRole('heading', { name: 'World geography', level: 3 })).toBeInTheDocument()
    const videos = screen.getByRole('region', { name: 'Video library' })
    expect(within(videos).getAllByRole('link')).toHaveLength(9)
    // The only mention of coins says that watching never earns any: no amounts, no rewards.
    expect(videos.textContent).toMatch(/never earns coins/)
    expect(videos.textContent).not.toMatch(/\d\s*coins?|reward|quiz/i)
  })

  it('loads nothing from YouTube until the viewer asks, then uses the privacy-enhanced embed', async () => {
    vi.stubEnv('VITE_ACADEMY_VIDEOS', 'true')
    backend()
    renderApp('/academy/videos/ZQvfHyfgBtA')

    await screen.findByRole('heading', { name: 'How a car engine works' })
    expect(document.querySelector('iframe')).toBeNull()
    expect(screen.getByRole('main').textContent).not.toMatch(/coin|reward|quiz/i)
    // The viewer is told what loading the video shares with YouTube before choosing to load it.
    expect(screen.getByText(/receives data such as your IP address/)).toBeInTheDocument()
    const main = within(screen.getByRole('main'))
    expect(main.getByRole('link', { name: 'Privacy Policy' })).toHaveAttribute('href', '/privacy')
    expect(main.getByRole('link', { name: 'Google Privacy Policy' })).toHaveAttribute('href', 'https://policies.google.com/privacy')
    expect(main.getByRole('link', { name: 'YouTube Terms of Service' })).toHaveAttribute('href', 'https://www.youtube.com/t/terms')

    await userEvent.click(screen.getByRole('button', { name: 'Load video' }))

    const frame = screen.getByTitle('YouTube video player: How a car engine works')
    expect(frame).toHaveAttribute('src', 'https://www.youtube-nocookie.com/embed/ZQvfHyfgBtA')
    expect(frame).toHaveAttribute('referrerpolicy', 'strict-origin-when-cross-origin')
    expect(screen.getByRole('link', { name: 'Not playing? Watch on YouTube' })).toHaveAttribute(
      'href',
      'https://www.youtube.com/watch?v=ZQvfHyfgBtA',
    )
  })

  it('submits the stable ids of every answer with an idempotency key and shows the server result', async () => {
    const api = backend({ [SUBMIT]: () => jsonResponse(granted) })
    renderApp(`/academy/quizzes/${QUIZ_ID}`)

    const first = await screen.findByRole('group', { name: 'Question 1 of 2' })
    await userEvent.click(within(first).getByRole('radio', { name: 'No' }))
    await userEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Answer every question before you submit.')
    expect(api.requestsTo(SUBMIT)).toHaveLength(0)

    await userEvent.click(within(screen.getByRole('group', { name: 'Question 2 of 2' })).getByRole('radio', { name: '1/6' }))
    await userEvent.click(screen.getByRole('button', { name: 'Submit answers' }))

    expect(await screen.findByRole('heading', { name: 'Quiz passed' })).toHaveFocus()
    expect(screen.getByText('2 of 2 answers correct.')).toBeInTheDocument()
    expect(screen.getByText(/You earned/)).toHaveTextContent('You earned 100 coins.')
    const [request] = api.requestsTo(SUBMIT)
    expect(request?.body).toEqual({ answers: [{ questionId: Q2, optionIndex: 0 }, { questionId: Q1, optionIndex: 0 }] })
    expect(request?.headers['Idempotency-Key']).toMatch(/^[0-9a-f-]{36}$/)
    await waitFor(() => expect(screen.getByRole('link', { name: /1,100 coins/ })).toBeInTheDocument())
  })

  it('retries a failed submission with the same idempotency key', async () => {
    const api = backend({ [SUBMIT]: [() => problemResponse(503, 'SERVICE_UNAVAILABLE'), () => jsonResponse(granted)] })
    renderApp(`/academy/quizzes/${QUIZ_ID}`)

    await userEvent.click(within(await screen.findByRole('group', { name: 'Question 1 of 2' })).getByRole('radio', { name: 'No' }))
    await userEvent.click(within(screen.getByRole('group', { name: 'Question 2 of 2' })).getByRole('radio', { name: '1/6' }))
    await userEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Submit answers' }))

    await screen.findByRole('heading', { name: 'Quiz passed' })
    const keys = api.requestsTo(SUBMIT).map((request) => request.headers['Idempotency-Key'])
    expect(keys).toHaveLength(2)
    expect(keys[1]).toBe(keys[0])
  })

  it("explains when today's attempts are used", async () => {
    backend({ [SUBMIT]: () => problemResponse(429, 'TOO_MANY_ATTEMPTS', {}, { 'Retry-After': '3600' }) })
    renderApp(`/academy/quizzes/${QUIZ_ID}`)

    await userEvent.click(within(await screen.findByRole('group', { name: 'Question 1 of 2' })).getByRole('radio', { name: 'No' }))
    await userEvent.click(within(screen.getByRole('group', { name: 'Question 2 of 2' })).getByRole('radio', { name: '1/6' }))
    await userEvent.click(screen.getByRole('button', { name: 'Submit answers' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("You have used today's attempts for this quiz.")
  })
})
