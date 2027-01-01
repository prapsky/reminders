import { useEffect, useRef, useState, type ComponentProps } from 'react'
import { api, ApiError, renewCsrfCookie, type FieldCode } from './api'
import { Field } from './Field'
import { Link } from './router'
import { fieldError, useSubmit } from './useSubmit'

export type Account = { email: string }

export const messages: Record<'email' | 'password', Partial<Record<FieldCode, string>>> = {
  email: {
    missing: 'Enter your email address.',
    not_valid: 'Enter a valid email address, like a@example.com.',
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
  otherFailureMessage: (failure: ApiError) => string
}

function AccountForm({ path, onSignedIn, submitLabel, busyLabel, password, otherFailureMessage }: Form) {
  const { form, busy, failure, submit } = useSubmit(
    async (data) => {
      const body = { email: data.get('email'), password: data.get('password') }
      onSignedIn(await api<Account>(path, { method: 'POST', body }))
    },
    // After `forbidden`, this may also find that another tab has signed in.
    () => api<Account>('/api/account').then(onSignedIn),
  )

  const taken = failure?.code === 'email_taken'
  const emailError = taken ? (
    <>
      This email address already has an account. <Link to="/sign-in">Sign in instead</Link>.
    </>
  ) : (
    fieldError(failure, messages, 'email')
  )
  const passwordError = fieldError(failure, messages, 'password')
  const otherFailure = failure && !emailError && !passwordError

  return (
    <form ref={form} className="card" noValidate onSubmit={submit}>
      <Field label="Email" name="email" type="email" autoComplete="username" required error={emailError} />
      <Field label="Password" name="password" type="password" required {...password} error={passwordError} />
      {otherFailure && (
        <p className="error" role="alert">
          {otherFailureMessage(failure)}
        </p>
      )}
      <button type="submit" className="button" disabled={busy}>
        {busy ? busyLabel : submitLabel}
      </button>
    </form>
  )
}

type Page = Pick<Form, 'onSignedIn'>

function waitMessage(retryAfter?: number) {
  if (!retryAfter) return 'Wait a while, then try again.'
  const minutes = Math.ceil(retryAfter / 60)
  return `Try again in ${minutes} ${minutes === 1 ? 'minute' : 'minutes'}.`
}

function signUpFailure({ code, retryAfter }: ApiError) {
  if (code !== 'too_many_attempts') return 'We could not create your account. Please try again.'
  return `Too many tries to create an account. ${waitMessage(retryAfter)}`
}

export function SignUp({ onSignedIn }: Page) {
  return (
    <>
      <AccountForm
        path="/api/account"
        onSignedIn={onSignedIn}
        submitLabel="Create account"
        busyLabel="Creating account…"
        password={{ autoComplete: 'new-password', hint: 'At least 8 characters.' }}
        otherFailureMessage={signUpFailure}
      />
      <p>
        Already have an account? <Link to="/sign-in">Sign in</Link>
      </p>
    </>
  )
}

function signInFailure({ code, retryAfter }: ApiError) {
  if (code === 'wrong_credentials') return 'The email address or password is not correct.'
  if (code !== 'too_many_attempts') return 'We could not sign you in. Please try again.'
  return `Too many failed sign-ins. ${waitMessage(retryAfter)}`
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
        otherFailureMessage={signInFailure}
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
      if ((error as ApiError).code === 'signed_out') return onSignedOut()
      if ((error as ApiError).code === 'forbidden') await renewCsrfCookie().catch(() => {})
      setFailed(true)
      setBusy(false)
    }
  }

  return (
    <div className="sign-out">
      {failed && (
        <p className="error" role="alert">
          We could not sign you out. You are still signed in. Please try again.
        </p>
      )}
      <button ref={button} type="button" className="button secondary" disabled={busy} onClick={signOut}>
        {busy ? 'Signing out…' : 'Sign out'}
      </button>
    </div>
  )
}
