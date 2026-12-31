import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

// Fake of the endpoints as CONTRACT.md describes them.
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const done = () => new Response(null, { status: 204 })

function server() {
  const saved: unknown[] = []
  const fetch = vi.fn<typeof globalThis.fetch>(async (path, init) => {
    const url = String(path)
    if (url === '/api/account') return reply(200, { email: 'dewi@example.test' })
    if (url === '/api/session' && init?.method === 'DELETE') return done()
    if (url === '/api/session') return reply(200, { email: 'budi@example.test' })
    if (url === '/api/push-key') return reply(200, { publicKey: KEY })
    if (url === '/api/phone') return done()
    if (url === '/api/reminders' && init?.method === 'POST') {
      saved.push({ id: 1, title: 'Dentist', description: null, dueAt: '2027-01-15T03:00:00Z' })
      return reply(201, saved[0])
    }
    return reply(200, { data: saved, meta: { total: saved.length, limit: 100, offset: 0 } })
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}

// The server's public key, and another one, as base64url.
const KEY = 'BAECAwQ_-w'
const OTHER_KEY = 'BAkJCQk'
const bytes = (key: string) => Uint8Array.from(atob(key.replaceAll('-', '+').replaceAll('_', '/')), (c) => c.charCodeAt(0)).buffer
const keys = { p256dh: 'a-public-key', auth: 'a-secret' }

/** A browser with web push, as far as the site uses it. */
function browser(permission: NotificationPermission, { subscribedWith }: { subscribedWith?: string } = {}) {
  const make = (key: string, endpoint: string) => ({
    options: { applicationServerKey: bytes(key) },
    toJSON: () => ({ endpoint, expirationTime: null, keys }),
    unsubscribe: vi.fn(async () => ((current = null), true)),
  })
  let current: ReturnType<typeof make> | null = subscribedWith ? make(subscribedWith, 'https://push.example.test/old') : null
  const old = current
  const subscribe = vi.fn(async (options: { userVisibleOnly: boolean; applicationServerKey: string }) => {
    // As a browser does: a second key is refused while the first subscription is there.
    if (current && current.options.applicationServerKey.byteLength !== bytes(options.applicationServerKey).byteLength)
      throw new DOMException('different key', 'InvalidStateError')
    return (current = make(options.applicationServerKey, 'https://push.example.test/new'))
  })
  const registration = { pushManager: { getSubscription: async () => current, subscribe } }
  const register = vi.fn(async () => registration)
  const notification = {
    permission,
    requestPermission: vi.fn(async () => (notification.permission = 'granted')),
  }
  vi.stubGlobal('Notification', notification)
  vi.stubGlobal('PushManager', class {})
  Object.defineProperty(navigator, 'serviceWorker', {
    configurable: true,
    value: { register, ready: Promise.resolve(registration) },
  })
  return { notification, subscribe, register, old }
}

/** What the site sent to PUT /api/phone. */
const sent = (fetch: ReturnType<typeof server>) =>
  fetch.mock.calls.filter(([path]) => path === '/api/phone').map(([, init]) => [init?.method, JSON.parse(String(init?.body))])
const put = (endpoint = 'https://push.example.test/new') => ['PUT', { endpoint, keys }]
/** The first PUT /api/phone fails. */
function failOnce(fetch: ReturnType<typeof server>, failure: () => Response) {
  const answer = fetch.getMockImplementation()!
  let failed = false
  fetch.mockImplementation(async (path, init) => {
    if (path !== '/api/phone' || failed) return answer(path, init)
    failed = true
    return failure()
  })
}
const allow = () => screen.findByRole('button', { name: 'Allow notifications' })
const turnedOn = () => screen.findByText(/Notifications are on/)

beforeEach(() => window.history.replaceState(null, '', '/'))
afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
  Reflect.deleteProperty(navigator, 'serviceWorker')
})

test.each([
  ['refused permission', () => browser('denied'), 'Notifications are blocked'],
  ['has no notification support', () => {}, 'This browser cannot show notifications'],
])('the browser %s: a reminder is saved, and the list warns that it will not notify', async (_name, setUp, warning) => {
  setUp()
  server()
  window.history.replaceState(null, '', '/reminders/new')
  const user = userEvent.setup()
  render(<App />)

  await user.type(await screen.findByLabelText('Title'), 'Dentist')
  await user.type(screen.getByLabelText('Date'), '2027-01-15')
  await user.type(screen.getByLabelText('Time'), '10:00')
  await user.click(screen.getByRole('button', { name: /save|create|add/i }))

  expect(await screen.findByRole('heading', { level: 2, name: 'Dentist' })).toBeTruthy()
  const told = screen.getByText(new RegExp(warning))
  expect(told.textContent).toContain('will not notify')
  expect(told.closest('[role=status]')).toBeTruthy()
})

test('permission is asked only after a tap; then the subscription made with the server’s key is sent', async () => {
  const { notification, subscribe, register } = browser('default')
  const fetch = server()
  const user = userEvent.setup()
  render(<App />)

  const button = await allow()
  expect(button.closest('[role=status]')!.textContent).toContain('will not notify')
  expect(notification.requestPermission).not.toHaveBeenCalled()
  expect(subscribe).not.toHaveBeenCalled()

  button.focus()
  await user.keyboard('{Enter}')

  const told = await turnedOn()
  expect(notification.requestPermission).toHaveBeenCalledTimes(1)
  expect(register).toHaveBeenCalledWith('/sw.js')
  expect(subscribe).toHaveBeenCalledWith({ userVisibleOnly: true, applicationServerKey: KEY })
  expect(sent(fetch)).toEqual([put()])
  expect(document.activeElement).toBe(told.closest('[role=status]'))
})

test.each([
  ['denied', 'Notifications are blocked'],
  ['default', 'until you allow notifications'],
] as const)('the question is answered with "%s": nothing is subscribed', async (answer, text) => {
  const { notification, subscribe } = browser('default')
  notification.requestPermission.mockImplementation(async () => (notification.permission = answer))
  const fetch = server()
  const user = userEvent.setup()
  render(<App />)

  await user.click(await allow())

  expect(await screen.findByText(new RegExp(text))).toBeTruthy()
  expect(subscribe).not.toHaveBeenCalled()
  expect(sent(fetch)).toEqual([])
})

test('already allowed: opening the site sends the existing subscription again, without asking or saying anything', async () => {
  const { notification, subscribe } = browser('granted', { subscribedWith: KEY })
  const fetch = server()
  window.history.replaceState(null, '', '/reminders/new')
  render(<App />)

  await waitFor(() => expect(sent(fetch)).toEqual([put('https://push.example.test/old')]))
  expect(notification.requestPermission).not.toHaveBeenCalled()
  expect(subscribe).not.toHaveBeenCalled()
  expect(screen.queryByText(/[Nn]otifications/)).toBeNull()
})

test('a subscription made with another server key is replaced', async () => {
  const { old } = browser('granted', { subscribedWith: OTHER_KEY })
  const fetch = server()
  render(<App />)

  await waitFor(() => expect(sent(fetch)).toEqual([put()]))
  expect(old!.unsubscribe).toHaveBeenCalledTimes(1)
})

test('sign out, then sign in as someone else: the subscription is sent again', async () => {
  browser('granted', { subscribedWith: KEY })
  const fetch = server()
  const user = userEvent.setup()
  render(<App />)
  await waitFor(() => expect(sent(fetch)).toHaveLength(1))

  await user.click(await screen.findByRole('button', { name: 'Sign out' }))
  await user.type(await screen.findByLabelText('Email'), 'budi@example.test')
  await user.type(screen.getByLabelText('Password'), 'abcd1234')
  await user.click(screen.getByRole('button', { name: 'Sign in' }))

  await waitFor(() => expect(sent(fetch)).toHaveLength(2))
})

test('a slow first subscription shows that the site is waiting', async () => {
  const { subscribe } = browser('default')
  let answer!: () => void
  const slow = subscribe.getMockImplementation()!
  subscribe.mockImplementation((options) => new Promise((resolve) => (answer = () => resolve(slow(options)))))
  server()
  const user = userEvent.setup()
  render(<App />)

  await user.click(await allow())

  expect(await screen.findByText(/Turning on notifications/)).toBeTruthy()
  expect(screen.queryByRole('button', { name: 'Allow notifications' })).toBeNull()
  await act(async () => answer())
  expect(await turnedOn()).toBeTruthy()
})

test.each([
  ['the push service', (b: ReturnType<typeof browser>) => b.subscribe.mockRejectedValueOnce(new DOMException('push', 'AbortError'))],
  ['the server', (_: unknown, fetch: ReturnType<typeof server>) => failOnce(fetch, () => reply(500, { error: 'server_error', fields: {} }))],
  [
    'the network',
    (_: unknown, fetch: ReturnType<typeof server>) =>
      failOnce(fetch, () => {
        throw new TypeError('Failed to fetch')
      }),
  ],
])('%s fails: the user is told and can try again', async (_name, breakIt) => {
  const fake = browser('default')
  const fetch = server()
  breakIt(fake, fetch)
  const user = userEvent.setup()
  render(<App />)

  await user.click(await allow())

  expect(await screen.findByText(/could not turn on notifications/)).toBeTruthy()
  const retry = screen.getByRole('button', { name: 'Try again' })
  expect(document.activeElement).toBe(retry)
  await user.keyboard('{Enter}')
  expect(await turnedOn()).toBeTruthy()
  expect(sent(fetch).at(-1)).toEqual(put())
})

test('a push service that never answers ends in a message, not in waiting for ever', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const { subscribe } = browser('granted')
  subscribe.mockImplementation(() => new Promise(() => {}))
  server()
  render(<App />)
  await screen.findByText(/Turning on notifications/)

  // A first subscription can take 45 seconds: the site must not give up early.
  await act(() => vi.advanceTimersByTimeAsync(60_000))
  expect(screen.queryByRole('button', { name: 'Try again' })).toBeNull()
  await act(() => vi.advanceTimersByTimeAsync(30_000))

  expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy()
})

test('signing out while the browser is still subscribing sends nothing', async () => {
  const { subscribe } = browser('granted')
  let answer!: () => void
  const slow = subscribe.getMockImplementation()!
  subscribe.mockImplementation((options) => new Promise((resolve) => (answer = () => resolve(slow(options)))))
  const fetch = server()
  const user = userEvent.setup()
  render(<App />)
  await screen.findByText(/Turning on notifications/)

  await user.click(screen.getByRole('button', { name: 'Sign out' }))
  await screen.findByLabelText('Email')
  await act(async () => answer())

  expect(sent(fetch)).toEqual([])
})
