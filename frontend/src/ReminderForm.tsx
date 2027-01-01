import { useEffect, useState } from 'react'
import { api, type ApiError, type FieldCode } from './api'
import { Field } from './Field'
import type { Reminder } from './ReminderList'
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

const zone = () => Intl.DateTimeFormat().resolvedOptions().timeZone

type Filled = Pick<ReminderInput, 'title' | 'description' | 'date' | 'time'> & {
  sentWhileUntouched: Pick<ReminderInput, 'date' | 'time' | 'timeZone'>
}

type FormProps = {
  initial?: Filled
  onSave: (input: ReminderInput, stillOpen: () => boolean) => Promise<void>
}

function ReminderForm({ initial, onSave }: FormProps) {
  const [asOpened] = useState(initial)
  const { form, busy, failure, submit } = useSubmit((data) => {
    const text = (name: string) => String(data.get(name))
    const date = text('date')
    // Some browsers add seconds; the contract takes HH:mm.
    const time = text('time').slice(0, 5)
    return onSave(
      {
        title: text('title'),
        description: text('description'),
        ...(asOpened && date === asOpened.date && time === asOpened.time
          ? asOpened.sentWhileUntouched
          : { date, time, timeZone: zone() }),
      },
      () => !!form.current,
    )
  })

  const error = (name: keyof typeof messages) => fieldError(failure, messages, name)
  const otherFailure = failure && !Object.keys(messages).some((name) => failure.fields[name])

  return (
    <form ref={form} className="card" noValidate onSubmit={submit}>
      <Field label="Title" name="title" required autoComplete="off" defaultValue={asOpened?.title} error={error('title')} />
      <Field
        label="Description (optional)"
        name="description"
        multiline
        defaultValue={asOpened?.description}
        error={error('description')}
      />
      <Field label="Date" name="date" type="date" required defaultValue={asOpened?.date} error={error('date')} />
      <Field label="Time" name="time" type="time" required defaultValue={asOpened?.time} error={error('time')} />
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
  // One for each opened form: a second try after a lost reply then stores no second reminder.
  const [requestId] = useState(() => crypto.randomUUID())
  return (
    <ReminderForm
      onSave={async (input, stillOpen) => {
        await api('/api/reminders', { method: 'POST', body: { ...input, requestId } })
        if (stillOpen()) navigate('/', { replace: true })
      }}
    />
  )
}

function inputsOf({ title, description, dueAt }: Reminder) {
  const due = new Date(dueAt)
  const two = (n: number) => String(n).padStart(2, '0')
  return {
    title,
    description: description ?? '',
    date: `${due.getFullYear()}-${two(due.getMonth() + 1)}-${two(due.getDate())}`,
    time: `${two(due.getHours())}:${two(due.getMinutes())}`,
    // In UTC, where no time occurs twice: a local time in a repeated hour is read as the first one.
    sentWhileUntouched: { date: due.toISOString().slice(0, 10), time: due.toISOString().slice(11, 16), timeZone: 'UTC' },
  }
}

// The button or form that had focus is about to go away.
const focusHeading = () => document.querySelector('h1')?.focus()

const back = (
  <Link to="/" className="cancel">
    Back to your reminders
  </Link>
)

// A number too large for the server is refused as `invalid_input`.
const isGone = ({ code }: ApiError) => code === 'not_found' || code === 'invalid_input'

export function EditReminder({ id }: { id: string }) {
  const [found, setFound] = useState<Reminder | 'loading' | 'failed' | 'missing'>('loading')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let current = true
    api<Reminder>(`/api/reminders/${id}`).then(
      (reminder) => current && setFound(reminder),
      (error: ApiError) => current && setFound(isGone(error) ? 'missing' : 'failed'),
    )
    return () => {
      current = false
    }
  }, [id, attempt])

  function retry() {
    focusHeading()
    setFound('loading')
    setAttempt((n) => n + 1)
  }

  return (
    <>
      {/* Stays mounted, so screen readers hear the change. A div: `<output>` may not hold blocks. */} {/* oxlint-disable-next-line jsx-a11y/prefer-tag-over-role */}
      <div role="status">
        {found === 'loading' && (
          <div className="card">
            <p className="visually-hidden">Loading your reminder</p>
            <div className="skeleton" />
          </div>
        )}
      </div>
      {found === 'failed' && (
        <div className="card" role="alert">
          <p className="error">We could not load this reminder. Check your connection and try again.</p>
          <button type="button" className="button" onClick={retry}>
            Try again
          </button>
          {back}
        </div>
      )}
      {found === 'missing' && (
        <div className="card" role="alert">
          <p>This reminder was not found. It may have been deleted.</p>
          {back}
        </div>
      )}
      {typeof found === 'object' && (
        <ReminderForm
          initial={inputsOf(found)}
          onSave={async (input, stillOpen) => {
            try {
              await api(`/api/reminders/${id}`, { method: 'PUT', body: input })
            } catch (error) {
              if ((error as ApiError).code !== 'not_found' || !stillOpen()) throw error
              focusHeading()
              setFound('missing')
              return
            }
            if (stillOpen()) navigate('/', { replace: true })
          }}
        />
      )}
    </>
  )
}
