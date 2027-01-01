import { useEffect, useRef, useState, type ReactNode } from 'react'
import { messages, SignOut } from './AccountForms'
import { api } from './api'
import { Field } from './Field'
import { Link } from './router'
import { fieldError, useSubmit } from './useSubmit'

/** What took the place of a form. Takes the focus the form had, so that it is read out. */
function Outcome({ children }: { children: ReactNode }) {
  const card = useRef<HTMLDivElement>(null)
  useEffect(() => card.current?.focus(), [])
  return (
    <div ref={card} tabIndex={-1} className="card">
      {children}
    </div>
  )
}

const BackLink = ({ signedIn }: { signedIn: boolean }) => (
  <p>{signedIn ? <Link to="/">Go to the start page</Link> : <Link to="/sign-in">Back to sign in</Link>}</p>
)

export function ForgotPassword({ signedIn }: { signedIn: boolean }) {
  const [sent, setSent] = useState(false)
  const { form, busy, failure, submit } = useSubmit(async (data) => {
    await api('/api/password-reset-requests', { method: 'POST', body: { email: data.get('email') } })
    setSent(true)
  })
  const emailError = fieldError(failure, messages, 'email')

  return (
    <>
      {sent ? (
        // The same for every address: it must not tell whether the account exists.
        <Outcome>
          <p>
            If that email address has an account, we have sent it a link to set a new password. The link works once, for
            1 hour.
          </p>
          <p>No email after a few minutes? Check your spam folder, or ask again in an hour.</p>
        </Outcome>
      ) : (
        <form ref={form} className="card" noValidate onSubmit={submit}>
          <p>Enter your email address and we will send you a link to set a new password.</p>
          <Field label="Email" name="email" type="email" autoComplete="username" required error={emailError} />
          {failure && !emailError && (
            <p className="error" role="alert">
              We could not send your request. Check your connection and try again.
            </p>
          )}
          <button type="submit" className="button" disabled={busy}>
            {busy ? 'Sending…' : 'Send link'}
          </button>
        </form>
      )}
      <BackLink signedIn={signedIn} />
    </>
  )
}

// The token is a secret: it stays in memory only, never in storage, a log, a path or a query.
const tokenInAddress = () => new URLSearchParams(window.location.hash.slice(1)).get('token')

type Reset = {
  signedIn: boolean
  /** The password is set and nobody is signed in: to sign-in. */
  onSet: () => void
  onSignedOut: () => void
}

export function ResetPassword(props: Reset) {
  const [token, setToken] = useState(tokenInAddress)

  // Takes the token out of the address bar and the history entry. A link opened in the same tab changes
  // only the fragment, which loads nothing: hence the listener.
  useEffect(() => {
    function take() {
      if (!window.location.hash) return
      const found = tokenInAddress()
      if (found) setToken(found)
      window.history.replaceState(window.history.state, '', window.location.pathname)
    }
    take()
    window.addEventListener('hashchange', take)
    return () => window.removeEventListener('hashchange', take)
  }, [])

  // The key: another link starts afresh.
  return <NewPassword key={token} token={token} {...props} />
}

function NewPassword({ token, signedIn, onSet, onSignedOut }: Reset & { token: string | null }) {
  const [anotherSignedIn, setAnotherSignedIn] = useState(false)
  const { form, busy, failure, submit } = useSubmit(async (data) => {
    await api('/api/password-resets', { method: 'POST', body: { token, password: data.get('password') } })
    // The reset ended every session of its account. One that is still there belongs to another account.
    if (signedIn && (await api('/api/account').then(Boolean, () => false))) setAnotherSignedIn(true)
    else onSet()
  })
  const passwordError = fieldError(failure, messages, 'password')
  const dead = failure?.code === 'link_not_valid' || failure?.fields.token

  let page: ReactNode
  if (anotherSignedIn) {
    page = (
      <Outcome>
        <p>
          Your new password is set. This phone is still signed in with another account. To use the new password here,
          sign out, then sign in.
        </p>
        <SignOut onSignedOut={onSignedOut} />
      </Outcome>
    )
  } else if (!token || dead) {
    page = (
      <Outcome>
        <p>
          {token
            ? 'This link does not work. It may already have been used, or it is more than 1 hour old.'
            : 'This link is not complete. Open the link in your email again, or ask for a new one.'}
        </p>
        <Link to="/forgot-password" className="button">
          Ask for a new link
        </Link>
      </Outcome>
    )
  } else {
    page = (
      <form ref={form} className="card" noValidate onSubmit={submit}>
        <Field
          label="New password"
          name="password"
          type="password"
          autoComplete="new-password"
          hint="At least 8 characters."
          required
          error={passwordError}
        />
        {failure && !passwordError && (
          <p className="error" role="alert">
            We could not set your new password. Check your connection and try again.
          </p>
        )}
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Set password'}
        </button>
      </form>
    )
  }

  return (
    <>
      {page}
      <BackLink signedIn={signedIn} />
    </>
  )
}
