import { useEffect, useId, useImperativeHandle, useRef, useState, type Ref } from 'react'
import { canRenderWheel } from '../../games/roulette/canvasSupport'
import type { WheelGame } from '../../games/roulette/createWheelGame'
import { useI18n } from '../../i18n/useI18n'
import { PocketList } from './PocketList'
import { usePrefersReducedMotion } from './usePrefersReducedMotion'
import { loadWheelModule, WHEEL_RENDERER } from './wheelLoader'

/** What the spin flow may do with the wheel: show the number the server returned. */
export interface RouletteWheelHandle {
  /**
   * Turns the wheel to the server's `winningNumber`. While the wheel is still loading it waits for it
   * (the caller bounds the wait, `REVEAL_LIMIT_MS`); it rejects when the wheel cannot be shown or is gone.
   */
  spinTo: (winningNumber: number) => Promise<void>
}

type Status = 'loading' | 'ready' | 'unavailable'

const notShown = () => new Error('The wheel is not shown.')

/** A game that will exist once the chunk has loaded, or never (no canvas, failed load, unmounted). */
function pendingGame() {
  let resolve: (game: WheelGame) => void = () => undefined
  let reject: (error: Error) => void = () => undefined
  const promise = new Promise<WheelGame>((res, rej) => {
    resolve = res
    reject = rej
  })
  promise.catch(() => undefined) // nobody may be waiting
  return { promise, resolve, reject }
}

/**
 * The European roulette wheel, drawn by Phaser (W5-P01). React owns the page, the data and the API
 * calls; Phaser only draws the wheel and, when asked through the ref, animates it to a number the
 * server returned. The canvas is decorative (`aria-hidden`); the caption (visually hidden) and the
 * pocket order describe it in HTML.
 *
 * The roulette page mounts it only in the spin scene, after the bets were confirmed; the Phaser chunk is
 * loaded on demand (`wheelLoader`, preloaded on "Review bets"), so other pages never download it.
 * Exactly one game exists per mounted component, also under StrictMode's trial mount, and it is
 * destroyed (canvas removed) on unmount. Without canvas support, or if the chunk cannot be loaded, the
 * wheel is replaced by a short notice and the description stays.
 */
export function RouletteWheel({ ref }: { ref?: Ref<RouletteWheelHandle> }) {
  const { t } = useI18n()
  const container = useRef<HTMLDivElement>(null)
  const game = useRef<WheelGame | null>(null)
  const waiting = useRef<ReturnType<typeof pendingGame> | null>(null)
  const reducedMotion = usePrefersReducedMotion()
  const reducedMotionNow = useRef(reducedMotion)
  const [status, setStatus] = useState<Status>('loading')
  const captionId = useId()

  // Declared before the game effect, so the game starts with the current preference.
  useEffect(() => {
    reducedMotionNow.current = reducedMotion
    game.current?.setReducedMotion(reducedMotion)
  }, [reducedMotion])

  useEffect(() => {
    const parent = container.current
    if (parent === null) return undefined
    let mounted = true
    const pending = pendingGame()
    waiting.current = pending

    // Without canvas the Phaser chunk is not even downloaded (its feature detection would fail).
    const loaded = canRenderWheel(parent.ownerDocument)
      ? loadWheelModule()
      : Promise.reject(new Error('This browser cannot draw the roulette wheel.'))
    loaded
      .then(({ createWheelGame }) => {
        if (!mounted) return undefined // StrictMode's trial mount, or left before the chunk arrived
        const created = createWheelGame(parent, { reducedMotion: reducedMotionNow.current })
        game.current = created
        pending.resolve(created)
        return created.ready.then(() => {
          if (mounted) setStatus('ready')
        })
      })
      .catch(() => {
        pending.reject(notShown())
        if (mounted) setStatus('unavailable')
      })

    return () => {
      mounted = false
      pending.reject(notShown())
      if (waiting.current === pending) waiting.current = null
      game.current?.destroy()
      game.current = null
    }
  }, [])

  useImperativeHandle(
    ref,
    () => ({
      spinTo: (winningNumber) => {
        if (game.current) return game.current.spinTo(winningNumber)
        if (waiting.current) return waiting.current.promise.then((created) => created.spinTo(winningNumber))
        return Promise.reject(notShown())
      },
    }),
    [],
  )

  return (
    <figure aria-labelledby={captionId} className="flex flex-col items-center gap-4">
      {/* The 3D prototype (R6a) is seen at an angle from above, so its stage is wider than tall. */}
      <div
        className={
          WHEEL_RENDERER === 'three'
            ? 'relative aspect-[5/4] w-full max-w-xl bg-radial from-glow/80 via-glow/25 to-transparent to-70%'
            : 'relative aspect-square w-full max-w-md'
        }
      >
        {/* The renderer owns this element's children (its canvas or SVG); React renders nothing inside it. */}
        <div ref={container} aria-hidden="true" data-testid="roulette-wheel-canvas" className="absolute inset-0" />
        <div aria-live="polite" className="pointer-events-none absolute inset-0 grid place-items-center p-6 text-center">
          {status === 'loading' && <p className="text-sm text-ink-muted">{t('wheel.loading')}</p>}
          {status === 'unavailable' && <p className="text-sm leading-relaxed text-ink">{t('wheel.unavailable')}</p>}
        </div>
      </div>
      <figcaption id={captionId} className="sr-only">
        {t('wheel.caption')}
      </figcaption>
      <details className="w-full max-w-md text-sm text-ink-muted">
        <summary className="inline-flex min-h-6 cursor-pointer items-center rounded-md text-ink-muted max-md:min-h-11 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
          {t('wheel.pocketOrder')}
        </summary>
        <div className="mt-3">
          <PocketList />
        </div>
      </details>
    </figure>
  )
}
