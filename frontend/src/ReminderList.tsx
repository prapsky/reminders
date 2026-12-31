import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import { DeleteReminder } from './DeleteReminder'
import { Link } from './router'

export type Reminder = { id: number; title: string; description: string | null; dueAt: string }
type ReminderPage = { data: Reminder[]; meta: { total: number; limit: number; offset: number } }

// shortcut: Show more asks for the last 10 shown rows again, so that up to 10 reminders deleted
// elsewhere in the meantime hide none. More needs a cursor in the contract.
const OVERLAP = 10

// The order of the server: moment, then id.
const inOrder = (a: Reminder, b: Reminder) => Date.parse(a.dueAt) - Date.parse(b.dueAt) || a.id - b.id

// Made anew on each call, so that it follows the phone's current time zone.
function formatDue(due: Date, now: number) {
  return new Intl.DateTimeFormat(navigator.languages, {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    year: due.getFullYear() === new Date(now).getFullYear() ? undefined : 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  }).format(due)
}

/** The time to compare with: moves on when a reminder becomes due, and when the page comes back to the front. */
function useClock(reminders: Reminder[]) {
  const [now, setNow] = useState(Date.now)
  useEffect(() => {
    const tick = () => setNow(Date.now())
    const next = Math.min(...reminders.map((r) => Date.parse(r.dueAt)).filter((due) => due > now))
    // setTimeout takes at most 2^31 - 1 ms; a later moment is reached in several steps.
    const wait = Math.min(Math.max(next - Date.now(), 0), 2 ** 31 - 1)
    const timer = next < Infinity ? window.setTimeout(tick, wait) : undefined
    document.addEventListener('visibilitychange', tick)
    return () => {
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', tick)
    }
  })
  return now
}

export function ReminderList() {
  const [reminders, setReminders] = useState<Reminder[]>()
  const [hasMore, setHasMore] = useState(false)
  const [failed, setFailed] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [busy, setBusy] = useState(false)
  const [moreFailed, setMoreFailed] = useState(false)
  const [firstNew, setFirstNew] = useState<number>()
  const list = useRef<HTMLUListElement>(null)
  const moreButton = useRef<HTMLButtonElement>(null)
  const now = useClock(reminders ?? [])
  const [announcement, setAnnouncement] = useState({ text: '', count: 0 })
  const [removed, setRemoved] = useState<{ next?: number }>()
  // A page that was asked for before a delete may still hold the deleted reminder.
  const deleted = useRef(new Set<number>())

  function show(page: ReminderPage) {
    setReminders((shown = []) => {
      // A reminder that is already shown takes its newest form, and is never listed twice.
      const byId = new Map([...shown, ...page.data].map((r) => [r.id, r]))
      return [...byId.values()].filter((r) => !deleted.current.has(r.id)).sort(inOrder)
    })
    setHasMore(page.meta.offset + page.data.length < page.meta.total)
  }

  useEffect(() => {
    let current = true
    api<ReminderPage>('/api/reminders').then(
      (page) => current && show(page),
      () => current && setFailed(true),
    )
    return () => {
      current = false
    }
  }, [attempt])

  // Keyboard and screen-reader users go on from the first reminder that was added.
  useEffect(() => {
    if (firstNew !== undefined) list.current?.querySelector<HTMLElement>(`[data-id="${firstNew}"]`)?.focus()
  }, [firstNew])

  // The row is gone: go on from the one that took its place, unless the user has already moved.
  useEffect(() => {
    if (!removed || document.activeElement !== document.body) return
    const target =
      list.current?.querySelector<HTMLElement>(`[data-id="${removed.next}"]`) ??
      moreButton.current ??
      document.querySelector('h1')
    target?.focus()
  }, [removed])

  // A disabled button loses focus; give it back.
  useEffect(() => {
    if (moreFailed) moreButton.current?.focus()
  }, [moreFailed])

  function retry() {
    // The button is about to go away.
    document.querySelector('h1')?.focus()
    setFailed(false)
    setAttempt((n) => n + 1)
  }

  async function showMore(shown: Reminder[]) {
    setBusy(true)
    setMoreFailed(false)
    try {
      const page = await api<ReminderPage>(`/api/reminders?offset=${Math.max(0, shown.length - OVERLAP)}`)
      show(page)
      setFirstNew(page.data.find((r) => !shown.some((old) => old.id === r.id))?.id)
    } catch {
      setMoreFailed(true)
    }
    setBusy(false)
  }

  function remove(gone: Reminder, when: string) {
    deleted.current.add(gone.id)
    // Read the rows as they are now: others may have changed since the click.
    const rows = [...(list.current?.children ?? [])] as HTMLElement[]
    const at = rows.findIndex((row) => row.dataset.id === String(gone.id))
    const next = rows[at + 1] ?? rows[at - 1]
    setReminders((shown) => shown?.filter((r) => r.id !== gone.id))
    setAnnouncement({ text: `Reminder ${gone.title}, ${when}, was deleted.`, count: deleted.current.size })
    setRemoved({ next: next && Number(next.dataset.id) })
  }

  const create = (
    <Link to="/reminders/new" className="button">
      New reminder
    </Link>
  )

  return (
    <>
      {/* Stays mounted, so screen readers hear the change. A div: `<output>` may not hold blocks. */} {/* oxlint-disable-next-line jsx-a11y/prefer-tag-over-role */}
      <div role="status">
        {!reminders && !failed && (
          <div className="card">
            <p className="visually-hidden">Loading your reminders</p>
            <div className="skeleton" />
          </div>
        )}
        {/* The key: two reminders with the same title and time are each announced. */}
        <p key={announcement.count} className="visually-hidden">
          {announcement.text}
        </p>
      </div>
      {!reminders && failed && (
        <div className="card" role="alert">
          <p className="error">We could not load your reminders. Check your connection and try again.</p>
          <button type="button" className="button" onClick={retry}>
            Try again
          </button>
        </div>
      )}
      {reminders?.length === 0 && !hasMore && (
        <div className="card">
          {/* A bell; the text beside it says it all. */}
          <svg className="icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
            <path d="M6 9a6 6 0 0 1 12 0c0 7 3 8 3 8H3s3-1 3-8M10 21a2 2 0 0 0 4 0" />
          </svg>
          <p>You have no reminders yet.</p>
          {create}
        </div>
      )}
      {reminders && (reminders.length > 0 || hasMore) && (
        <>
          {create}
          {/* Safari drops the list meaning of a list without bullets, unless the role says it. */} {/* oxlint-disable-next-line jsx-a11y/no-redundant-roles */}
          <ul className="reminders" role="list" ref={list}>
            {reminders.map((r) => {
              const when = formatDue(new Date(r.dueAt), now)
              return (
                <li key={r.id} className="card" data-id={r.id} tabIndex={-1}>
                  <h2 id={`title-${r.id}`}>{r.title}</h2>
                  <p>
                    <time id={`due-${r.id}`} dateTime={r.dueAt}>{when}</time>
                    {Date.parse(r.dueAt) <= now && <span className="past">Past</span>}
                  </p>
                  <div className="row-actions">
                    {/* Named with title and time: two reminders can have the same title. */}
                    <Link
                      to={`/reminders/${r.id}`}
                      id={`change-${r.id}`}
                      className="change"
                      aria-labelledby={`change-${r.id} title-${r.id} due-${r.id}`}
                    >
                      Change
                    </Link>
                    <DeleteReminder id={r.id} title={r.title} when={when} onDeleted={() => remove(r, when)} />
                  </div>
                </li>
              )
            })}
          </ul>
          {moreFailed && (
            <p className="error" role="alert">
              We could not load more reminders. Please try again.
            </p>
          )}
          {hasMore && (
            <button
              ref={moreButton}
              type="button"
              className="button secondary"
              disabled={busy}
              onClick={() => showMore(reminders)}
            >
              {busy ? 'Loading...' : 'Show more'}
            </button>
          )}
        </>
      )}
    </>
  )
}
