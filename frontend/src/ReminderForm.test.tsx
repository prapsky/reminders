import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

// Fake of GET /api/account and GET and POST /api/reminders as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
type Input = { title: string; description: string; date: string; time: string; timeZone: string }
const saved = (body: Input) => reply(201, { id: 1, title: body.title, description: null, dueAt: '2027-01-11T02:00:00Z' })

function server(post: (body: Input) => Response | Promise<Response> = saved) {
  const stored: unknown[] = []
  const fetch = vi.fn<typeof globalThis.fetch>(async (path, init) => {
    if (path === '/api/account') return reply(200, { email: 'dewi@example.test' })
    if (init?.method !== 'POST') {
      return reply(200, { data: stored, meta: { total: stored.length, limit: 100, offset: 0 } })
    }
    const res = await post(JSON.parse(String(init.body)) as Input)
    if (res.ok) stored.push(await res.clone().json())
    return res
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}
const posts = (fetch: ReturnType<typeof server>) => fetch.mock.calls.filter(([, init]) => init?.method === 'POST')
const sent = (fetch: ReturnType<typeof server>) => JSON.parse(String(posts(fetch).at(-1)![1]!.body)) as Input

// Node reads TZ again on every change.
beforeEach(() => {
  window.history.replaceState(null, '', '/reminders/new')
  vi.stubEnv('TZ', 'Asia/Jakarta')
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
})

type User = ReturnType<typeof userEvent.setup>
const input = (label: string) => screen.getByLabelText(label) as HTMLInputElement
const save = () => screen.getByRole('button', { name: /sav/i }) as HTMLButtonElement
const heading = (name: string) => screen.findByRole('heading', { level: 1, name })

async function open() {
  const user = userEvent.setup()
  render(<App />)
  await screen.findByLabelText('Title')
  return user
}

async function fill(user: User, { title = 'Pay rent', description = '', date = '2027-01-11', time = '09:00' } = {}) {
  for (const [label, value] of [['Title', title], ['Description (optional)', description], ['Date', date], ['Time', time]]) {
    if (value) await user.type(input(label), value)
  }
}

/** What a screen reader reads after the field's label. */
const spoken = (field: HTMLElement) =>
  (field.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent)
    .join(' ')

test('a reminder with all fields is sent with the phone’s time zone, and then shown in the list', async () => {
  const fetch = server()
  const user = await open()
  expect(await heading('New reminder')).toBeTruthy()
  expect(input('Date').type).toBe('date')
  expect(input('Time').type).toBe('time')

  await fill(user, { description: 'Transfer to owner\nBefore noon' })
  vi.stubEnv('TZ', 'Asia/Tokyo') // the phone moved while the form was open
  await user.click(save())

  expect(await screen.findByRole('heading', { level: 2, name: 'Pay rent' })).toBeTruthy()
  expect(window.location.pathname).toBe('/')
  expect(sent(fetch)).toEqual({
    requestId: expect.stringMatching(/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/),
    title: 'Pay rent',
    description: 'Transfer to owner\nBefore noon',
    date: '2027-01-11',
    time: '09:00',
    timeZone: 'Asia/Tokyo',
  })
})

const refused = (status: number, error: string, fields = {}) => () => reply(status, { error, fields })
const typed = () => ['Title', 'Description (optional)', 'Date', 'Time'].map((label) => input(label).value)
const full = ['Pay rent', 'Transfer to owner', '2027-01-11', '09:00']

test.each([
  ['Title', 'title', 'missing', 'Enter a title.'],
  ['Title', 'title', 'too_long', 'Use at most 100 characters.'],
  ['Title', 'title', 'not_valid', 'Remove any unusual or invisible characters.'],
  ['Description (optional)', 'description', 'too_long', 'Use at most 1,000 characters.'],
  ['Description (optional)', 'description', 'not_valid', 'Remove any unusual or invisible characters.'],
  ['Date', 'date', 'missing', 'Enter a full date: day, month and year.'],
  ['Date', 'date', 'not_valid', 'Enter a date that exists.'],
  ['Date', 'date', 'in_past', 'This time has passed. Choose a future date and time.'],
  ['Time', 'time', 'missing', 'Enter a full time: hours and minutes.'],
  ['Time', 'time', 'not_valid', 'Enter a time that exists.'],
  ['Time', 'time', 'too_short', 'Check this field.'],
])('a refused %s (%s: %s) is pointed out at the field', async (label, field, code, message) => {
  server(refused(400, 'invalid_input', { [field]: code }))
  const user = await open()
  await fill(user, { description: 'Transfer to owner' })
  await user.click(save())

  expect(input(label).getAttribute('aria-invalid')).toBe('true')
  expect(spoken(input(label))).toContain(message)
  expect(document.activeElement).toBe(input(label))
  expect(document.querySelectorAll('[aria-invalid]')).toHaveLength(1)
  expect(screen.queryByRole('alert')).toBeNull()
  expect(typed()).toEqual(full)
})

test('empty fields are sent empty, and every one the server names is pointed out', async () => {
  const fetch = server(refused(400, 'invalid_input', { title: 'missing', date: 'missing', time: 'missing' }))
  const user = await open()
  await user.click(save())

  expect(sent(fetch)).toMatchObject({ title: '', description: '', date: '', time: '' })
  expect(document.querySelectorAll('[aria-invalid]')).toHaveLength(3)
  expect(document.activeElement).toBe(input('Title'))
})

test('long text is neither cut nor refused by the page: the server counts it', async () => {
  const fetch = server()
  const user = await open()
  const title = '🏠'.repeat(101)
  fireEvent.change(input('Title'), { target: { value: title } })
  expect(input('Title').maxLength).toBe(-1)
  await user.click(save())

  expect(sent(fetch).title).toBe(title)
})

test('a time with seconds is sent as hours and minutes', async () => {
  const fetch = server()
  const user = await open()
  await fill(user, { time: '' })
  fireEvent.change(input('Time'), { target: { value: '09:00:30' } })
  await user.click(save())

  expect(sent(fetch).time).toBe('09:00')
})

test.each([
  ['the server cannot save', refused(500, 'server_error'), 'We could not save your reminder.'],
  ['the server cannot be reached', () => Promise.reject(new TypeError('offline')), 'We could not save your reminder.'],
  ['the text is too large', refused(413, 'too_large'), 'Make the description shorter.'],
  ['the time zone is unknown', refused(400, 'invalid_input', { timeZone: 'not_valid' }), 'time zone'],
])('when %s, an error is shown and everything typed stays', async (_, post, message) => {
  server(post)
  const user = await open()
  await fill(user, { description: 'Transfer to owner' })
  await user.click(save())

  expect(screen.getByRole('alert').textContent).toContain(message)
  expect(typed()).toEqual(full)
  expect(window.location.pathname).toBe('/reminders/new')
  expect(save().disabled).toBe(false)
  expect(document.activeElement).toBe(save())
})

test('after a stale CSRF cookie the next try uses the new one', async () => {
  let stale = true
  const fetch = server((body) => (stale ? refused(403, 'forbidden')() : saved(body)))
  const user = await open()
  await fill(user)
  await user.click(save())
  expect(fetch.mock.calls.filter(([path]) => path === '/api/account')).toHaveLength(2)

  stale = false
  await user.click(save())
  expect(await screen.findByRole('heading', { level: 2, name: 'Pay rent' })).toBeTruthy()
})

test('a session that has ended leads to sign-in', async () => {
  server(refused(401, 'signed_out'))
  const user = await open()
  await fill(user)
  await user.click(save())

  expect(await heading('Sign in')).toBeTruthy()
})

test('while saving, a second tap or Enter saves nothing more', async () => {
  let finish = () => {}
  const fetch = server((body) => new Promise((resolve) => (finish = () => resolve(saved(body)))))
  const user = await open()
  await fill(user)
  await user.dblClick(save())
  await user.type(input('Title'), '{Enter}')

  expect(save().disabled).toBe(true)
  expect(posts(fetch)).toHaveLength(1)
  finish()
  expect(await screen.findByRole('heading', { level: 2, name: 'Pay rent' })).toBeTruthy()
})

test('Cancel goes back to the list without saving', async () => {
  const fetch = server()
  const user = await open()
  await fill(user)
  await user.click(screen.getByRole('link', { name: 'Cancel' }))

  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
  expect(posts(fetch)).toHaveLength(0)
  // The icon of the empty list is decoration only.
  expect(document.querySelector('svg')!.getAttribute('aria-hidden')).toBe('true')
})

test('a save that ends after the form was left moves nobody', async () => {
  let finish = () => {}
  server((body) => new Promise((resolve) => (finish = () => resolve(saved(body)))))
  const user = await open()
  await fill(user)
  await user.click(save())
  await user.click(screen.getByRole('link', { name: 'Cancel' }))
  await user.click(await screen.findByRole('link', { name: 'New reminder' }))
  await act(async () => finish())

  expect(window.location.pathname).toBe('/reminders/new')
})

test('a title that looks like code is shown as plain text, also after the site is opened again', async () => {
  server()
  const user = await open()
  await fill(user, { title: '<b>Rent</b> 🏠' })
  await user.click(save())
  expect((await screen.findByRole('heading', { level: 2 })).textContent).toBe('<b>Rent</b> 🏠')

  cleanup()
  render(<App />)
  expect((await screen.findByRole('heading', { level: 2 })).textContent).toBe('<b>Rent</b> 🏠')
  expect(document.querySelector('li b')).toBeNull()
})

test('one requestId for as long as the form is open, and another for the next form', async () => {
  let answer = () => reply(500, { error: 'server_error', fields: {} })
  const fetch = server(() => answer())
  const user = await open()
  await fill(user)
  await user.click(save())
  await screen.findByRole('alert')
  answer = () => reply(201, { id: 1, title: 'Pay rent', description: null, dueAt: '2027-01-11T02:00:00Z' })
  await user.click(save())

  await user.click(await screen.findByRole('link', { name: 'New reminder' }))
  await screen.findByLabelText('Title')
  await fill(user)
  await user.click(save())
  await screen.findByRole('heading', { level: 1, name: 'Reminders' })

  const ids = posts(fetch).map(([, init]) => (JSON.parse(String(init!.body)) as { requestId: string }).requestId)
  expect(ids).toHaveLength(3)
  expect(ids[1]).toBe(ids[0])
  expect(ids[2]).not.toBe(ids[0])
})
