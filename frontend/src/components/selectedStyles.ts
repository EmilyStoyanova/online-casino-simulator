/**
 * The selected state of navigation and toggle controls: a gold tint, gold text and a thin gold ring.
 * The state itself is in the markup (`aria-current="page"`, `aria-pressed`), so it never depends on
 * colour alone. Two strings because Tailwind needs each variant written out literally.
 */
export const currentPageStyle =
  'aria-[current=page]:bg-gold/15 aria-[current=page]:text-gold aria-[current=page]:ring-1 aria-[current=page]:ring-line-accent/50'

export const pressedStyle = 'aria-pressed:bg-gold/15 aria-pressed:text-gold aria-pressed:ring-1 aria-pressed:ring-line-accent/50'
