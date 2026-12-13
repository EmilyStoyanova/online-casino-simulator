import type { LearningTopic } from '../../types/learning'

/**
 * Small original icons for the Academy topics: a ball (Sports), a car (Automotive) and a globe (Geography).
 * Decorative and static, drawn with the gold and cream tokens on a navy disc.
 */
export function TopicIcon({ topic, className = '' }: { topic: LearningTopic | (string & {}); className?: string }) {
  return (
    <svg viewBox="0 0 48 48" aria-hidden="true" focusable="false" className={className}>
      <circle cx="24" cy="24" r="23" className="fill-navy-950 stroke-gold/60" strokeWidth="1.5" />
      {topic === 'SPORTS' && (
        <g className="stroke-gold-soft" strokeWidth="2" fill="none" strokeLinejoin="round">
          <circle cx="24" cy="24" r="12" className="fill-cream/10" />
          <path d="M24 17l6 4.5-2.3 7h-7.4L18 21.5Z" className="fill-gold-soft" />
          <path d="M24 12v5M36 21.5l-6 0M33 34l-5.3-5.5M15 34l5.3-5.5M12 21.5h6" />
        </g>
      )}
      {topic === 'AUTOMOTIVE' && (
        <g strokeWidth="2" strokeLinejoin="round">
          <path d="M11 28v-4l4-7h16l5 7h2v4Z" className="fill-gold stroke-gold-soft" />
          <path d="M17 19h6v5h-9ZM25 19h5l3.5 5H25Z" className="fill-navy-950" />
          <circle cx="17" cy="30" r="3.5" className="fill-cream stroke-navy-950" />
          <circle cx="31" cy="30" r="3.5" className="fill-cream stroke-navy-950" />
        </g>
      )}
      {topic === 'GEOGRAPHY' && (
        <g className="stroke-gold-soft" strokeWidth="1.8" fill="none">
          <circle cx="24" cy="24" r="12" className="fill-royal-900" />
          <ellipse cx="24" cy="24" rx="5.5" ry="12" />
          <path d="M12 24h24M14 17.5h20M14 30.5h20" />
        </g>
      )}
    </svg>
  )
}
