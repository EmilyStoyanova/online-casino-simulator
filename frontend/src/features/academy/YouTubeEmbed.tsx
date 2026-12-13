import { useState } from 'react'
import { Link } from 'react-router'
import { primaryButton } from '../../components/buttonStyles'
import { textLink } from '../../components/linkStyles'
import { useI18n } from '../../i18n/useI18n'
import { GOOGLE_PRIVACY_POLICY_URL, YOUTUBE_TERMS_URL } from '../privacy/privacyPolicy'

/**
 * YouTube's official embedded player in a plain iframe (no IFrame Player API, no playback events: nothing
 * observes or rewards watching).
 *
 * Privacy: nothing is requested from YouTube until the viewer, informed by the notice (with links to the
 * privacy policy, Google's privacy policy and YouTube's terms), chooses "Load video"; then the
 * privacy-enhanced domain `youtube-nocookie.com` is used (the only `frame-src` the CSP allows). The player
 * sends this site's origin as referrer (`strict-origin-when-cross-origin`), which YouTube requires to
 * identify embeds (player error 153 otherwise), while the page keeps `Referrer-Policy: same-origin`. No
 * autoplay. 16:9 with YouTube's 200 × 200 px minimum. Errors inside the player (unavailable video, embedding
 * disabled) are shown by YouTube; the "Watch on YouTube" link is always there as a fallback.
 */
export function YouTubeEmbed({ youtubeId, title }: { youtubeId: string; title: string }) {
  const { t, rich } = useI18n()
  const [loaded, setLoaded] = useState(false)
  // The notice may need more height than 16:9 on a narrow screen, so only the player clips its content.
  const frame = 'aspect-video min-h-[200px] w-full min-w-[200px] rounded-panel border border-line-accent/20 bg-surface'
  const external = (href: string, label: string) => (
    <a className={textLink} href={href} target="_blank" rel="noopener noreferrer">
      {label}
    </a>
  )

  return (
    <div className="space-y-3">
      {loaded ? (
        <iframe
          className={`${frame} overflow-hidden`}
          src={`https://www.youtube-nocookie.com/embed/${encodeURIComponent(youtubeId)}`}
          title={t('academy.video.playerTitle', { title })}
          referrerPolicy="strict-origin-when-cross-origin"
          allow="encrypted-media; picture-in-picture; fullscreen"
          allowFullScreen
        />
      ) : (
        <div className={`${frame} flex flex-col items-center justify-center gap-4 p-6 text-center`}>
          <p className="max-w-md text-sm text-ink-muted">{t('academy.video.consent')}</p>
          <p className="max-w-md text-xs text-ink-muted">
            {rich('academy.video.consentMore', {
              privacy: (
                <Link to="/privacy" className={textLink}>
                  {t('privacy.title')}
                </Link>
              ),
              google: external(GOOGLE_PRIVACY_POLICY_URL, t('privacy.googleLink')),
              terms: external(YOUTUBE_TERMS_URL, t('privacy.youtubeTerms')),
            })}
          </p>
          <button type="button" className={primaryButton} onClick={() => setLoaded(true)}>
            {t('academy.video.load')}
          </button>
        </div>
      )}
      <p className="text-sm">
        <a className={textLink} href={`https://www.youtube.com/watch?v=${encodeURIComponent(youtubeId)}`} target="_blank" rel="noopener noreferrer">
          {t('academy.video.watchOnYouTube')}
        </a>
      </p>
    </div>
  )
}
