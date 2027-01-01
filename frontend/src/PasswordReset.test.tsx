import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

// Fake of the endpoints as CONTRACT.md describes them: a reset request gives 202 `{}`, a reset 204 and ends
// every session of that account.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const refused = (status: number, error: string, fields = {}) => () => reply(status, { error, fields })
const accepted = () => reply(202, {})
const done = () => new Response(null, { status: 204 })
const offline = () => Promise.reject(new TypeError('Failed to fetch'))
type Answer = () => Response | Promise<Response>

/** `session`: who is signed in on this phone; `own` is the account the link is for. */
function server({ post = done as Answer, session = 'none' as 'none' | 'own' | 'another' } = {}) {
  let signedIn = session !== 'none'
  const fetch = vi.fn<typeof globalThis.fetch>(async (_, init) => {
    if (init?.method === 'POST') {
      const answer = await post()
      if (answer.status === 204 && session === 'own') signedIn = false
      return answer
    }
    if (init?.method === 'DELETE') {
      signedIn = false
      return done()
    }
    return signedIn ? reply(200, { email: 'dewi@example.test' }) : refused(401, 'signed_out')()
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}
const posts = (fetch: ReturnType<typeof server>) =>
  fetch.mock.calls
    .filter(([, init]) => init?.method === 'POST')
    .map(([path, init]) => [path, JSON.parse(init!.body as string)])

beforeEach(() => {
  window.history.replaceState(null, '', '/')
  document.cookie = 'XSRF-TOKEN=test-token'
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

const heading = (name: string) => screen.findByRole('heading', { level: 1, name })
const input = (label: string) => screen.getByLabelText(label) as HTMLInputElement
const button = (name: RegExp) => screen.getByRole('button', { name }) as HTMLButtonElement
const sent =
  'If that email address has an account, we have sent it a link to set a new password. The link works once, for 1 hour.'

async function open(address: string, label: string) {
  const user = userEvent.setup()
  window.history.replaceState(null, '', address)
  render(<App />)
  await screen.findByLabelText(label)
  return user
}
const openForgot = () => open('/forgot-password', 'Email')

test.each(['dewi@example.test', 'nobody@example.test'])(
  'asking for a link for %s says the same, and nothing about the account',
  async (email) => {
    const fetch = server({ post: accepted })
    const user = await openForgot()
    expect(document.title).toBe('Forgot password - Reminders')
    expect([input('Email').type, input('Email').autocomplete]).toEqual(['email', 'username'])

    await user.type(input('Email'), `${email}{Enter}`)

    const message = await screen.findByText(sent)
    expect(screen.getByText('No email after a few minutes? Check your spam folder, or ask again in an hour.')).toBeTruthy()
    expect(document.activeElement).toBe(message.parentElement)
    expect(screen.queryByLabelText('Email')).toBeNull()
    expect(screen.getByRole('link', { name: 'Back to sign in' }).getAttribute('href')).toBe('/sign-in')
    expect(posts(fetch)).toEqual([['/api/password-reset-requests', { email }]])
  },
)

test('a malformed address is named at the field, as at sign-up', async () => {
  server({ post: refused(400, 'invalid_input', { email: 'not_valid' }) })
  const user = await openForgot()
  await user.type(input('Email'), 'dewi{Enter}')

  expect(await screen.findByText('Enter a valid email address, like a@example.com.')).toBeTruthy()
  expect(document.activeElement).toBe(input('Email'))
  expect(screen.queryByText(sent)).toBeNull()
})

test.each([
  ['the server fails', refused(500, 'server_error') as Answer],
  ['there is no connection', offline],
])('when %s, asking is not shown as sent and can be tried again', async (_, fail) => {
  let answer = fail
  server({ post: () => answer() })
  const user = await openForgot()
  await user.type(input('Email'), 'dewi@example.test{Enter}')

  expect((await screen.findByRole('alert')).textContent).toBe(
    'We could not send your request. Check your connection and try again.',
  )
  expect(screen.queryByText(sent)).toBeNull()
  expect(document.activeElement).toBe(button(/send link/i))

  answer = accepted
  await user.click(button(/send link/i))
  expect(await screen.findByText(sent)).toBeTruthy()
})

test('while asking, the button is disabled: one request', async () => {
  let release!: (reply: Response) => void
  const fetch = server({ post: () => new Promise((resolve) => (release = resolve)) })
  const user = await openForgot()
  await user.type(input('Email'), 'dewi@example.test')
  await user.dblClick(button(/send link/i))
  await user.type(input('Email'), '{Enter}')

  expect([button(/sending/i).disabled, button(/sending/i).textContent]).toEqual([true, 'Sending…'])
  await act(async () => release(accepted()))
  expect(posts(fetch)).toHaveLength(1)
})

const secret = 'tok3n-secret_value'
const resetAddress = `/reset-password#token=${secret}`
const openReset = () => open(resetAddress, 'New password')
const dead = 'This link does not work. It may already have been used, or it is more than 1 hour old.'
const incomplete = 'This link is not complete. Open the link in your email again, or ask for a new one.'
const notice = 'Your new password is set. Sign in with it.'
const address = () => window.location.pathname + window.location.search + window.location.hash
const save = () => button(/set password/i)

async function setPassword(user: ReturnType<typeof userEvent.setup>, password = 'correct horse') {
  await user.type(input('New password'), `${password}{Enter}`)
}

test('the token leaves the address and the history entry, and is kept for the form', async () => {
  const fetch = server()
  const logs = (['log', 'info', 'warn', 'error', 'debug'] as const).map((level) => vi.spyOn(console, level))
  const entries = window.history.length
  const user = await openReset()

  expect(address()).toBe('/reset-password')
  expect(window.history.length).toBe(entries)
  expect(document.title).toBe('Set a new password - Reminders')
  expect([input('New password').type, input('New password').autocomplete]).toEqual(['password', 'new-password'])
  expect(description(input('New password'))).toBe('At least 8 characters.')
  expect(document.body.innerHTML).not.toContain(secret)

  await setPassword(user)

  expect(posts(fetch)).toEqual([['/api/password-resets', { token: secret, password: 'correct horse' }]])
  expect(fetch.mock.calls.map(([path]) => path).join()).not.toContain(secret)
  expect(JSON.stringify([localStorage, sessionStorage, document.cookie, window.history.state])).not.toContain(secret)
  expect(logs.flatMap((log) => log.mock.calls).join()).not.toContain(secret)
  logs.forEach((log) => log.mockRestore())
})

test.each(['none', 'own'] as const)(
  'after the new password is set (signed in: %s) the user is at sign-in and told so',
  async (session) => {
    server({ session })
    const user = await openReset()
    await setPassword(user)

    expect(document.activeElement).toBe(await heading('Sign in'))
    expect(address()).toBe('/sign-in')
    expect(screen.getByRole('status').textContent).toBe(notice)

    // Said once: it is gone after leaving the page.
    await user.click(screen.getByRole('link', { name: 'Create an account' }))
    await user.click(screen.getByRole('link', { name: 'Sign in' }))
    expect(screen.queryByText(notice)).toBeNull()
  },
)

test('with another account signed in, the user is told, and signing out leads to sign-in', async () => {
  server({ session: 'another' })
  const user = await openReset()
  await setPassword(user)

  const told = await screen.findByText(
    'Your new password is set. This phone is still signed in with another account. To use the new password here, sign out, then sign in.',
  )
  expect(document.activeElement).toBe(told.parentElement)
  expect(screen.queryByLabelText('New password')).toBeNull()
  expect(screen.getByRole('link', { name: 'Go to the start page' }).getAttribute('href')).toBe('/')

  await user.click(button(/sign out/i))
  expect(await heading('Sign in')).toBeTruthy()
  expect(screen.getByRole('status').textContent).toBe(notice)
})

test.each([
  ['was used or is too old', refused(400, 'link_not_valid')],
  ['has a token the server cannot read', refused(400, 'invalid_input', { token: 'too_long' })],
])('a link that %s says so and offers a new one', async (_, answer) => {
  server({ post: answer })
  const user = await openReset()
  await setPassword(user)

  const message = await screen.findByText(dead)
  expect(document.activeElement).toBe(message.parentElement)
  expect(screen.queryByLabelText('New password')).toBeNull()

  await user.click(screen.getByRole('link', { name: 'Ask for a new link' }))
  expect(window.location.pathname).toBe('/forgot-password')
  expect(screen.getByLabelText('Email')).toBeTruthy()
})

test.each(['/reset-password', '/reset-password#token=', '/reset-password?token=x'])(
  '%s, a link without a token, says so and offers a new one',
  async (path) => {
    server()
    window.history.replaceState(null, '', path)
    render(<App />)

    expect(await screen.findByText(incomplete)).toBeTruthy()
    expect(screen.queryByLabelText('New password')).toBeNull()
    expect(screen.getByRole('link', { name: 'Ask for a new link' }).getAttribute('href')).toBe('/forgot-password')
  },
)

test('another link opened in the same tab takes the place of a dead one', async () => {
  const fetch = server()
  window.history.replaceState(null, '', '/reset-password')
  render(<App />)
  await screen.findByText(incomplete)

  // A change of the fragment alone does not load the page again.
  await act(async () => {
    window.location.hash = `token=${secret}`
    await new Promise((resolve) => window.addEventListener('hashchange', resolve, { once: true }))
  })
  expect(address()).toBe('/reset-password')
  await setPassword(userEvent.setup())
  expect(posts(fetch)).toEqual([['/api/password-resets', { token: secret, password: 'correct horse' }]])
})

test.each([
  ['', 'missing', 'Enter a password.'],
  ['short', 'too_short', 'Use at least 8 characters.'],
  ['x'.repeat(73), 'too_long', 'This password is too long. Use at most 72 characters, fewer with accented letters or emoji.'],
])('the password %j is refused with the text of sign-up (%s)', async (password, code, text) => {
  server({ post: refused(400, 'invalid_input', { password: code }) })
  const user = await openReset()
  if (password) await user.type(input('New password'), password)
  await user.click(save())

  expect(await screen.findByText(text)).toBeTruthy()
  expect(input('New password').getAttribute('aria-invalid')).toBe('true')
  expect(document.activeElement).toBe(input('New password'))
})

test.each([
  ['the server fails', refused(500, 'server_error') as Answer],
  ['there is no connection', offline],
  ['the CSRF cookie is stale', refused(403, 'forbidden') as Answer],
])('when %s, the password is not shown as set, and the same link can be tried again', async (_, fail) => {
  let answer = fail
  const fetch = server({ post: () => answer() })
  const user = await openReset()
  await setPassword(user)

  expect((await screen.findByRole('alert')).textContent).toBe(
    'We could not set your new password. Check your connection and try again.',
  )
  expect(address()).toBe('/reset-password')
  expect(document.activeElement).toBe(save())

  answer = done
  await user.click(save())
  expect(await heading('Sign in')).toBeTruthy()
  expect(posts(fetch).map(([, body]) => body.token)).toEqual([secret, secret])
})

test('while saving, the button is disabled: one request', async () => {
  let release!: (reply: Response) => void
  const fetch = server({ post: () => new Promise((resolve) => (release = resolve)) })
  const user = await openReset()
  await user.type(input('New password'), 'correct horse')
  await user.dblClick(save())
  await user.type(input('New password'), '{Enter}')

  expect([button(/saving/i).disabled, button(/saving/i).textContent]).toEqual([true, 'Saving…'])
  await act(async () => release(done()))
  expect(posts(fetch)).toHaveLength(1)
  await waitFor(() => expect(window.location.pathname).toBe('/sign-in'))
})

/** What a screen reader reads after the field's label. */
const description = (field: HTMLElement) =>
  (field.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent)
    .join(' ')
