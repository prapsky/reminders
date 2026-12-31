import { useEffect, useRef, useState, type ComponentProps, type FormEvent } from 'react'
import { api, ApiError, type FieldCode } from './api'
import { Field } from './Field'
import { Link } from './router'

export type Account = { email: string }

const messages: Record<'email' | 'password', Partial<Record<FieldCode, string>>> = {
  email: {
    missing: 'Enter your email address.',
    not_valid: 'Enter a valid email address, like name@example.com.',
    too_long: 'Use a shorter email address, up to 254 characters.',
  },
  password: {
    missing: 'Enter a password.',
    too_short: 'Use at least 8 characters.',
    too_long: 'This password is too long. Use at most 72 characters, fewer with accented letters or emoji.',
  },
}

type Form = {
  path: '/api/account' | '/api/session'
  onSignedIn: (account: Account) => void
  submitLabel: string
  busyLabel: string
  password: Pick<ComponentProps<typeof Field>, 'autoComplete' | 'hint'>
  /** What to say when the refusal is not about one field. */
  failureMessage: (failure: ApiError) => string
}

function AccountForm({ path, onSignedIn, submitLabel, busyLabel, password, failureMessage }: Form) {
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<ApiError>()
  const form = useRef<HTMLFormElement>(null)

  const taken = failure?.code === 'email_taken'
  const wrong = (name: 'email' | 'password') => {
    const code = failure?.fields[name]
    return code && (messages[name][code] ?? 'Check this field.')
  }
  const emailError = taken ? (
    <>
      This email address already has an account. <Link to="/sign-in">Sign in instead</Link>.
    </>
  ) : (
    wrong('email')
  )
  const passwordError = wrong('password')
  const otherFailure = failure && !emailError && !passwordError

  // After a failed save, go to the first wrong field, or back to the button.
  useEffect(() => {
    if (failure) form.current?.querySelector<HTMLElement>('[aria-invalid], button')?.focus()
  }, [failure])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setFailure(undefined)
    try {
      const body = { email: data.get('email'), password: data.get('password') }
      onSignedIn(await api<Account>(path, { method: 'POST', body }))
    } catch (error) {
      const refused = error as ApiError
      // A stale CSRF cookie: this sets a new one, or finds that another tab has signed in.
      if (refused.code === 'forbidden') await api<Account>('/api/account').then(onSignedIn, () => {})
      setFailure(refused)
      setBusy(false)
    }
  }

  return (
    // The server checks the fields and names every wrong one, so no browser bubbles.
    <form ref={form} className="card" noValidate onSubmit={submit}>
      <Field label="Email" name="email" type="email" autoComplete="username" required error={emailError} />
      <Field label="Password" name="password" type="password" required {...password} error={passwordError} />
      {otherFailure && (
        <p className="error" role="alert">
          {failureMessage(failure)}
        </p>
      )}
      <button type="submit" className="button" disabled={busy}>
        {busy ? busyLabel : submitLabel}
      </button>
    </form>
  )
}

type Page = Pick<Form, 'onSignedIn'>

export function SignUp({ onSignedIn }: Page) {
  return (
    <>
      <AccountForm
        path="/api/account"
        onSignedIn={onSignedIn}
        submitLabel="Create account"
        busyLabel="Creating account…"
        password={{ autoComplete: 'new-password', hint: 'At least 8 characters.' }}
        failureMessage={() => 'We could not create your account. Please try again.'}
      />
      <p>
        Already have an account? <Link to="/sign-in">Sign in</Link>
      </p>
    </>
  )
}

function signInFailure({ code, retryAfter }: ApiError) {
  // Never says which of the two was wrong.
  if (code === 'wrong_credentials') return 'The email address or password is not correct.'
  if (code !== 'too_many_attempts') return 'We could not sign you in. Please try again.'
  if (!retryAfter) return 'Too many failed sign-ins. Wait a while, then try again.'
  const minutes = Math.ceil(retryAfter / 60)
  return `Too many failed sign-ins. Try again in ${minutes} ${minutes === 1 ? 'minute' : 'minutes'}.`
}

export function SignIn({ onSignedIn }: Page) {
  return (
    <>
      <AccountForm
        path="/api/session"
        onSignedIn={onSignedIn}
        submitLabel="Sign in"
        busyLabel="Signing in…"
        password={{ autoComplete: 'current-password' }}
        failureMessage={signInFailure}
      />
      <p>
        <Link to="/forgot-password">Forgot your password?</Link>
      </p>
      <p>
        New here? <Link to="/sign-up">Create an account</Link>
      </p>
    </>
  )
}

export function SignOut({ onSignedOut }: { onSignedOut: () => void }) {
  const [busy, setBusy] = useState(false)
  const [failed, setFailed] = useState(false)
  const button = useRef<HTMLButtonElement>(null)

  // A disabled button loses focus; give it back.
  useEffect(() => {
    if (failed) button.current?.focus()
  }, [failed])

  async function signOut() {
    setBusy(true)
    setFailed(false)
    try {
      await api('/api/session', { method: 'DELETE' })
      onSignedOut()
    } catch (error) {
      // A stale CSRF cookie: this sets a new one. `signed_out` needs nothing here: App handles it.
      if ((error as ApiError).code === 'forbidden') await api('/api/account').catch(() => {})
      setFailed(true)
      setBusy(false)
    }
  }

  return (
    <>
      {failed && (
        <p className="error" role="alert">
          We could not sign you out. You are still signed in. Please try again.
        </p>
      )}
      <button ref={button} type="button" className="button secondary" disabled={busy} onClick={signOut}>
        {busy ? 'Signing out…' : 'Sign out'}
      </button>
    </>
  )
}
