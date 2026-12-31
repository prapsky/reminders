import { api, type ApiError, type FieldCode } from './api'
import { Field } from './Field'
import { Link, navigate } from './router'
import { fieldError, useSubmit } from './useSubmit'

/** ReminderInput of CONTRACT.md. */
export type ReminderInput = {
  title: string
  description: string
  date: string
  time: string
  timeZone: string
}

const unusual = 'Remove any unusual or invisible characters.'
// A date or time input that is only partly filled in, or impossible, gives an empty value: `missing`.
const messages: Record<'title' | 'description' | 'date' | 'time', Partial<Record<FieldCode, string>>> = {
  title: { missing: 'Enter a title.', too_long: 'Use at most 100 characters.', not_valid: unusual },
  description: { too_long: 'Use at most 1,000 characters.', not_valid: unusual },
  date: {
    missing: 'Enter a full date: day, month and year.',
    not_valid: 'Enter a date that exists.',
    in_past: 'This time has passed. Choose a future date and time.',
  },
  time: { missing: 'Enter a full time: hours and minutes.', not_valid: 'Enter a time that exists.' },
}

function failureMessage({ code, fields }: ApiError) {
  if (fields.timeZone) return "We could not read this phone's time zone. Check its date and time settings."
  if (code === 'too_large') return 'This is too much text to save. Make the description shorter.'
  return 'We could not save your reminder. Check your connection and try again.'
}

/** The fields of a reminder. `onSave` sends them and leaves the page; what it throws is shown here. */
function ReminderForm({ onSave }: { onSave: (input: ReminderInput, stillOpen: () => boolean) => Promise<void> }) {
  const { form, busy, failure, submit } = useSubmit((data) => {
    const text = (name: string) => String(data.get(name))
    return onSave(
      {
        title: text('title'),
        description: text('description'),
        date: text('date'),
        // Some browsers add seconds; the contract takes HH:mm.
        time: text('time').slice(0, 5),
        // Read now: the phone may have moved since the form opened.
        timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      },
      () => !!form.current,
    )
  })

  const error = (name: keyof typeof messages) => fieldError(failure, messages, name)
  const otherFailure = failure && !Object.keys(messages).some((name) => failure.fields[name])

  return (
    // The server checks the fields and names every wrong one, so no browser bubbles.
    // No `maxLength`: it counts differently from the server and cuts pasted text silently.
    <form ref={form} className="card" noValidate onSubmit={submit}>
      <Field label="Title" name="title" required autoComplete="off" error={error('title')} />
      <Field label="Description (optional)" name="description" multiline error={error('description')} />
      <Field label="Date" name="date" type="date" required error={error('date')} />
      <Field label="Time" name="time" type="time" required error={error('time')} />
      {otherFailure && (
        <p className="error" role="alert">
          {failureMessage(failure)}
        </p>
      )}
      <button type="submit" className="button" disabled={busy}>
        {busy ? 'Saving…' : 'Save'}
      </button>
      <Link to="/" className="cancel">
        Cancel
      </Link>
    </form>
  )
}

export function NewReminder() {
  return (
    <ReminderForm
      onSave={async (input, stillOpen) => {
        await api('/api/reminders', { method: 'POST', body: input })
        // Someone who has left the form meanwhile is not pulled away from where they are.
        if (stillOpen()) navigate('/', { replace: true })
      }}
    />
  )
}
