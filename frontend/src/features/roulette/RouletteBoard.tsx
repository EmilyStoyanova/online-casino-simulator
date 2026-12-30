import { useId } from 'react'
import { useI18n } from '../../i18n/useI18n'
import {
  DOZEN_CELLS,
  NUMBER_CELLS,
  OUTSIDE_CELLS,
  cellAccessibleName,
  cellText,
  formatAmount,
  type BetCell,
} from './rouletteTable'

/**
 * One cell. Hover: a gold inner ring (the background, and so the text contrast, stays). Keyboard focus:
 * the gold outline 2 px outside the cell, which lies on the felt because the gaps are 6 px, plus a dark
 * inner ring, because gold alone is below 3:1 on the green pocket (`theme/contrast.test.ts`).
 */
const cellBase =
  'relative flex min-h-11 min-w-0 flex-col items-center justify-center rounded-md px-1 py-1 shadow-panel transition max-md:scroll-mb-24 ' +
  'not-aria-disabled:hover:ring-2 not-aria-disabled:hover:ring-inset not-aria-disabled:hover:ring-gold ' +
  'focus-visible:z-10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus ' +
  'focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-navy-950 ' +
  'focus-visible:[transition-property:color,background-color,border-color,box-shadow,opacity,transform,translate] ' +
  'aria-disabled:cursor-not-allowed aria-disabled:opacity-60'

/**
 * The wheel's pocket colours (design tokens, the same as on the 3D wheel) with white numerals, and the
 * printed felt boxes of the dozens and outside bets with cream text; every pair is at least 4.5:1.
 */
const cellColor = {
  RED: 'bg-pocket-red text-pocket-numeral',
  BLACK: 'bg-pocket-black text-pocket-numeral',
  GREEN: 'bg-pocket-green text-pocket-numeral',
  none: 'text-ink ring-1 ring-inset ring-gold/40 not-aria-disabled:hover:bg-gold/10',
} as const

/** The gaps between cells: wider than the focus outline and its offset (4 px), so it never touches a neighbour. */
const gap = 'gap-1.5'
/** On the horizontal table, the dozens and outside bets start after the zero column (w-12 + the gap). */
const afterZero = 'md:ml-13.5'

/** A group's name (gold, it names the group) and its odds, printed on the felt. */
function GroupLabel({ id, label, note }: { id: string; label: string; note: string }) {
  return (
    <p className="mb-2 text-xs text-ink">
      <span id={id} className="font-semibold text-gold">
        {label}
      </span>{' '}
      · {note}
    </p>
  )
}

/** The twelve rows of three numbers: 1 2 3, 4 5 6, … 34 35 36 (zero is separate). */
const NUMBER_TRIPLES: readonly (readonly BetCell[])[] = Array.from({ length: 12 }, (_, row) =>
  NUMBER_CELLS.slice(1 + row * 3, 4 + row * 3),
)

interface BoardProps {
  /** The amount placed on each selection, by `BetCell.key`. */
  amounts: ReadonlyMap<string, number>
  onPlace: (cell: BetCell) => void
  /** While set, every cell is `aria-disabled` and explains why; a click changes nothing. */
  lockedReason: string | null
}

function Cell({
  entry,
  amount,
  onPlace,
  lockId,
  className = '',
}: {
  entry: BetCell
  amount: number
  onPlace: (cell: BetCell) => void
  lockId: string | undefined
  className?: string
}) {
  const { locale } = useI18n()
  const text = cellText(entry, locale)
  return (
    <button
      type="button"
      aria-label={cellAccessibleName(entry, amount, locale)}
      aria-disabled={lockId ? true : undefined}
      aria-describedby={lockId}
      data-color={entry.color ?? 'NONE'}
      onClick={() => {
        if (!lockId) onPlace(entry)
      }}
      className={`${cellBase} ${cellColor[entry.color ?? 'none']} ${className}`}
    >
      <span className="text-base font-bold leading-5 tabular-nums">{text.label}</span>
      {text.detail && <span className="text-[11px] leading-4 opacity-85">{text.detail}</span>}
      {amount > 0 && (
        <span className="mt-0.5 rounded-full bg-gold px-1.5 text-[10px] font-bold leading-4 text-action-ink tabular-nums shadow-panel ring-1 ring-navy-950/40">
          {formatAmount(amount, locale)}
        </span>
      )}
    </button>
  )
}

/**
 * The betting table (§5.3): native buttons in three labelled groups, "Numbers", "Dozens" and "Outside
 * bets". The DOM order is 0, 1–36 ascending, the dozens, then the outside bets, in every layout:
 *
 * - below `md` the table is vertical: zero on top, then twelve rows of three (1 2 3 … 34 35 36);
 * - from `md` it is horizontal as on a real table: zero on the left, then twelve columns, each a row
 *   of three turned with `flex-col-reverse` (1 at the bottom, 3 on top), so only the look changes.
 *
 * A placed bet shows its amount on the cell as text, and the cell's name ends with "… coins placed."
 */
export function RouletteBoard({ amounts, onPlace, lockedReason }: BoardProps) {
  const { t } = useI18n()
  const numbersId = useId()
  const dozensId = useId()
  const outsideId = useId()
  const lockId = useId()
  const locked = lockedReason ? lockId : undefined
  const render = (entry: BetCell, className?: string) => (
    <Cell
      key={entry.key}
      entry={entry}
      amount={amounts.get(entry.key) ?? 0}
      onPlace={onPlace}
      lockId={locked}
      className={className}
    />
  )

  return (
    <div className="space-y-4">
      {lockedReason && (
        <p id={lockId} className="rounded-control border border-line bg-surface-overlay/70 px-3 py-2 text-sm text-ink">
          {lockedReason}
        </p>
      )}
      <div className="felt roulette-grid divide-y divide-gold/30 rounded-panel bg-linear-to-b from-felt to-felt-900 px-2.5 shadow-card ring-1 ring-gold/45 sm:px-3">
        <div role="group" aria-labelledby={numbersId} className="py-3">
          <GroupLabel id={numbersId} label={t('board.numbers')} note={t('board.numbersNote')} />
          <div className={`flex flex-col md:flex-row ${gap}`}>
            {render(NUMBER_CELLS[0] as BetCell, 'max-md:rounded-t-2xl md:w-12 md:shrink-0 md:rounded-l-2xl')}
            <div className={`flex flex-col md:flex-1 md:flex-row ${gap}`}>
              {NUMBER_TRIPLES.map((triple) => (
                <div key={triple[0]?.key} className={`grid grid-cols-3 md:flex md:min-w-0 md:flex-1 md:flex-col-reverse ${gap}`}>
                  {triple.map((entry) => render(entry))}
                </div>
              ))}
            </div>
          </div>
        </div>

        <div role="group" aria-labelledby={dozensId} className="py-3">
          <GroupLabel id={dozensId} label={t('board.dozens')} note={t('board.dozensNote')} />
          <div className={`grid grid-cols-3 ${gap} ${afterZero}`}>{DOZEN_CELLS.map((entry) => render(entry))}</div>
        </div>

        <div role="group" aria-labelledby={outsideId} className="py-3">
          <GroupLabel id={outsideId} label={t('board.outside')} note={t('board.outsideNote')} />
          <div className={`grid grid-cols-3 md:grid-cols-6 ${gap} ${afterZero}`}>{OUTSIDE_CELLS.map((entry) => render(entry))}</div>
        </div>
      </div>
    </div>
  )
}
