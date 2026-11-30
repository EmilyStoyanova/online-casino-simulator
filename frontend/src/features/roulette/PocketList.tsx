import { useI18n } from '../../i18n/useI18n'
import { EUROPEAN_WHEEL_ORDER, numberColor } from './rouletteNumbers'

const colorName = { RED: 'colorWord.RED', BLACK: 'colorWord.BLACK', GREEN: 'colorWord.GREEN' } as const

const pocketStyle = {
  RED: 'bg-pocket-red text-pocket-numeral',
  BLACK: 'bg-pocket-black text-pocket-numeral ring-1 ring-line',
  GREEN: 'bg-pocket-green text-pocket-numeral',
} as const

/** The 37 pockets clockwise from zero, each with its colour in words (the wheel's text description). */
export function PocketList() {
  const { t } = useI18n()
  return (
    <ol aria-label={t('wheel.pocketsLabel')} className="grid grid-cols-6 gap-1.5 sm:grid-cols-8">
      {EUROPEAN_WHEEL_ORDER.map((value) => {
        const color = numberColor(value)
        return (
          <li key={value} className={`rounded-md py-1 text-center text-xs font-semibold tabular-nums ${pocketStyle[color]}`}>
            {value}
            <span className="sr-only"> {t(colorName[color])}</span>
          </li>
        )
      })}
    </ol>
  )
}
