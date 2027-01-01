import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

// Fake of the endpoints as CONTRACT.md describes them: DELETE /api/account gives 204 and ends the session.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const refused = (status: number, error: string) => () => reply(status, { error, fields: {} })
const done = () => new Response(null, { status: 204 })
const payRent = { id: 1, title: 'Pay rent', description: null, dueAt: '2027-01-11T02:00:00Z' }

function server(remove: () => Response | Promise<Response> = done) {
  let signedIn = true
  const fetch = vi.fn<typeof globalThis.fetch>(async (path, init) => {
    if (init?.method === 'DELETE' && path === '/api/account') {
      const answer = await remove()
      if (answer.status === 204 || answer.status === 401) signedIn = false
      return answer
    }
    if (!signedIn) return refused(401, 'signed_out')()
    if (path === '/api/account') return reply(200, { email: 'dewi@example.test' })
    return reply(200, { data: [payRent], meta: { total: 1, limit: 100, offset: 0 } })
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}
const deletes = (fetch: ReturnType<typeof server>) => fetch.mock.calls.filter(([, init]) => init?.method === 'DELETE')

beforeEach(() => {
  window.history.replaceState(null, '', '/')
  document.cookie = 'XSRF-TOKEN=test-token'
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

type User = ReturnType<typeof userEvent.setup>
const opener = () => screen.getByRole('button', { name: /delet.*account/i }) as HTMLButtonElement
const dialog = () => screen.getByRole('dialog')
const inDialog = (name: string) => within(dialog()).getByRole('button', { name })
const signInHeading = () => screen.findByRole('heading', { level: 1, name: 'Sign in' })

async function open() {
  const user = userEvent.setup()
  render(<App />)
  await screen.findByText('Pay rent')
  return user
}
async function remove(user: User) {
  await user.click(opener())
  await user.click(inDialog('Delete account'))
}

test('Delete account asks first; after confirming the user is at sign-in and Back brings nothing back', async () => {
  // Another page of the account is in the browser's history.
  window.history.replaceState(null, '', '/reminders/new')
  window.history.pushState(null, '', '/')
  const fetch = server()
  const user = await open()
  await user.click(opener())

  expect(dialog().textContent).toContain(
    'Your account and all your reminders will be deleted for good. They cannot be restored.',
  )
  expect(document.activeElement).toBe(inDialog('Cancel'))
  expect(deletes(fetch)).toHaveLength(0)

  await user.click(inDialog('Delete account'))
  expect(document.activeElement).toBe(await signInHeading())
  expect(window.location.pathname).toBe('/sign-in')
  expect(screen.queryByText('Pay rent')).toBeNull()
  expect(screen.queryByRole('dialog')).toBeNull()
  expect(screen.getByRole('status').textContent).toBe('')
  expect(deletes(fetch).map(([path, init]) => [path, new Headers(init?.headers).get('X-XSRF-TOKEN')])).toEqual([
    ['/api/account', 'test-token'],
  ])

  await act(async () => {
    const back = new Promise((resolve) => window.addEventListener('popstate', resolve, { once: true }))
    window.history.back()
    await back
  })
  expect(window.location.pathname).toBe('/sign-in')
  expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Sign in')
  expect(screen.queryByText('Pay rent')).toBeNull()
})

test.each([
  ['the session ended meanwhile', refused(401, 'signed_out'), 'Your session has ended, so sign in again.'],
  [
    'the account was deleted but the reply was lost',
    (() => {
      throw new TypeError('Failed to fetch')
    }) as () => Response,
    '',
  ],
])('when %s, the user ends at sign-in', async (_, answer, said) => {
  let gone = false
  const fetch = server(() => {
    gone = true
    return answer()
  })
  const real = fetch.getMockImplementation()!
  // After a lost reply the server no longer knows the session.
  fetch.mockImplementation(async (path, init) =>
    gone && init?.method !== 'DELETE' ? refused(401, 'signed_out')() : real(path, init),
  )
  const user = await open()
  await remove(user)

  expect(await signInHeading()).toBeTruthy()
  expect(screen.queryByText('Pay rent')).toBeNull()
  expect(screen.getByRole('status').textContent).toBe(said)
})

test.each([
  ['Cancel', (user: User) => user.click(inDialog('Cancel'))],
  ['Escape', (user: User) => user.keyboard('{Escape}')],
  ['Enter at once', (user: User) => user.keyboard('{Enter}')],
])('%s does not delete, and goes back to the button', async (_, dismiss) => {
  const fetch = server()
  const user = await open()
  // By keyboard alone.
  opener().focus()
  await user.keyboard('{Enter}')
  await dismiss(user)

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(deletes(fetch)).toHaveLength(0)
  expect(screen.getByText('Pay rent')).toBeTruthy()
  expect(document.activeElement).toBe(opener())
})

test.each([
  ['the server fails', refused(500, 'server_error')],
  ['the CSRF cookie is stale', refused(403, 'forbidden')],
  ['there is no connection', () => Promise.reject(new TypeError('offline'))],
])('when %s the account stays, the user is told, and can try again', async (_, fail) => {
  let answer: () => Response | Promise<Response> = fail
  const fetch = server(() => answer())
  const user = await open()
  const accountGets = () => fetch.mock.calls.filter(([path, init]) => path === '/api/account' && init?.method === 'GET')
  const before = accountGets().length
  await remove(user)

  expect((await screen.findByRole('alert')).textContent).toBe(
    'We could not delete your account. It is still here. Please try again.',
  )
  expect(window.location.pathname).toBe('/')
  expect(screen.getByText('Pay rent')).toBeTruthy()
  expect(document.activeElement).toBe(opener())
  // This is what sets a new CSRF cookie.
  expect(accountGets().length - before).toBe(1)

  answer = done
  await remove(user)
  expect(await signInHeading()).toBeTruthy()
  expect(screen.queryByRole('alert')).toBeNull()
})

test('while deleting, the button says so and cannot be used again: one request', async () => {
  let release!: (reply: Response) => void
  const fetch = server(() => new Promise((resolve) => (release = resolve)))
  const user = await open()
  await user.click(opener())
  await user.dblClick(inDialog('Delete account'))

  expect(screen.queryByRole('dialog')).toBeNull()
  expect(opener().disabled).toBe(true)
  expect(opener().textContent).toBe('Deleting account…')
  await user.dblClick(opener())
  expect(screen.queryByRole('dialog')).toBeNull()

  await act(async () => release(done()))
  expect(deletes(fetch)).toHaveLength(1)
  expect(await signInHeading()).toBeTruthy()
})
