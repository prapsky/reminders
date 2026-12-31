import { useEffect, useRef, useState, type ReactNode } from 'react'
import { api, ApiError } from './api'
import { Link, navigate, usePath } from './router'
import { SignUp, type Account } from './SignUp'

// `null` is a signed-out visitor.
type Session = { state: 'loading' } | { state: 'error' } | { state: 'ready'; account: Account | null }

export function App() {
  const [session, setSession] = useState<Session>({ state: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const account = session.state === 'ready' ? session.account : null
  const requested = usePath()
  // A signed-in user has no use for the sign-up page.
  const path = account && requested === '/sign-up' ? '/' : requested
  const heading = useRef<HTMLHeadingElement>(null)
  const shown = useRef(path)

  // Also sets the CSRF cookie that every POST, PUT and DELETE needs.
  useEffect(() => {
    let current = true
    api<Account>('/api/account').then(
      (found) => current && setSession({ state: 'ready', account: found }),
      (error: ApiError) =>
        current && setSession(error.code === 'signed_out' ? { state: 'ready', account: null } : { state: 'error' }),
    )
    return () => {
      current = false
    }
  }, [attempt])

  useEffect(() => {
    if (path !== requested) navigate(path, { replace: true })
  }, [path, requested])

  function signedIn(found: Account) {
    setSession({ state: 'ready', account: found })
  }

  function retry() {
    // The button is about to go away; keep keyboard and screen-reader users here.
    heading.current?.focus()
    setSession({ state: 'loading' })
    setAttempt((n) => n + 1)
  }

  // One case for each page the server serves (CONTRACT.md, "Pages").
  let title = 'Reminders'
  let page: ReactNode
  switch (path) {
    case '/':
      page = account ? (
        <p>You are signed in.</p>
      ) : (
        <div className="card">
          {/* The server has just answered. The BDD runner's check looks for this text. */}
          <p>Server status: ok</p>
          <p>
            <Link to="/sign-up">Create an account</Link>
          </p>
        </div>
      )
      break
    case '/sign-up':
      title = 'Create account'
      page = <SignUp onSignedIn={signedIn} />
      break
    default:
      page = (
        <p>
          This page is not ready yet. <Link to="/">Go to the start page</Link>
        </p>
      )
  }

  useEffect(() => {
    document.title = title === 'Reminders' ? title : `${title} - Reminders`
  }, [title])

  // A new page: move focus to its heading, so that screen readers announce it.
  useEffect(() => {
    if (shown.current !== path) heading.current?.focus()
    shown.current = path
  }, [path])

  return (
    <main>
      <h1 ref={heading} tabIndex={-1}>
        {title}
      </h1>
      {/* Stays mounted, so screen readers hear each change. A div: `<output>` may not hold blocks. */} {/* oxlint-disable-next-line jsx-a11y/prefer-tag-over-role */}
      <div role="status">
        {session.state === 'loading' && (
          <div className="card">
            <p className="visually-hidden">Loading</p>
            <div className="skeleton" />
          </div>
        )}
      </div>
      {session.state === 'error' && (
        <div className="card" role="alert">
          <p className="error">We cannot reach the server. Check your connection and try again.</p>
          <button type="button" className="button" onClick={retry}>
            Try again
          </button>
        </div>
      )}
      {session.state === 'ready' && page}
    </main>
  )
}
