import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'
import { EditReminder } from './ReminderForm'

// Fake of GET /api/account, GET /api/reminders and GET and PUT /api/reminders/{id} as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const refused = (status: number, error: string, fields = {}) => () => reply(status, { error, fields })
type Input = { title: string; description: string; date: string; time: string; timeZone: string }

// 09:00 on 11 January in Jakarta.
const payRent = { id: 1, title: 'Pay rent', description: 'Transfer to owner' as string | null, dueAt: '2027-01-11T02:00:00Z' }

type Fake = { one?: () => Response | Promise<Response>; put?: (body: Input) => Response | Promise<Response> }

function server({ one, put }: Fake = {}, ...others: (typeof payRent)[]) {
  let stored = [payRent, ...others]
  const fetch = vi.fn<typeof globalThis.fetch>(async (path, init) => {
    if (path === '/api/account') return reply(200, { email: 'dewi@example.test' })
    const id = Number(String(path).match(/^\/api\/reminders\/(\d+)$/)?.[1])
    if (!id) return reply(200, { data: stored, meta: { total: stored.length, limit: 100, offset: 0 } })
    const found = stored.find((r) => r.id === id)
    if (init?.method !== 'PUT') {
      if (one) return one()
      return found ? reply(200, found) : refused(404, 'not_found')()
    }
    const body = JSON.parse(String(init.body)) as Input
    if (put) return put(body)
    const next = { ...found!, title: body.title, description: body.description || null }
    stored = stored.map((r) => (r.id === id ? next : r))
    return reply(200, next)
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}
const calls = (fetch: ReturnType<typeof server>, method: string) =>
  fetch.mock.calls.filter(([, init]) => init?.method === method)

// Node reads TZ again on every change.
beforeEach(() => {
  window.history.replaceState(null, '', '/reminders/1')
  vi.stubEnv('TZ', 'Asia/Jakarta')
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
  vi.restoreAllMocks()
})

const input = (label: string) => screen.getByLabelText(label) as HTMLInputElement
const values = () => ['Title', 'Description (optional)', 'Date', 'Time'].map((label) => input(label).value)
const heading = (name: string) => screen.findByRole('heading', { level: 1, name })
const save = () => screen.getByRole('button', { name: /sav/i }) as HTMLButtonElement

async function open() {
  const user = userEvent.setup()
  render(<App />)
  await screen.findByLabelText('Title')
  return user
}

test('the list leads to the form, filled with the current values; each link names its reminder', async () => {
  window.history.replaceState(null, '', '/')
  server({}, { ...payRent, id: 2, dueAt: '2027-01-12T02:00:00Z' })
  const user = userEvent.setup()
  render(<App />)
  const links = await screen.findAllByRole('link', { name: /^Change Pay rent/ })
  expect(links).toHaveLength(2)
  expect(screen.getByRole('link', { name: /^Change Pay rent.*Jan 12/ })).toBe(links[1])
  expect(links[0]!.getAttribute('href')).toBe('/reminders/1')

  await user.click(links[0]!)
  expect(await heading('Change reminder')).toBeTruthy()
  await screen.findByLabelText('Title')
  expect(values()).toEqual(['Pay rent', 'Transfer to owner', '2027-01-11', '09:00'])
})

test.each([
  ['Asia/Tokyo', '2027-01-11', '11:00'],
  ['Asia/Kathmandu', '2027-01-11', '07:45'],
  ['America/New_York', '2027-01-10', '21:00'],
])('in %s the form shows the same moment there, whatever the language', async (zone, date, time) => {
  vi.stubEnv('TZ', zone)
  vi.spyOn(navigator, 'languages', 'get').mockReturnValue(['ar-EG'])
  server()
  await open()

  expect([input('Date').value, input('Time').value]).toEqual([date, time])
})

test('a reminder without a description opens with an empty one', async () => {
  server({ one: () => reply(200, { ...payRent, description: null }) })
  await open()

  expect(input('Description (optional)').value).toBe('')
})

test('a change that leaves date and time alone keeps the moment, sent in UTC', async () => {
  const fetch = server()
  const user = await open()
  await user.clear(input('Title'))
  await user.type(input('Title'), 'Pay bills')
  vi.stubEnv('TZ', 'Asia/Tokyo') // the phone moved while the form was open
  await user.click(save())

  expect(await screen.findByRole('heading', { level: 2, name: 'Pay bills' })).toBeTruthy()
  expect(window.location.pathname).toBe('/')
  const [[path, init]] = calls(fetch, 'PUT') as [[string, RequestInit]]
  expect(path).toBe('/api/reminders/1')
  expect(JSON.parse(String(init.body))).toEqual({
    title: 'Pay bills',
    description: 'Transfer to owner',
    date: '2027-01-11',
    time: '02:00',
    timeZone: 'UTC',
  })
})

// On 31 October 2027 Berlin's clocks go back, so 02:30 happens at 00:30 UTC and again at 01:30 UTC.
test.each(['00:30', '01:30'])('the title of a reminder at %s UTC, in a repeated hour, changes without moving it', async (utc) => {
  vi.stubEnv('TZ', 'Europe/Berlin')
  const fetch = server({ one: () => reply(200, { ...payRent, dueAt: `2027-10-31T${utc}:00Z` }) })
  const user = await open()
  expect([input('Date').value, input('Time').value]).toEqual(['2027-10-31', '02:30'])
  await user.type(input('Title'), ' now')
  await user.click(save())

  const [[, init]] = calls(fetch, 'PUT') as [[string, RequestInit]]
  expect(JSON.parse(String(init.body))).toMatchObject({ date: '2027-10-31', time: utc, timeZone: 'UTC' })
})

test.each([
  ['Date', '2027-01-12', { date: '2027-01-12', time: '09:00' }],
  ['Time', '10:30', { date: '2027-01-11', time: '10:30' }],
])('a changed %s is sent with the phone’s zone at saving', async (label, value, sent) => {
  const fetch = server()
  const user = await open()
  vi.stubEnv('TZ', 'Asia/Tokyo') // the phone moved while the form was open
  fireEvent.change(input(label), { target: { value } })
  await user.click(save())

  const [[, init]] = calls(fetch, 'PUT') as [[string, RequestInit]]
  expect(JSON.parse(String(init.body))).toMatchObject({ ...sent, timeZone: 'Asia/Tokyo' })
})

test('a page drawn again after the phone moved still keeps the moment of an untouched reminder', async () => {
  const fetch = server()
  const user = userEvent.setup()
  const view = render(<EditReminder id="1" />)
  await screen.findByLabelText('Title')
  vi.stubEnv('TZ', 'Asia/Tokyo')
  view.rerender(<EditReminder id="1" />)
  await user.click(save())

  const [[, init]] = calls(fetch, 'PUT') as [[string, RequestInit]]
  expect(JSON.parse(String(init.body))).toMatchObject({ date: '2027-01-11', time: '02:00', timeZone: 'UTC' })
})

test('Cancel changes nothing', async () => {
  const fetch = server()
  const user = await open()
  await user.clear(input('Title'))
  await user.type(input('Title'), 'Pay bills')
  await user.click(screen.getByRole('link', { name: 'Cancel' }))

  expect(await screen.findByRole('heading', { level: 2, name: 'Pay rent' })).toBeTruthy()
  expect(calls(fetch, 'PUT')).toHaveLength(0)
})

test('a past reminder opens, and saving it without a future time is refused at the date', async () => {
  server({
    one: () => reply(200, { ...payRent, dueAt: '2020-01-11T02:00:00Z' }),
    put: refused(400, 'invalid_input', { date: 'in_past' }),
  })
  const user = await open()
  expect(input('Date').value).toBe('2020-01-11')
  await user.type(input('Title'), ' now')
  await user.click(save())

  expect(input('Date').getAttribute('aria-invalid')).toBe('true')
  expect(screen.getByText('This time has passed. Choose a future date and time.')).toBeTruthy()
  expect(input('Title').value).toBe('Pay rent now')
  expect(window.location.pathname).toBe('/reminders/1')
})

test('when saving fails, what was typed stays', async () => {
  server({ put: refused(500, 'server_error') })
  const user = await open()
  await user.type(input('Title'), ' now')
  await user.click(save())

  expect(screen.getByRole('alert').textContent).toContain('We could not save your reminder.')
  expect(input('Title').value).toBe('Pay rent now')
})

async function expectNotFound(user: ReturnType<typeof userEvent.setup>) {
  expect((await screen.findByRole('alert')).textContent).toContain('This reminder was not found.')
  expect(screen.queryByLabelText('Title')).toBeNull()
  await user.click(screen.getByRole('link', { name: 'Back to your reminders' }))
  expect(window.location.pathname).toBe('/')
}

test.each(['/reminders/99', '/reminders/abc', '/reminders/1/more', '/reminders/99999999999999999999'])(
  'opening %s says the reminder was not found, with a way back',
  async (path) => {
    window.history.replaceState(null, '', path)
    // What the server may answer to a number it cannot hold.
    const fetch = server(path.length > 30 ? { one: refused(400, 'invalid_input') } : {})
    const user = userEvent.setup()
    render(<App />)

    await expectNotFound(user)
    expect(fetch.mock.calls.filter(([p]) => String(p).includes('abc') || String(p).includes('more'))).toHaveLength(0)
  },
)

test('a reminder deleted while the form was open is said to be gone on Save', async () => {
  server({ put: refused(404, 'not_found') })
  const user = await open()
  await user.click(save())
  await screen.findByRole('alert')
  expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }))

  await expectNotFound(user)
})

test('while the reminder loads this is said; if it fails, the user can try again or go back', async () => {
  let answer = refused(500, 'server_error')
  server({ one: () => answer() })
  const user = userEvent.setup()
  render(<App />)
  expect(await screen.findByText('Loading your reminder')).toBeTruthy()
  expect((await screen.findByRole('alert')).textContent).toContain('We could not load this reminder.')
  expect(screen.getByRole('link', { name: 'Back to your reminders' })).toBeTruthy()

  answer = () => reply(200, payRent)
  await user.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByLabelText('Title')).toBeTruthy()
  expect(screen.queryByRole('alert')).toBeNull()
  expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }))
})
