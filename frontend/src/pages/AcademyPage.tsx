import { Link } from 'react-router'
import { compactSecondaryButton } from '../components/buttonStyles'
import { card } from '../components/cardStyles'
import { Coins } from '../components/Coins'
import { focusRing } from '../components/focusRing'
import { FormAlert } from '../components/form/FormAlert'
import { TopicIcon } from '../components/illustrations/TopicIcon'
import { PageHeader } from '../components/layout/PageHeader'
import { PageLoading } from '../components/PageLoading'
import { Pill } from '../components/Pill'
import { useQuizzes } from '../features/academy/useQuizzes'
import { academyVideosEnabled } from '../features/academy/videoConfig'
import { ACADEMY_TOPICS, ACADEMY_VIDEOS, LANGUAGE_LABELS, TOPIC_LABELS } from '../features/academy/videos'
import { apiErrorMessage } from '../i18n/serverMessages'
import { useI18n } from '../i18n/useI18n'

/**
 * `/academy`: the Educational Academy with two independent sections. Quizzes are the only way to earn coins
 * and never require a video; the video library is a list of optional resources that mentions no rewards.
 */
export function AcademyPage() {
  const { t } = useI18n()
  return (
    <div className="space-y-10">
      <PageHeader title={t('academy.title')}>{t('academy.intro')}</PageHeader>
      <QuizList />
      {academyVideosEnabled() && <VideoLibrary />}
    </div>
  )
}

function QuizList() {
  const { t, locale } = useI18n()
  const { state, reload } = useQuizzes()
  return (
    <section aria-labelledby="academy-quizzes" className="space-y-4">
      <div className="space-y-1">
        <h2 id="academy-quizzes" className="text-xl font-semibold text-ink">
          {t('academy.quizzes.title')}
        </h2>
        <p className="max-w-3xl text-sm text-ink-muted">{t('academy.quizzes.intro')}</p>
      </div>
      {state.status === 'loading' && <PageLoading />}
      {state.status === 'error' && (
        <div className="space-y-3">
          <FormAlert tone="error">{t(apiErrorMessage(state.error))}</FormAlert>
          <button type="button" className={compactSecondaryButton} onClick={reload}>
            {t('academy.retry')}
          </button>
        </div>
      )}
      {state.status === 'loaded' && state.quizzes.length === 0 && <p className="text-sm text-ink-muted">{t('academy.quizzes.empty')}</p>}
      {state.status === 'loaded' && state.quizzes.length > 0 && (
        <ul className="grid grid-cols-1 gap-4 md:grid-cols-3">
          {state.quizzes.map((quiz) => (
            <li key={quiz.id} className={`${card} flex flex-col gap-3`}>
              <div className="flex items-center gap-3">
                <TopicIcon topic={quiz.topic} className="size-10 shrink-0" />
                <h3 className="text-lg font-semibold text-ink">{locale === 'bg' ? quiz.titleBg : quiz.titleEn}</h3>
              </div>
              <p className="text-sm text-ink-muted">{locale === 'bg' ? quiz.descriptionBg : quiz.descriptionEn}</p>
              <p className="text-sm text-ink-muted">{t('academy.quizzes.rules', { count: quiz.questionCount, percent: quiz.passPercent })}</p>
              <div className="flex flex-wrap items-center gap-2">
                {quiz.rewarded ? (
                  <Pill tone="success">{t('academy.quizzes.rewarded')}</Pill>
                ) : (
                  <Pill tone="accent">
                    {t('academy.quizzes.reward')} <Coins amount={quiz.rewardCoins} />
                  </Pill>
                )}
                <span className="text-xs text-ink-muted">{t('academy.quizzes.left', { count: quiz.submissionsLeftToday })}</span>
              </div>
              <Link to={`/academy/quizzes/${quiz.id}`} className={`${compactSecondaryButton} mt-auto self-start`}>
                {t('academy.quizzes.open')}
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

function VideoLibrary() {
  const { t, locale } = useI18n()
  return (
    <section aria-labelledby="academy-videos" className="space-y-4">
      <div className="space-y-1">
        <h2 id="academy-videos" className="text-xl font-semibold text-ink">
          {t('academy.videos.title')}
        </h2>
        <p className="max-w-3xl text-sm text-ink-muted">{t('academy.videos.intro')}</p>
      </div>
      {ACADEMY_TOPICS.map((topic) => (
        <div key={topic} className="space-y-3">
          <h3 className="flex items-center gap-2 text-base font-semibold text-gold">
            <TopicIcon topic={topic} className="size-7 shrink-0" />
            {t(TOPIC_LABELS[topic])}
          </h3>
          <ul className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {ACADEMY_VIDEOS.filter((video) => video.topic === topic).map((video) => (
              <li key={video.youtubeId}>
                <Link to={`/academy/videos/${video.youtubeId}`} className={`${card} flex h-full gap-3 transition hover:border-line-accent/50 ${focusRing}`}>
                  <TopicIcon topic={video.topic} className="size-10 shrink-0" />
                  <span className="space-y-1">
                    <span className="block font-semibold text-ink">{locale === 'bg' ? video.titleBg : video.titleEn}</span>
                    <span className="block text-xs text-ink-muted">
                      {video.channel} · {t(LANGUAGE_LABELS[video.language])}
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </div>
      ))}
    </section>
  )
}
