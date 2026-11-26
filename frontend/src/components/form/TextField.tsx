import type { InputHTMLAttributes, ReactNode, Ref } from 'react'
import { focusRing } from '../focusRing'

export interface TextFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id' | 'className'> {
  id: string
  label: string
  hint?: ReactNode
  error?: string
  /** Rendered inside the input, on the right (e.g. a show-password button). */
  trailing?: ReactNode
  ref?: Ref<HTMLInputElement>
}

/**
 * A text input: a dark inset field whose border identifies it (≥ 3:1, `line-strong`), gold when focused,
 * rose when invalid (`aria-invalid`, announced with the error text, not by colour alone).
 */
export const inputClasses =
  `w-full rounded-control border border-line-strong bg-surface px-3 py-2.5 text-sm text-ink placeholder:text-ink-muted/70 transition hover:border-ink-muted focus-visible:border-line-accent ${focusRing} ` +
  'disabled:cursor-not-allowed disabled:opacity-60 aria-[invalid=true]:border-rose-400'

/** Labelled input; hint and error are announced through `aria-describedby`. */
export function TextField({ id, label, hint, error, trailing, ref, ...inputProps }: TextFieldProps) {
  const hintId = hint ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined
  const describedBy = [hintId, errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block text-sm font-medium text-ink">
        {label}
      </label>
      <div className="relative">
        <input
          ref={ref}
          id={id}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className={`${inputClasses} ${trailing ? 'pr-20' : ''}`}
          {...inputProps}
        />
        {trailing && <div className="absolute inset-y-0 right-0 flex items-center pr-1.5">{trailing}</div>}
      </div>
      {hint && (
        <p id={hintId} className="text-xs text-ink-muted">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className="text-xs font-medium text-rose-300">
          {error}
        </p>
      )}
    </div>
  )
}
