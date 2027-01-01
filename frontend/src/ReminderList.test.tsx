import { act, cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'
import { readFileSync } from 'node:fs'

// Fake of GET /api/account and GET /api/reminders as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const reminder = (id: number, title: string, dueAt: string) => ({ id, title, description: null, dueAt })
type Reminder = ReturnType<typeof reminder>

const pageOf = (all: Reminder[], offset = 0) =>
  reply(200, { data: all.slice(offset, offset + 100), meta: { total: all.length, limit: 100, offset } })

function server(list: (offset: number) => Response | Promise<Response>) {
  const fetch = vi.fn<typeof globalThis.fetch>(async (path) => {
    const url = new URL(String(path), 'http://localhost')
    if (url.pathname === '/api/account') return reply(200, { email: 'dewi@example.test' })
    return list(Number(url.searchParams.get('offset') ?? 0))
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}

// Node reads TZ again on every change.
beforeEach(() => {
  window.history.replaceState(null, '', '/')
  vi.stubEnv('TZ', 'Asia/Jakarta')
  vi.useFakeTimers({ shouldAdvanceTime: true })
  vi.setSystemTime('2027-01-11T01:00:00Z') // Monday 08:00 in Jakarta
})
afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
  vi.restoreAllMocks()
})

// By element, not by role: role queries over 150 rows are very slow in jsdom.
const rows = () => [...document.querySelectorAll('li')]
const row = (title: string) => rows().find((li) => li.querySelector('h2')!.textContent === title)!
const time = (title: string) => row(title).querySelector('time')!
const open = async () => {
  render(<App />)
  await vi.waitFor(() => expect(rows().length).toBeGreaterThan(0))
}
const comeBack = () => act(() => void document.dispatchEvent(new Event('visibilitychange')))

const payRent = reminder(1, 'Pay rent', '2027-01-11T02:00:00Z')

test('the list shows title, date and time in the order of the server, in the phone’s time zone', async () => {
  server(() => pageOf([payRent, reminder(3, 'Call Mum', '2027-01-11T11:00:00Z'), reminder(2, 'Dentist', '2027-01-15T03:00:00Z')]))
  await open()

  expect(rows().map((li) => li.querySelector('h2')!.textContent)).toEqual(['Pay rent', 'Call Mum', 'Dentist'])
  expect(time('Pay rent').textContent).toMatch(/^Mon, Jan 11\D+9:00\sAM$/)
  expect(time('Dentist').textContent).toMatch(/^Fri, Jan 15\D+10:00\sAM$/)
  expect(time('Pay rent').dateTime).toBe('2027-01-11T02:00:00Z')
  expect(screen.getByRole('link', { name: 'New reminder' }).getAttribute('href')).toBe('/reminders/new')
  expect(screen.getByRole('button', { name: 'Sign out' })).toBeTruthy()
})

test('another year is named, and the phone’s language is used', async () => {
  server(() => pageOf([payRent, reminder(2, 'Passport', '2028-03-01T02:00:00Z')]))
  vi.spyOn(navigator, 'languages', 'get').mockReturnValue(['id-ID'])
  await open()

  expect(time('Pay rent').textContent).toMatch(/^Sen, 11 Jan\D+9\.00$/)
  expect(time('Passport').textContent).toMatch(/2028/)
  expect(time('Pay rent').textContent).not.toMatch(/2027/)
})

test('after the phone moves to another time zone, the list shows the same moment there', async () => {
  server(() => pageOf([payRent]))
  await open()
  vi.stubEnv('TZ', 'Asia/Tokyo')
  comeBack()

  expect(time('Pay rent').textContent).toMatch(/11:00\sAM/)
})

test('with no reminders there is a short message and a way to create one', async () => {
  server(() => pageOf([]))
  render(<App />)

  expect(await screen.findByText('You have no reminders yet.')).toBeTruthy()
  expect(screen.getByRole('link', { name: 'New reminder' }).getAttribute('href')).toBe('/reminders/new')
  expect(screen.queryByRole('list')).toBeNull()
})

test('a due reminder stays in the list, marked in words, from the second it is due', async () => {
  server(() => pageOf([reminder(9, 'Water plants', '2027-01-11T01:00:00Z'), payRent]))
  await open()
  expect(row('Water plants').textContent).toContain('Past')
  expect(row('Pay rent').textContent).not.toContain('Past')

  await act(() => vi.advanceTimersByTimeAsync(60 * 60 * 1000))
  expect(row('Pay rent').textContent).toContain('Past')
})

test('a page that comes back to the front marks what became due while it was away', async () => {
  server(() => pageOf([payRent]))
  await open()
  vi.setSystemTime('2027-01-11T02:05:00Z') // the clock moves, but no timer has run
  comeBack()

  expect(row('Pay rent').textContent).toContain('Past')
})

test('while the list loads this is said; if it fails, the user can try again', async () => {
  let answer = () => reply(500, { error: 'server_error', fields: {} })
  server(() => answer())
  const user = userEvent.setup()
  render(<App />)
  expect(await screen.findByText('Loading your reminders')).toBeTruthy()
  expect((await screen.findByRole('alert')).textContent).toContain('We could not load your reminders.')
  expect(screen.getByRole('button', { name: 'Sign out' })).toBeTruthy()

  answer = () => pageOf([payRent])
  await user.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByRole('list')).toBeTruthy()
  expect(screen.queryByRole('alert')).toBeNull()
  expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }))
})

// Due one minute apart, from the next day on.
const many = (count: number) =>
  Array.from({ length: count }, (_, i) =>
    reminder(i + 1, `Task ${i + 1}`, new Date(Date.UTC(2027, 0, 12, 0, i)).toISOString()),
  )
const more = () => screen.getByText(/show more/i, { selector: 'button' }) as HTMLButtonElement
const titles = () => rows().map((li) => li.querySelector('h2')!.textContent)

test('more than 100 reminders: Show more adds the rest, and moves to the first new one', async () => {
  const all = many(150)
  server((offset) => pageOf(all, offset))
  const user = userEvent.setup()
  await open()
  expect(rows()).toHaveLength(100)

  await user.click(more())
  expect(titles()).toEqual(all.map((r) => r.title))
  expect(document.activeElement).toBe(row('Task 101'))
  expect(screen.queryByText(/show more/i)).toBeNull()
})

test.each([
  ['a reminder was added', (all: Reminder[]) => [reminder(999, 'New one', '2027-01-11T05:00:00Z'), ...all]],
  ['reminders were deleted', (all: Reminder[]) => all.slice(3)],
])('when %s in between, Show more repeats no row and skips none', async (_, change) => {
  let all = many(150)
  server((offset) => pageOf(all, offset))
  const user = userEvent.setup()
  await open()
  all = change(all)

  await user.click(more())
  expect(new Set(titles()).size).toBe(titles().length)
  for (const { title } of all.filter((r) => r.id !== 999)) expect(titles()).toContain(title)
})

test('while more loads, the button says so and cannot be used', async () => {
  const all = many(101)
  server((offset) => (offset ? new Promise<Response>(() => {}) : pageOf(all, offset)))
  const user = userEvent.setup()
  await open()

  const button = more()
  await user.click(button)
  expect([button.textContent, button.disabled]).toEqual(['Loading…', true])
})

test('when loading more fails, the rows stay and the user can try again', async () => {
  const all = many(101)
  let broken = true
  server((offset) => (offset && broken ? reply(500, { error: 'server_error', fields: {} }) : pageOf(all, offset)))
  const user = userEvent.setup()
  await open()

  await user.click(more())
  expect(screen.getByRole('alert').textContent).toContain('We could not load more reminders.')
  expect(rows()).toHaveLength(100)
  expect(document.activeElement).toBe(more())

  broken = false
  await user.click(more())
  expect(rows()).toHaveLength(101)
  expect(screen.queryByRole('alert')).toBeNull()
})

test('the link that looks like a button is matched by the hover and press rules', async () => {
  server((offset) => pageOf(many(1), offset))
  await open()
  const link = screen.getByRole('link', { name: 'New reminder' })
  const css = String(readFileSync('src/index.css', 'utf8'))

  for (const state of [':hover', ':active']) {
    const rules = [...css.matchAll(new RegExp(`^(\\.button${state}[^,{]*?)\\s*\\{`, 'gm'))].map((m) => m[1]!)
    expect(rules.length).toBeGreaterThan(0)
    for (const rule of rules) expect(link.matches(rule.replace(state, ''))).toBe(true)
  }
})
