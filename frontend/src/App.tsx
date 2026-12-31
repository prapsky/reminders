import { useEffect, useRef, useState } from 'react'
import { api } from './api'

type Health = { state: 'loading' } | { state: 'ready'; status: string } | { state: 'error' }

export function App() {
  const [health, setHealth] = useState<Health>({ state: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const region = useRef<HTMLDivElement>(null)

  useEffect(() => {
    let current = true
    api<{ status: string }>('/api/health').then(
      ({ status }) => current && setHealth({ state: 'ready', status }),
      () => current && setHealth({ state: 'error' }),
    )
    return () => {
      current = false
    }
  }, [attempt])

  function retry() {
    // The button is about to go away; keep keyboard and screen-reader users here.
    region.current?.focus()
    setHealth({ state: 'loading' })
    setAttempt((n) => n + 1)
  }

  return (
    <main>
      <h1>Reminders</h1>
      {/* Stays mounted, so screen readers hear each change. A div: `<output>` may not hold blocks. */} {/* oxlint-disable-next-line jsx-a11y/prefer-tag-over-role */}
      <div ref={region} tabIndex={-1} role="status">
        {health.state === 'loading' && (
          <div className="card">
            <p className="visually-hidden">Connecting to the server</p>
            <div className="skeleton" />
          </div>
        )}
        {health.state === 'ready' && (
          <div className="card">
            <p>Server status: {health.status}</p>
          </div>
        )}
      </div>
      {health.state === 'error' && (
        <div className="card" role="alert">
          <p className="error">We cannot reach the server. Check your connection and try again.</p>
          <button type="button" className="button" onClick={retry}>
            Try again
          </button>
        </div>
      )}
    </main>
  )
}
