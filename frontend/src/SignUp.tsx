import { useEffect, useRef, useState, type FormEvent } from 'react'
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

export function SignUp({ onSignedIn }: { onSignedIn: (account: Account) => void }) {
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
      onSignedIn(await api<Account>('/api/account', { method: 'POST', body }))
    } catch (error) {
      const refused = error as ApiError
      // A stale CSRF cookie: this sets a new one, or finds that another tab has signed in.
      if (refused.code === 'forbidden') await api<Account>('/api/account').then(onSignedIn, () => {})
      setFailure(refused)
      setBusy(false)
    }
  }

  return (
    <>
      {/* The server checks the fields and names every wrong one, so no browser bubbles. */}
      <form ref={form} className="card" noValidate onSubmit={submit}>
        <Field label="Email" name="email" type="email" autoComplete="username" required error={emailError} />
        <Field
          label="Password"
          name="password"
          type="password"
          autoComplete="new-password"
          required
          hint="At least 8 characters."
          error={passwordError}
        />
        {otherFailure && (
          <p className="error" role="alert">
            We could not create your account. Please try again.
          </p>
        )}
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Creating account…' : 'Create account'}
        </button>
      </form>
      <p>
        Already have an account? <Link to="/sign-in">Sign in</Link>
      </p>
    </>
  )
}
