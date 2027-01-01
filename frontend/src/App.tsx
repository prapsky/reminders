import { useEffect, useRef, useState, type ReactNode } from 'react'
import { flushSync } from 'react-dom'
import { api, ApiError, SIGNED_OUT } from './api'
import { Link, navigate, usePath } from './router'
import { EditReminder, NewReminder } from './ReminderForm'
import { ReminderList } from './ReminderList'
import { Notifications, usePhone } from './Notifications'
import { SignIn, SignOut, SignUp, type Account } from './AccountForms'
import { DeleteAccount } from './DeleteAccount'
import { ForgotPassword, ResetPassword } from './PasswordReset'

// The server's rule too: `/reminders/1/` and `/reminders/abc` are no pages.
const reminderPage = /^\/reminders\/(\d+)$/
// The other pages, and addresses that are no page, stay open to a visitor.
const needsAccount = (path: string) => path === '/' || path === '/reminders/new' || reminderPage.test(path)

// `null` is a signed-out visitor. `ended`: signed out by the server while a page was open.
type Session = { state: 'loading' } | { state: 'error' } | { state: 'ready'; account: Account | null; ended?: boolean }

export function App() {
  const [session, setSession] = useState<Session>({ state: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const account = session.state === 'ready' ? session.account : null
  // Told once at sign-in, after a password reset.
  const [passwordSet, setPasswordSet] = useState(false)
  const requested = usePath()
  let path = requested
  // A signed-in user has no use for these two.
  if (account && (requested === '/sign-in' || requested === '/sign-up')) path = '/'
  if (session.state === 'ready' && !account && needsAccount(requested)) path = '/sign-in'
  const phone = usePhone(account?.email)
  const heading = useRef<HTMLHeadingElement>(null)
  const shown = useRef(path)

  // Any request may find that the session has ended: signed out, signed out elsewhere, or expired.
  useEffect(() => {
    const ended = () =>
      setSession((s) =>
        // A visitor stays as they are; at the first answer there was no session to end.
        s.state === 'ready' && !s.account ? s : { state: 'ready', account: null, ended: s.state === 'ready' },
      )
    window.addEventListener(SIGNED_OUT, ended)
    return () => window.removeEventListener(SIGNED_OUT, ended)
  }, [])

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

  const signedOut = () => setSession({ state: 'ready', account: null })

  function toSignInWithNewPassword() {
    // Applied before the move, or /sign-in would still see an account and send on to the start page.
    flushSync(() => {
      signedOut()
      setPasswordSet(true)
    })
    navigate('/sign-in', { replace: true })
  }

  // One case for each page the server serves (CONTRACT.md, "Pages").
  let title = 'Reminders'
  let page: ReactNode
  switch (path) {
    case '/':
      page = (
        <>
          <Notifications {...phone} />
          <ReminderList />
          <SignOut onSignedOut={signedOut} />
          <DeleteAccount onDeleted={signedOut} />
        </>
      )
      break
    case '/sign-in':
      title = 'Sign in'
      page = <SignIn onSignedIn={signedIn} />
      break
    case '/sign-up':
      title = 'Create account'
      page = <SignUp onSignedIn={signedIn} />
      break
    case '/forgot-password':
      title = 'Forgot password'
      page = <ForgotPassword signedIn={account !== null} />
      break
    case '/reset-password':
      title = 'Set a new password'
      page = (
        <ResetPassword signedIn={account !== null} onSet={toSignInWithNewPassword} onSignedOut={toSignInWithNewPassword} />
      )
      break
    case '/reminders/new':
      title = 'New reminder'
      page = <NewReminder />
      break
    default: {
      const id = reminderPage.exec(path)?.[1]
      if (id) {
        title = 'Change reminder'
        // The key: another reminder's address starts afresh.
        page = <EditReminder key={path} id={id} />
      } else {
        title = 'Page not found'
        page = (
          <p>
            <Link to="/">Go to the start page</Link>
          </p>
        )
      }
    }
  }

  useEffect(() => {
    document.title = title === 'Reminders' ? title : `${title} - Reminders`
  }, [title])

  // A new page: move focus to its heading, so that screen readers announce it.
  useEffect(() => {
    if (shown.current !== path) heading.current?.focus()
    if (shown.current === '/sign-in' && path !== '/sign-in') {
      setPasswordSet(false)
      setSession((s) => (s.state === 'ready' && s.ended ? { ...s, ended: false } : s))
    }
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
        {path === '/sign-in' && session.state === 'ready' && session.ended && (
          <div className="card">
            <p>Your session has ended, so sign in again.</p>
          </div>
        )}
        {path === '/sign-in' && passwordSet && (
          <div className="card">
            <p>Your new password is set. Sign in with it.</p>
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
