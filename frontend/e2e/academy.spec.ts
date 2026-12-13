/**
 * Educational Academy in a real Chrome against the real backend and PostgreSQL of the isolated e2e stack: a
 * player who watched no video passes a quiz, is rewarded once and finds the reward in the wallet; a second
 * pass is practice only. The quiz is written straight into the throwaway database (as the private seed does
 * elsewhere); every correct option of this test quiz starts with "Right", so the test can answer without
 * knowing the shuffled order. Nothing is requested from YouTube.
 */
import { expect, test } from '@playwright/test'
import { createAccount, signInFromHome } from './support/accounts'
import { queryDatabase } from './support/stack'

const QUIZ_ID = '6e0c1f5a-3b2d-4c8e-9f7a-1d2e3f4a5b6c'

function seedQuiz(): void {
  const questions = Array.from({ length: 10 }, (_, i) => {
    const n = i + 1
    const correct = n % 4
    const en = ['Wrong A', 'Wrong B', 'Wrong C', 'Wrong D'].map((text, index) => (index === correct ? `Right ${n}` : `${text} ${n}`))
    const bg = ['Грешно А', 'Грешно Б', 'Грешно В', 'Грешно Г'].map((text, index) => (index === correct ? `Вярно ${n}` : `${text} ${n}`))
    return `(gen_random_uuid(), '${QUIZ_ID}'::uuid, ${n}, 'E2E question ${n}?', 'E2E въпрос ${n}?',
      ARRAY[${en.map((t) => `'${t}'`).join(',')}], ARRAY[${bg.map((t) => `'${t}'`).join(',')}], ${correct})`
  })
  queryDatabase(`
    INSERT INTO learning_quizzes (id, slug, topic, title_en, title_bg, description_en, description_bg, sort_order, published)
      VALUES ('${QUIZ_ID}', 'e2e-basics', 'SPORTS', 'E2E basics', 'E2E основи', 'A test quiz.', 'Тестов тест.', 0, TRUE)
      ON CONFLICT (id) DO NOTHING;
    INSERT INTO learning_questions (id, quiz_id, position, prompt_en, prompt_bg, options_en, options_bg, correct_index)
      SELECT * FROM (VALUES ${questions.join(',\n')}) AS q
      WHERE NOT EXISTS (SELECT 1 FROM learning_questions WHERE quiz_id = '${QUIZ_ID}');`)
}

test.describe('Educational Academy', () => {
  test('a player passes a quiz without any video, is rewarded once and sees it in the wallet', async ({ page }) => {
    test.setTimeout(180_000)
    seedQuiz()
    const account = await createAccount('academy')
    const youtube: string[] = []
    page.on('request', (request) => {
      if (/youtube|ytimg/.test(request.url())) youtube.push(request.url())
    })
    await signInFromHome(page, account)

    await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Academy' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Educational Academy' })).toBeVisible()
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'E2E basics' }) })
    await card.getByRole('link', { name: 'Open quiz' }).click()

    for (const expected of ['GRANTED', 'ALREADY_REWARDED']) {
      for (let q = 1; q <= 10; q++) {
        await page.getByRole('group', { name: `Question ${q} of 10` }).getByRole('radio', { name: /^Right / }).check()
      }
      await page.getByRole('button', { name: 'Submit answers' }).click()
      await expect(page.getByRole('heading', { name: 'Quiz passed' })).toBeFocused()
      await expect(page.getByText('10 of 10 answers correct.')).toBeVisible()
      if (expected === 'GRANTED') {
        await expect(page.getByText(/You earned 100 coins/)).toBeVisible()
        await expect(page.getByRole('link', { name: 'Balance 1,100 coins' })).toBeVisible()
        await page.getByRole('button', { name: 'New attempt' }).click()
      } else {
        await expect(page.getByText('Practice attempt: the reward for this quiz was already received.')).toBeVisible()
      }
    }

    // Exactly one reward entry in the ledger, shown in the wallet history.
    const ledger = queryDatabase(
      "SELECT count(*) FROM wallet_transactions t JOIN wallets w ON w.id = t.wallet_id JOIN users u ON u.id = w.user_id " +
        "WHERE u.email = :'email' AND t.type = 'LEARNING_REWARD'",
      { email: account.email },
    )
    expect(ledger[0][0]).toBe('1')
    await page.goto('/wallet')
    await expect(page.getByText('Learning reward').first()).toBeVisible()
    expect(youtube).toEqual([])
  })
})
