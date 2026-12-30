import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** The three game themes of the design system (`index.css`), written out for Tailwind. */
const themes = {
  roulette: 'bg-theme-roulette',
  blackjack: 'bg-theme-blackjack',
  learn: 'bg-theme-learn',
} as const

export type GameTheme = keyof typeof themes

const base = 'lobby-card relative flex flex-col rounded-card border shadow-card'

// Only an available game reacts: a 2 px lift, a brighter edge, a gold glow; the focus ring of its link is
// drawn around the whole card, at once (the outline is left out of the transition). With reduced motion
// the global rule makes the change instant.
const interactive =
  'border-line-accent/50 transition hover:-translate-y-0.5 hover:border-line-accent hover:shadow-gold ' +
  'has-[a:focus-visible]:outline-2 has-[a:focus-visible]:outline-offset-2 has-[a:focus-visible]:outline-focus ' +
  'has-[a:focus-visible]:[transition-property:color,background-color,border-color,box-shadow,opacity,transform,translate]'

const preview = 'border-line-accent/25'

/**
 * A game in the lobby: theme gradient, illustration, name and a short status. With `to` the whole card is
 * one link (the name, stretched over the card). Without it the card is a preview: no link, no route, no
 * focus stop, no hover effect; its status (e.g. "Coming soon") says why.
 */
export function GameCard({
  id,
  theme,
  title,
  art,
  status,
  to,
  children,
}: {
  id: string
  theme: GameTheme
  title: string
  art: ReactNode
  status: ReactNode
  to?: string
  children?: ReactNode
}) {
  const headingId = `${id}-heading`
  return (
    <section aria-labelledby={headingId} className={`${base} ${themes[theme]} ${to ? interactive : preview}`}>
      <div className={`lobby-art grid place-items-center ${to ? '' : 'opacity-85'}`}>{art}</div>
      {/* The same height in every card, so names and statuses line up across a row. */}
      <div className="flex flex-1 flex-col gap-3 rounded-b-card bg-surface-raised p-5">
        <h2 id={headingId} className="pr-7 text-xl font-bold tracking-tight text-ink">
          {to ? (
            <Link to={to} className="outline-hidden after:absolute after:inset-0 after:rounded-card after:content-['']">
              {title}
              <span aria-hidden="true" className="absolute right-5 text-gold">&#8599;</span>
            </Link>
          ) : (
            title
          )}
        </h2>
        <div className="flex flex-col items-start gap-2">
          {status}
          {children}
        </div>
      </div>
    </section>
  )
}
