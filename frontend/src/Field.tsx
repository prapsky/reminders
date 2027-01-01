import { useId, type ComponentProps, type ReactNode } from 'react'

type Props = { label: string; hint?: string; error?: ReactNode; multiline?: boolean } & ComponentProps<'input'>

/** One form field: label, input (or a text area), then the hint and the error below, both read with the input. */
export function Field({ label, hint, error, multiline, ...input }: Props) {
  // A text area takes the same attributes as far as the site uses them.
  const Control = (multiline ? 'textarea' : 'input') as 'input'
  const id = useId()
  const hintId = hint ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined

  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <Control
        {...input}
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={[hintId, errorId].filter(Boolean).join(' ') || undefined}
      />
      {hint && (
        <p id={hintId} className="hint">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className="error">
          {error}
        </p>
      )}
    </div>
  )
}
