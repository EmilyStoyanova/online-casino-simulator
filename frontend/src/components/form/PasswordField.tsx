import { useState } from 'react'
import { useI18n } from '../../i18n/useI18n'
import { focusRing } from '../focusRing'
import { TextField, type TextFieldProps } from './TextField'

/** A {@link TextField} for passwords with a show/hide toggle. The value lives only in component state. */
export function PasswordField(props: Omit<TextFieldProps, 'type' | 'trailing'>) {
  const [visible, setVisible] = useState(false)
  const { t } = useI18n()

  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      spellCheck={false}
      trailing={
        <button
          type="button"
          onClick={() => setVisible((value) => !value)}
          aria-label={visible ? t('password.hideLabel') : t('password.showLabel')}
          aria-controls={props.id}
          className={`rounded-md px-2.5 py-1 text-xs font-medium text-ink-muted transition hover:bg-surface-overlay hover:text-ink ${focusRing}`}
        >
          {visible ? t('password.hide') : t('password.show')}
        </button>
      }
    />
  )
}
