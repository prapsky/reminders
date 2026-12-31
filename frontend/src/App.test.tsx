import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

// Fake of the account endpoints as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const signedOut = () => reply(401, { error: 'signed_out', fields: {} })
const account = (status = 200) => reply(status, { email: 'dewi@example.test' })
const refused = (status: number, error: string, fields = {}) => () => reply(status, { error, fields })

function server(post: () => Response | Promise<Response> = () => account(201), get: () => Response = signedOut) {
  const fetch = vi.fn<typeof globalThis.fetch>(async (_path, init) => (init?.method === 'POST' ? post() : get()))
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
  expect(await screen.findByText('Server status: ok')).toBeTruthy()
  expect(fetch).toHaveBeenCalledWith('/api/account', expect.anything())

  await user.click(screen.getByRole('link', { name: 'Create an account' }))
  expect(window.location.pathname).toBe('/sign-up')
  // The new page is announced: focus is on its heading, and the tab is named after it.
  expect(document.activeElement).toBe(await heading('Create account'))
  expect(document.title).toBe('Create account - Reminders')

  window.history.back()
  expect(await screen.findByText('Server status: ok')).toBeTruthy()
  expect(window.location.pathname).toBe('/')
})

test('when the server cannot be reached, the user can try again with the keyboard', async () => {
  const fetch = server().mockRejectedValueOnce(new TypeError('Failed to fetch'))
  const user = userEvent.setup()
  render(<App />)

  expect((await screen.findByRole('alert')).textContent).toContain('cannot reach the server')
  await user.tab()
  expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Try again' }))
  await user.keyboard('{Enter}')

  expect(await screen.findByText('Server status: ok')).toBeTruthy()
  expect(screen.queryByRole('alert')).toBeNull()
  expect(document.activeElement).not.toBe(document.body)
  expect(fetch).toHaveBeenCalledTimes(2)
})

test('a signed-in user who opens /sign-up goes to the start page', async () => {
  server(undefined, () => account())
  window.history.replaceState(null, '', '/sign-up')
  render(<App />)

  expect(await screen.findByText('You are signed in.')).toBeTruthy()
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

  expect(await screen.findByText('You are signed in.')).toBeTruthy()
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
  expect(await screen.findByText('You are signed in.')).toBeTruthy()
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
  expect(await screen.findByText('You are signed in.')).toBeTruthy()
})

test('a refused CSRF token is fetched again, so that trying again can work', async () => {
  const fetch = server(refused(403, 'forbidden'))
  const user = await openSignUp()

  await submit(user, 'dewi@example.test', 'abcd1234')

  expect(await screen.findByRole('alert')).toBeTruthy()
  expect(fetch.mock.calls.filter(([, init]) => init?.method === 'GET')).toHaveLength(2)
})
