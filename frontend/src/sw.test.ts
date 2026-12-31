import { expect, test, vi } from 'vitest'
// The file the browser gets, run as it is against a stand-in for the worker's global scope.
import source from '../public/sw.js?raw'

type Handler = (event: object) => void

const origin = 'https://reminders.example.test'
const tab = (path: string) => ({ url: origin + path, focus: vi.fn(async () => {}) })

function worker(tabs: ReturnType<typeof tab>[] = []) {
  const handlers: Record<string, Handler> = {}
  const showNotification = vi.fn(async (_title: string, _options?: NotificationOptions) => {})
  // As `Clients`: without `includeUncontrolled`, a tab opened before this worker took over is left out.
  const matchAll = vi.fn(async (options?: { type?: string; includeUncontrolled?: boolean }) =>
    options?.type === 'window' && options.includeUncontrolled ? tabs : [],
  )
  const openWindow = vi.fn(async (_url: string) => null)
  const skipWaiting = vi.fn(async () => {})
  const self = {
    skipWaiting,
    clients: { matchAll, openWindow },
    addEventListener: (type: string, handler: Handler) => (handlers[type] = handler),
    registration: { showNotification },
  }
  new Function('self', source)(self)
  /** Dispatches an event, and waits as long as the worker asked the browser to keep it alive. */
  async function fire(type: string, event: object = {}) {
    const kept: Promise<unknown>[] = []
    handlers[type]?.({ ...event, waitUntil: (work: Promise<unknown>) => kept.push(work) })
    await Promise.all(kept)
  }
  return { fire, showNotification, openWindow, skipWaiting }
}

// As `PushMessageData`: `json()` parses the decrypted text.
const push = (text: string) => ({ data: { json: () => JSON.parse(text) as unknown } })

test('a push shows the title, the description and the tag', async () => {
  const { fire, showNotification } = worker()
  await fire('push', push('{"title":"Dentist","body":"Bring the card","tag":"7-1"}'))
  expect(showNotification.mock.calls).toEqual([['Dentist', { body: 'Bring the card', tag: '7-1' }]])
})

test('a push without a description shows the title only', async () => {
  const { fire, showNotification } = worker()
  await fire('push', push('{"title":"Dentist","tag":"7-1"}'))
  expect(showNotification.mock.calls).toEqual([['Dentist', { body: undefined, tag: '7-1' }]])
})

test('the worker stays alive until the notification is shown', async () => {
  const { fire, showNotification } = worker()
  let shown = () => {}
  showNotification.mockImplementation(() => new Promise<void>((resolve) => (shown = resolve)))
  let finished = false
  const event = fire('push', push('{"title":"Dentist","tag":"7-1"}')).then(() => (finished = true))
  await new Promise((resolve) => setTimeout(resolve))
  expect(finished).toBe(false)
  shown()
  await event
})

// Browsers withdraw the permission of a site whose push shows nothing.
test.each([
  ['no data', { data: null }],
  ['text that is not JSON', push('Dentist')],
  ['JSON null', push('null')],
  ['no title', push('{"body":"Bring the card"}')],
  ['a title that is not text', push('{"title":7}')],
])('a push with %s still shows a notification', async (_name, event) => {
  const { fire, showNotification } = worker()
  await fire('push', event)
  expect(showNotification.mock.calls).toEqual([['Reminders', { body: 'You have a reminder. Open the site to see it.' }]])
})

/** A tap on a notification, with anything a message could have smuggled into it. */
const click = () => ({ notification: { close: vi.fn(), data: { url: 'https://elsewhere.example.test/' } } })

test('a tap closes the notification and opens the site at / when no tab is open', async () => {
  const { fire, openWindow } = worker()
  const event = click()
  await fire('notificationclick', event)
  expect(event.notification.close).toHaveBeenCalled()
  expect(openWindow.mock.calls).toEqual([['/']])
})

// Without this, the browser may stop the worker before the site is open.
test('the worker stays alive until the tap has opened the site', async () => {
  const { fire, openWindow } = worker()
  let opened = () => {}
  openWindow.mockImplementation(() => new Promise<null>((resolve) => (opened = () => resolve(null))))
  let finished = false
  const event = fire('notificationclick', click()).then(() => (finished = true))
  await new Promise((resolve) => setTimeout(resolve))
  expect(finished).toBe(false)
  opened()
  await event
})

// The tab is not moved to `/`: that would throw away a half-written reminder.
test('a tap brings an open tab of the site to the front instead of opening one', async () => {
  const open = tab('/reminders/new')
  const { fire, openWindow } = worker([open])
  await fire('notificationclick', click())
  expect(open.focus).toHaveBeenCalled()
  expect(openWindow).not.toHaveBeenCalled()
})

test('a tap prefers the tab that already shows /', async () => {
  const [form, list] = [tab('/reminders/new'), tab('/')]
  const { fire } = worker([form, list])
  await fire('notificationclick', click())
  expect(list.focus).toHaveBeenCalled()
  expect(form.focus).not.toHaveBeenCalled()
})

// Without this, a changed worker waits until every tab of the site is closed.
test('a new version of the worker takes over at once', async () => {
  const { fire, skipWaiting } = worker()
  await fire('install')
  expect(skipWaiting).toHaveBeenCalled()
})
