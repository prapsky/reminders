import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

// Fake of GET /api/account, GET /api/reminders and DELETE /api/reminders/{id} as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const refused = (status: number, error: string) => () => reply(status, { error, fields: {} })
const reminder = (id: number, title: string, dueAt: string) => ({ id, title, description: null, dueAt })

const payRent = reminder(1, 'Pay rent', '2027-01-11T02:00:00Z')
const dentist = reminder(2, 'Dentist', '2027-01-15T03:00:00Z')

function server(all = [payRent, dentist], remove?: () => Response | Promise<Response>) {
  let stored = all
  const fetch = vi.fn<typeof globalThis.fetch>(async (path, init) => {
    const url = new URL(String(path), 'http://localhost')
    if (url.pathname === '/api/account') return reply(200, { email: 'dewi@example.test' })
    if (init?.method === 'DELETE') {
      if (remove) return remove()
      stored = stored.filter((r) => url.pathname !== `/api/reminders/${r.id}`)
      return new Response(null, { status: 204 })
    }
    const offset = Number(url.searchParams.get('offset') ?? 0)
    return reply(200, { data: stored.slice(offset, offset + 100), meta: { total: stored.length, limit: 100, offset } })
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}
const deletes = (fetch: ReturnType<typeof server>) => fetch.mock.calls.filter(([, init]) => init?.method === 'DELETE')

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
})

// By element, not by role: role queries over 150 rows are very slow in jsdom.
const rows = () => [...document.querySelectorAll('li')]
const titles = () => rows().map((li) => li.querySelector('h2')!.textContent)
const row = (title: string) => rows().find((li) => li.querySelector('h2')!.textContent === title)!
const rowDelete = (title: string) => row(title).querySelector<HTMLButtonElement>('button.delete')!
const dialog = () => screen.getByRole('dialog')
const confirm = () => within(dialog()).getByRole('button', { name: 'Delete' })
const announced = () => screen.getAllByRole('status').map((s) => s.textContent).join('')

async function open() {
  const user = userEvent.setup()
  render(<App />)
  await vi.waitFor(() => expect(rows().length).toBeGreaterThan(0))
  return user
}
async function remove(user: ReturnType<typeof userEvent.setup>, title: string) {
  await user.click(rowDelete(title))
  await user.click(confirm())
}

test('Delete asks first, naming the reminder; after confirming it leaves the list', async () => {
  const fetch = server()
  const user = await open()
  await user.click(screen.getByRole('button', { name: /^Delete Pay rent.*Jan 11.*9:00/ }))

  expect(dialog().textContent).toMatch(/Pay rent.*Mon, Jan 11.*9:00.*cannot be undone/)
  expect(document.activeElement).toBe(within(dialog()).getByRole('button', { name: 'Cancel' }))
  expect(deletes(fetch)).toHaveLength(0)

  await user.click(confirm())
  expect(titles()).toEqual(['Dentist'])
  expect(deletes(fetch).map(([path]) => path)).toEqual(['/api/reminders/1'])
  expect(screen.queryByRole('dialog')).toBeNull()
  expect(announced()).toMatch(/Pay rent.*Jan 11.*deleted/)
  expect(document.activeElement).toBe(row('Dentist'))
})

test.each([
  ['Cancel', (user: ReturnType<typeof userEvent.setup>) => user.click(within(dialog()).getByRole('button', { name: 'Cancel' }))],
  ['Escape', (user: ReturnType<typeof userEvent.setup>) => user.keyboard('{Escape}')],
  ['Enter at once', (user: ReturnType<typeof userEvent.setup>) => user.keyboard('{Enter}')],
])('%s does not delete, and goes back to the button', async (_, dismiss) => {
  const fetch = server()
  const user = await open()
  await user.click(rowDelete('Pay rent'))
  await dismiss(user)

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(titles()).toEqual(['Pay rent', 'Dentist'])
  expect(deletes(fetch)).toHaveLength(0)
  expect(document.activeElement).toBe(rowDelete('Pay rent'))
})

test('a past reminder can be deleted', async () => {
  server([reminder(9, 'Water plants', '2027-01-10T01:00:00Z'), payRent])
  const user = await open()
  expect(row('Water plants').textContent).toContain('Past')
  await remove(user, 'Water plants')

  expect(titles()).toEqual(['Pay rent'])
})

test('of two with the same title and time only the chosen one goes; after the last row, focus moves up', async () => {
  const fetch = server([payRent, { ...payRent, id: 2 }])
  const user = await open()
  await user.click(rows()[1]!.querySelector<HTMLButtonElement>('button.delete')!)
  await user.click(confirm())

  expect(rows().map((li) => li.dataset.id)).toEqual(['1'])
  expect(deletes(fetch).map(([path]) => path)).toEqual(['/api/reminders/2'])
  expect(document.activeElement).toBe(rows()[0])
})

test('deleting the last reminder shows the empty message', async () => {
  server([payRent])
  const user = await open()
  await remove(user, 'Pay rent')

  expect(screen.getByText('You have no reminders yet.')).toBeTruthy()
  expect(announced()).toMatch(/Pay rent.*deleted/)
  expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }))
})

test('a reminder already deleted elsewhere leaves the list too', async () => {
  server([payRent, dentist], refused(404, 'not_found'))
  const user = await open()
  await remove(user, 'Pay rent')

  expect(titles()).toEqual(['Dentist'])
  expect(screen.queryByRole('alert')).toBeNull()
})

test.each([
  ['the server fails', refused(500, 'server_error')],
  ['the CSRF cookie is stale', refused(403, 'forbidden')],
  ['there is no connection', () => Promise.reject(new TypeError('offline'))],
])('when %s the row stays, this is said at it, and it can be tried again', async (name, fail) => {
  let answer: () => Response | Promise<Response> = fail
  const fetch = server([payRent, dentist], () => answer())
  const user = await open()
  const accountCalls = () => fetch.mock.calls.filter(([path]) => path === '/api/account').length
  const before = accountCalls()
  await remove(user, 'Pay rent')

  expect(titles()).toEqual(['Pay rent', 'Dentist'])
  expect(within(row('Pay rent')).getByRole('alert').textContent).toBe(
    'We could not confirm that this reminder was deleted. Please try again.',
  )
  expect(document.activeElement).toBe(rowDelete('Pay rent'))
  // A new CSRF cookie is fetched only when the old one was refused.
  expect(accountCalls() - before).toBe(name.includes('CSRF') ? 1 : 0)

  answer = () => new Response(null, { status: 204 })
  await remove(user, 'Pay rent')
  expect(titles()).toEqual(['Dentist'])
  expect(screen.queryByRole('alert')).toBeNull()
})

test('while deleting, the button says so and cannot be used again: one request', async () => {
  let done!: (reply: Response) => void
  const fetch = server([payRent, dentist], () => new Promise((resolve) => (done = resolve)))
  const user = await open()
  await user.click(rowDelete('Pay rent'))
  await user.dblClick(confirm())
  expect(rowDelete('Pay rent').disabled).toBe(true)
  expect(rowDelete('Pay rent').textContent).toBe('Deleting…')
  await user.click(rowDelete('Pay rent'))
  expect(screen.queryByRole('dialog')).toBeNull()

  await act(async () => done(new Response(null, { status: 204 })))
  expect(deletes(fetch)).toHaveLength(1)
  expect(titles()).toEqual(['Dentist'])
})

test('when the session has ended, the user goes to sign-in', async () => {
  server([payRent], refused(401, 'signed_out'))
  const user = await open()
  await remove(user, 'Pay rent')

  expect(await screen.findByRole('heading', { level: 1, name: 'Sign in' })).toBeTruthy()
})

// Due one minute apart, from the next day on.
const many = (count: number) =>
  Array.from({ length: count }, (_, i) =>
    reminder(i + 1, `Task ${i + 1}`, new Date(Date.UTC(2027, 0, 12, 0, i)).toISOString()),
  )
const more = () => screen.getByText(/show more/i, { selector: 'button' })

test('after a delete, Show more still skips and repeats nothing', async () => {
  const all = many(150)
  server(all)
  const user = await open()
  await remove(user, 'Task 100')
  expect(document.activeElement).toBe(row('Task 99'))

  await user.click(more())
  expect(titles()).toEqual(all.map((r) => r.title).filter((title) => title !== 'Task 100'))
})

test('a page asked for before a delete does not bring the reminder back', async () => {
  const all = many(150)
  const fetch = server(all)
  const user = await open()
  const real = fetch.getMockImplementation()!
  let release!: () => void
  fetch.mockImplementation(async (path, init) => {
    const reply = await real(path, init)
    if (String(path).includes('offset')) await new Promise<void>((resolve) => (release = resolve))
    return reply
  })
  await user.click(more())
  await remove(user, 'Task 95')
  await act(async () => release())

  expect(titles()).toEqual(all.map((r) => r.title).filter((title) => title !== 'Task 95'))
})

test('when every shown row is deleted but more exist, Show more stays instead of the empty message', async () => {
  // The server says there is a second one, beyond this page.
  server([payRent])
  vi.mocked(fetch).mockImplementationOnce(async () => new Response('{"email":"dewi@example.test"}'))
  vi.mocked(fetch).mockImplementationOnce(async () => reply(200, { data: [payRent], meta: { total: 2, limit: 1, offset: 0 } }))
  const user = await open()
  await remove(user, 'Pay rent')

  expect(screen.queryByText('You have no reminders yet.')).toBeNull()
  expect(document.activeElement).toBe(more())
})
