import { useId } from 'react'
import { useI18n } from '../../i18n/useI18n'
import { CHIP_VALUES, type ChipValue } from './betSlipReducer'
import { ChipGraphic } from './ChipGraphic'

/**
 * The chip value (§5.4): a native radio group in a `fieldset`, so Tab reaches the group, the arrow keys
 * move the selection and screen readers announce "10 coins, radio button, checked". Each chip is an SVG
 * graphic with its numeral. The chosen chip is lifted and gets a gold ring (a change of shape and
 * position, not only of colour), and the hint below names its value in text. The keyboard focus is a
 * separate gold outline further out, so focus and selection stay distinguishable.
 */
export function ChipSelector({ value, onChange }: { value: ChipValue; onChange: (value: ChipValue) => void }) {
  const { t, rich, coins } = useI18n()
  const name = useId()
  const hintId = useId()

  return (
    <fieldset aria-describedby={hintId} className="min-w-0">
      <legend className="text-sm font-semibold text-gold">{t('chips.legend')}</legend>
      <div className="mt-3 flex flex-wrap gap-2 sm:gap-3">
        {CHIP_VALUES.map((chip) => (
          <label key={chip} className="group relative cursor-pointer">
            <input
              type="radio"
              name={name}
              value={chip}
              checked={chip === value}
              onChange={() => onChange(chip)}
              className="peer sr-only"
            />
            <span
              className={`relative flex size-11 items-center justify-center rounded-full shadow-panel transition peer-not-checked:group-hover:-translate-y-0.5 peer-checked:-translate-y-1 peer-checked:ring-2 peer-checked:ring-gold peer-checked:ring-offset-2 peer-checked:ring-offset-surface-raised peer-focus-visible:outline-2 peer-focus-visible:outline-offset-6 peer-focus-visible:outline-focus sm:size-12`}
            >
              <ChipGraphic value={chip} />
              <span className="sr-only">{coins(chip)}</span>
            </span>
          </label>
        ))}
      </div>
      <p id={hintId} className="mt-3 text-xs text-ink-muted">
        {rich('chips.hint', { amount: <span className="font-semibold text-ink">{coins(value)}</span> })}
      </p>
    </fieldset>
  )
}
