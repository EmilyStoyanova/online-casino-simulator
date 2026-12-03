import { useId } from 'react'

/**
 * Unique ids for an SVG's gradients, so that several copies on one page never share a definition.
 * React's ids contain characters that would need escaping inside `url(#…)`; they are removed.
 */
export function useSvgIds<const T extends readonly string[]>(...names: T): Record<T[number], { id: string; url: string }> {
  const base = useId().replace(/[^a-zA-Z0-9_-]/g, '')
  return Object.fromEntries(names.map((name) => [name, { id: `${base}-${name}`, url: `url(#${base}-${name})` }])) as Record<
    T[number],
    { id: string; url: string }
  >
}
