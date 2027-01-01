import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from './api'
import { App } from './App'

// Fake of the account endpoints as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const signedOut = () => reply(401, { error: 'signed_out', fields: {} })
const account = (status = 200) => reply(status, { email: 'dewi@example.test' })
const refused = (status: number, error: string, fields = {}) => () => reply(status, { error, fields })

const done = () => new Response(null, { status: 204 })

function server(
  post: () => Response | Promise<Response> = () => account(201),
  get: () => Response = signedOut,
  del: () => Response | Promise<Response> = done,
) {
  const fetch = vi.fn<typeof globalThis.fetch>(async (path, init) => {
    // The start page asks for the list; an empty one here (ReminderList.test.tsx covers the rest).
    if (path === '/api/reminders') return reply(200, { data: [], meta: { total: 0, limit: 100, offset: 0 } })
    return init?.method === 'POST' ? post() : init?.method === 'DELETE' ? del() : get()
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}
const posts = (fetch: ReturnType<typeof server>) => fetch.mock.calls.filter(([, init]) => init?.method === 'POST')

beforeEach(() => window.history.replaceState(null, '', '/'))
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

const heading = (name: string) => screen.findByRole('heading', { level: 1, name })
const input = (label: string) => screen.getByLabelText(label) as HTMLInputElement
const button = () => screen.getByRole('button', { name: /creat/i }) as HTMLButtonElement

/** What a screen reader reads after the field's label. */
const description = (field: HTMLElement) =>
  (field.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent)
    .join(' ')

async function openSignUp(user = userEvent.setup()) {
  window.history.replaceState(null, '', '/sign-up')
  render(<App />)
  await screen.findByLabelText('Email')
  return user
}

async function openSignIn(user = userEvent.setup()) {
  window.history.replaceState(null, '', '/sign-in')
  render(<App />)
  await screen.findByLabelText('Email')
  return user
}

async function signIn(user: ReturnType<typeof userEvent.setup>, email: string, password: string) {
  if (email) await user.type(input('Email'), email)
  if (password) await user.type(input('Password'), password)
  await user.click(screen.getByRole('button', { name: /sign/i }))
}

async function submit(user: ReturnType<typeof userEvent.setup>, email: string, password: string) {
  if (email) await user.type(input('Email'), email)
  if (password) await user.type(input('Password'), password)
  await user.click(button())
}

test('at start the app asks who is signed in; a visitor can go to sign-up and back', async () => {
  const fetch = server()
  const user = userEvent.setup()
  render(<App />)

  expect(screen.getByRole('status').textContent).toContain('Loading')
  expect(await heading('Sign in')).toBeTruthy()
  expect(fetch).toHaveBeenCalledWith('/api/account', expect.anything())
  expect(screen.getByRole('status').textContent).toBe('')

  await user.click(screen.getByRole('link', { name: 'Create an account' }))
  expect(window.location.pathname).toBe('/sign-up')
  // The new page is announced: focus is on its heading, and the tab is named after it.
  expect(document.activeElement).toBe(await heading('Create account'))
  expect(document.title).toBe('Create account - Reminders')

  window.history.back()
  expect(await heading('Sign in')).toBeTruthy()
  expect(window.location.pathname).toBe('/sign-in')
})

test.each(['/', '/reminders/new', '/reminders/7'])('a visitor who opens %s lands on /sign-in', async (path) => {
  server()
  window.history.replaceState(null, '', path)
  render(<App />)

  expect(await heading('Sign in')).toBeTruthy()
  expect(window.location.pathname).toBe('/sign-in')
  expect(document.title).toBe('Sign in - Reminders')
})

test.each(['/sign-up', '/forgot-password', '/reset-password'])('%s is open to a visitor', async (path) => {
  server()
  window.history.replaceState(null, '', path)
  render(<App />)

  await waitFor(() => expect(screen.getByRole('status').textContent).toBe(''))
  expect(window.location.pathname).toBe(path)
})

test('a signed-in user who opens /sign-in goes to the start page', async () => {
  server(undefined, () => account())
  window.history.replaceState(null, '', '/sign-in')
  render(<App />)

  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
  expect(window.location.pathname).toBe('/')
})

test('the sign-in form is ready for password managers and links to the other account pages', async () => {
  server()
  await openSignIn()

  expect([input('Email').type, input('Email').autocomplete]).toEqual(['email', 'username'])
  expect([input('Password').type, input('Password').autocomplete]).toEqual(['password', 'current-password'])
  expect(input('Email').form?.noValidate).toBe(true)
  expect(screen.getByRole('link', { name: 'Forgot your password?' }).getAttribute('href')).toBe('/forgot-password')
  expect(screen.getByRole('link', { name: 'Create an account' }).getAttribute('href')).toBe('/sign-up')
})

test('a returning user signs in and lands on the start page', async () => {
  const fetch = server(() => account(200))
  const user = await openSignIn()

  await signIn(user, 'dewi@example.test', 'abcd1234')

  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
  expect(window.location.pathname).toBe('/')
  expect(posts(fetch)).toHaveLength(1)
  expect(posts(fetch)[0][0]).toBe('/api/session')
  expect(posts(fetch)[0][1]?.body).toBe('{"email":"dewi@example.test","password":"abcd1234"}')
})

test('when the server cannot be reached, the user can try again with the keyboard', async () => {
  const fetch = server().mockRejectedValueOnce(new TypeError('Failed to fetch'))
  const user = userEvent.setup()
  render(<App />)

  expect((await screen.findByRole('alert')).textContent).toContain('cannot reach the server')
  await user.tab()
  expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Try again' }))
  await user.keyboard('{Enter}')

  expect(await heading('Sign in')).toBeTruthy()
  expect(screen.queryByRole('alert')).toBeNull()
  expect(document.activeElement).not.toBe(document.body)
  expect(fetch).toHaveBeenCalledTimes(2)
})

test('a signed-in user who opens /sign-up goes to the start page', async () => {
  server(undefined, () => account())
  window.history.replaceState(null, '', '/sign-up')
  render(<App />)

  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
  expect(window.location.pathname).toBe('/')
  expect(screen.queryByLabelText('Password')).toBeNull()
})

test('the form is ready for password managers and tells the password rule first', async () => {
  server()
  await openSignUp()

  expect([input('Email').type, input('Email').autocomplete]).toEqual(['email', 'username'])
  expect([input('Password').type, input('Password').autocomplete]).toEqual(['password', 'new-password'])
  expect(description(input('Password'))).toContain('At least 8 characters')
  expect(input('Email').form?.noValidate).toBe(true)
  expect(screen.getByRole('link', { name: 'Sign in' }).getAttribute('href')).toBe('/sign-in')
})

test('a new user creates an account and lands on the start page, signed in', async () => {
  const fetch = server()
  const user = await openSignUp()

  await submit(user, 'dewi@example.test', 'abcd1234')

  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
  expect(window.location.pathname).toBe('/')
  expect(posts(fetch)).toHaveLength(1)
  expect(posts(fetch)[0][0]).toBe('/api/account')
  expect(posts(fetch)[0][1]?.body).toBe('{"email":"dewi@example.test","password":"abcd1234"}')
})

test('the button is disabled while the request runs', async () => {
  let answer!: (response: Response) => void
  const fetch = server(() => new Promise<Response>((resolve) => (answer = resolve)))
  const user = await openSignUp()

  await submit(user, 'dewi@example.test', 'abcd1234')
  expect(button().disabled).toBe(true)
  await user.type(input('Password'), '{Enter}')
  expect(posts(fetch)).toHaveLength(1)

  answer(account(201))
  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
})

test.each([
  ['', 'abcd1234', 'Email', 'email', 'missing', 'Enter your email address.'],
  ['dewi', 'abcd1234', 'Email', 'email', 'not_valid', 'Enter a valid email address'],
  ['dewi@example.test', 'abcd1234', 'Email', 'email', 'too_long', 'up to 254 characters'],
  ['dewi@example.test', '', 'Password', 'password', 'missing', 'Enter a password.'],
  ['dewi@example.test', 'abcd123', 'Password', 'password', 'too_short', 'Use at least 8 characters.'],
  ['dewi@example.test', 'abcd1234', 'Password', 'password', 'too_long', 'This password is too long'],
])('email "%s", password "%s": the %s field says what is wrong (%s %s)', async (email, password, label, name, code, message) => {
  server(refused(400, 'invalid_input', { [name]: code }))
  const user = await openSignUp()

  await submit(user, email, password)

  await waitFor(() => expect(document.activeElement).toBe(input(label)))
  expect(input(label).getAttribute('aria-invalid')).toBe('true')
  expect(description(input(label))).toContain(message)
  const other = label === 'Email' ? 'Password' : 'Email'
  expect(input(other).getAttribute('aria-invalid')).toBeNull()
  expect([input('Email').value, input('Password').value]).toEqual([email, password])
  expect(button().disabled).toBe(false)
})

test('every wrong field is named at once, and focus goes to the first', async () => {
  server(refused(400, 'invalid_input', { password: 'missing', email: 'missing' }))
  const user = await openSignUp()

  await submit(user, '', '')

  await waitFor(() => expect(document.activeElement).toBe(input('Email')))
  expect(description(input('Email'))).toContain('Enter your email address.')
  expect(description(input('Password'))).toContain('Enter a password.')
})

test('an email address that has an account: the user is told to sign in, with a link', async () => {
  server(refused(409, 'email_taken'))
  const user = await openSignUp()

  await submit(user, 'Dewi@Example.test', 'abcd1234')

  await waitFor(() => expect(document.activeElement).toBe(input('Email')))
  expect(description(input('Email'))).toContain('already has an account. Sign in instead')
  expect(input('Email').value).toBe('Dewi@Example.test')
  await user.click(screen.getByRole('link', { name: 'Sign in instead' }))
  expect(window.location.pathname).toBe('/sign-in')
})

test.each([
  ['a server error', refused(500, 'server_error')],
  ['a refusal that names no field', refused(413, 'too_large')],
])('%s: the user is told, keeps what was typed and can try again', async (_name, failure) => {
  const post = vi.fn(() => account(201)).mockImplementationOnce(failure)
  server(post)
  const user = await openSignUp()

  await submit(user, 'dewi@example.test', 'abcd1234')

  expect((await screen.findByRole('alert')).textContent).toContain('could not create your account')
  expect(document.activeElement).toBe(button())
  expect([input('Email').value, input('Password').value]).toEqual(['dewi@example.test', 'abcd1234'])

  await user.keyboard('{Enter}')
  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
})

test('a refused CSRF token is fetched again, so that trying again can work', async () => {
  const fetch = server(refused(403, 'forbidden'))
  const user = await openSignUp()

  await submit(user, 'dewi@example.test', 'abcd1234')

  expect(await screen.findByRole('alert')).toBeTruthy()
  expect(fetch.mock.calls.filter(([, init]) => init?.method === 'GET')).toHaveLength(2)
})

const signInButton = () => screen.getByRole('button', { name: 'Sign in' }) as HTMLButtonElement

test('wrong email or password: one message, no field marked, and the user can try again', async () => {
  const post = vi.fn(() => account(200)).mockImplementationOnce(refused(401, 'wrong_credentials'))
  server(post)
  const user = await openSignIn()

  await signIn(user, 'dewi@example.test', 'wrong-password')

  expect((await screen.findByRole('alert')).textContent).toBe('The email address or password is not correct.')
  expect([input('Email').getAttribute('aria-invalid'), input('Password').getAttribute('aria-invalid')]).toEqual([null, null])
  expect([input('Email').value, input('Password').value]).toEqual(['dewi@example.test', 'wrong-password'])
  expect(document.activeElement).toBe(signInButton())
  expect(window.location.pathname).toBe('/sign-in')

  await user.keyboard('{Enter}')
  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
})

test.each([
  ['900', 'Try again in 15 minutes.'],
  ['61', 'Try again in 2 minutes.'],
  ['30', 'Try again in 1 minute.'],
  [undefined, 'Wait a while, then try again.'],
])('too many attempts, Retry-After %s: the user is told how long to wait', async (seconds, message) => {
  server(
    () =>
      new Response(JSON.stringify({ error: 'too_many_attempts', fields: {} }), {
        status: 429,
        headers: seconds ? { 'Retry-After': seconds } : {},
      }),
  )
  const user = await openSignIn()

  await signIn(user, 'dewi@example.test', 'abcd1234')

  expect((await screen.findByRole('alert')).textContent).toBe(`Too many failed sign-ins. ${message}`)
})

test.each([
  ['', 'abcd1234', 'Email', 'email', 'Enter your email address.'],
  ['dewi@example.test', '', 'Password', 'password', 'Enter a password.'],
])('sign-in with email "%s", password "%s": the %s field says it is missing', async (email, password, label, name, message) => {
  server(refused(400, 'invalid_input', { [name]: 'missing' }))
  const user = await openSignIn()

  await signIn(user, email, password)

  await waitFor(() => expect(document.activeElement).toBe(input(label)))
  expect(description(input(label))).toContain(message)
})

test('sign-in: a server error is told, and the button is disabled while a request runs', async () => {
  let answer!: (response: Response) => void
  const fetch = server(() => new Promise<Response>((resolve) => (answer = resolve)))
  const user = await openSignIn()

  await signIn(user, 'dewi@example.test', 'abcd1234')
  expect((screen.getByRole('button', { name: 'Signing in…' }) as HTMLButtonElement).disabled).toBe(true)
  await user.type(input('Password'), '{Enter}')
  expect(posts(fetch)).toHaveLength(1)

  answer(reply(500, { error: 'server_error', fields: {} }))
  expect((await screen.findByRole('alert')).textContent).toBe('We could not sign you in. Please try again.')
  expect(signInButton().disabled).toBe(false)
})

const ended = 'Your session has ended, so sign in again.'
const signedInServer = (del?: () => Response | Promise<Response>) => server(undefined, () => account(), del)
const signOutButton = () => screen.findByRole('button', { name: 'Sign out' }) as Promise<HTMLButtonElement>

test('a signed-in user signs out and lands on /sign-in; back does not return', async () => {
  const fetch = signedInServer()
  const user = userEvent.setup()
  render(<App />)

  await user.click(await signOutButton())

  expect(document.activeElement).toBe(await heading('Sign in'))
  expect(window.location.pathname).toBe('/sign-in')
  const sent = fetch.mock.calls.filter(([, init]) => init?.method === 'DELETE')
  expect(sent.map(([path]) => path)).toEqual(['/api/session'])
  expect(screen.queryByText(ended)).toBeNull()

  act(() => {
    window.history.pushState(null, '', '/')
    window.dispatchEvent(new PopStateEvent('popstate'))
  })
  expect(window.location.pathname).toBe('/sign-in')
})

test.each([
  ['a server error', refused(500, 'server_error')],
  ['a refused CSRF token', refused(403, 'forbidden')],
  [
    'no network',
    () => {
      throw new TypeError('Failed to fetch')
    },
  ],
])('sign-out fails (%s): the user is told they are still signed in, and can try again', async (_name, failure) => {
  const fetch = signedInServer(vi.fn(done).mockImplementationOnce(failure))
  const user = userEvent.setup()
  render(<App />)

  await user.click(await signOutButton())

  expect((await screen.findByRole('alert')).textContent).toContain('You are still signed in')
  expect(window.location.pathname).toBe('/')
  expect(document.activeElement).toBe(await signOutButton())
  const gets = fetch.mock.calls.filter(([path, init]) => init?.method === 'GET' && path === '/api/account')
  // A refused token is fetched again, so that trying again can work.
  expect(gets).toHaveLength(_name === 'a refused CSRF token' ? 2 : 1)

  await user.keyboard('{Enter}')
  expect(await heading('Sign in')).toBeTruthy()
})

test('sign-out when the session has already ended: the user lands on /sign-in', async () => {
  signedInServer(refused(401, 'signed_out'))
  const user = userEvent.setup()
  render(<App />)

  await user.click(await signOutButton())

  expect(await heading('Sign in')).toBeTruthy()
  // Signing out was the wish: nothing to explain.
  expect(screen.queryByText(ended)).toBeNull()
})

test('any later signed_out answer brings the user to /sign-in, which says why', async () => {
  signedInServer().mockImplementation(async (path) => (path === '/api/account' ? account() : signedOut()))
  window.history.replaceState(null, '', '/reminders/new')
  render(<App />)
  await waitFor(() => expect(screen.getByRole('status').textContent).toBe(''))

  // As any later page would: the caller gets the error, the app does the rest.
  await act(() => expect(api('/api/reminders')).rejects.toMatchObject({ code: 'signed_out' }))

  expect(await heading('Sign in')).toBeTruthy()
  expect(window.location.pathname).toBe('/sign-in')
  // In the region that stays mounted, so that a screen reader hears it.
  expect(screen.getByRole('status').textContent).toBe(ended)

  // A later answer of the same kind changes nothing; leaving the page ends it.
  await act(() => expect(api('/api/reminders')).rejects.toMatchObject({ code: 'signed_out' }))
  expect(screen.getByRole('status').textContent).toBe(ended)
  const user = userEvent.setup()
  await user.click(screen.getByRole('link', { name: 'Create an account' }))
  await user.click(screen.getByRole('link', { name: 'Sign in' }))
  expect(screen.queryByText(ended)).toBeNull()
})

const notPages = ['/nowhere', '/reminders', '/reminders/', '/reminders/abc', '/reminders/1/', '/reminders/1/more', '/sign-in/']

test.each([
  ['signed in', () => account()],
  ['signed out', signedOut],
])('an address that is no page says so and stays, %s', async (_name, get) => {
  for (const path of notPages) {
    const fetch = server(undefined, get)
    window.history.replaceState(null, '', path)
    render(<App />)

    // The link comes with the page, once the app knows who is signed in.
    const link = await screen.findByRole('link', { name: 'Go to the start page' })
    expect(link.getAttribute('href')).toBe('/')
    expect(screen.getByRole('heading', { level: 1 }).textContent, path).toBe('Page not found')
    expect(document.title).toBe('Page not found - Reminders')
    expect(window.location.pathname).toBe(path)
    expect(fetch.mock.calls.map(([asked]) => asked)).toEqual(['/api/account'])
    cleanup()
  }
})
