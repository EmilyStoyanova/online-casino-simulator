import { Link, useParams } from 'react-router'
import { textLink } from '../components/linkStyles'
import { PageHeader } from '../components/layout/PageHeader'
import { YouTubeEmbed } from '../features/academy/YouTubeEmbed'
import { academyVideosEnabled } from '../features/academy/videoConfig'
import { findVideo, LANGUAGE_LABELS, TOPIC_LABELS } from '../features/academy/videos'
import { useI18n } from '../i18n/useI18n'

/**
 * `/academy/videos/:youtubeId`: one optional video. Deliberately no coins, rewards or quiz prompts here:
 * watching is never required or rewarded.
 */
export function AcademyVideoPage() {
  const { t, locale } = useI18n()
  const { youtubeId } = useParams()
  // Switched off (the default of a production build): every video address is unknown.
  const video = academyVideosEnabled() ? findVideo(youtubeId) : undefined

  if (video === undefined) {
    return (
      <div className="space-y-4">
        <PageHeader title={t('academy.video.notFound')} />
        <Link to="/academy" className={textLink}>
          {t('academy.back')}
        </Link>
      </div>
    )
  }
  const title = locale === 'bg' ? video.titleBg : video.titleEn
  return (
    <div className="space-y-6">
      <Link to="/academy" className={`${textLink} text-sm`}>
        {t('academy.back')}
      </Link>
      <PageHeader title={title}>{locale === 'bg' ? video.descriptionBg : video.descriptionEn}</PageHeader>
      <p className="text-sm text-ink-muted">
        {t(TOPIC_LABELS[video.topic])} · {video.channel} · {t(LANGUAGE_LABELS[video.language])}
      </p>
      <div className="max-w-3xl">
        <YouTubeEmbed youtubeId={video.youtubeId} title={title} />
      </div>
    </div>
  )
}
