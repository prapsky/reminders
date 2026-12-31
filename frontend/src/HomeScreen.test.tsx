import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'
import html from '../index.html?raw'
import manifest from '../public/manifest.json'

const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_6 like Mac OS X) AppleWebKit/605.1.15 Safari/604.1'
// iPadOS calls itself a Mac; only the touch screen tells them apart.
const MAC = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Safari/605.1.15'
const ANDROID = 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36'

/** What the browser says about itself. `standalone` is Apple's own: true when opened from the Home Screen. */
function device(userAgent: string, { standalone, touch = 5 }: { standalone?: boolean; touch?: number } = {}) {
  vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue(userAgent)
  Object.defineProperty(navigator, 'maxTouchPoints', { configurable: true, value: touch })
  Object.defineProperty(navigator, 'standalone', { configurable: true, value: standalone })
}

beforeEach(() => {
  window.history.replaceState(null, '', '/')
  vi.stubGlobal(
    'fetch',
    vi.fn(async (path: string) =>
      new Response(
        JSON.stringify(
          path === '/api/account' ? { email: 'dewi@example.test' } : { data: [], meta: { total: 0, limit: 100, offset: 0 } },
        ),
      ),
    ),
  )
})
afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  Reflect.deleteProperty(navigator, 'maxTouchPoints')
  Reflect.deleteProperty(navigator, 'standalone')
  Reflect.deleteProperty(navigator, 'serviceWorker')
})

// jsdom has no web push, as a Safari tab on an iPhone.
const card = async () => {
  render(<App />)
  await screen.findByRole('link', { name: /reminder/i })
}
const guide = () => screen.queryByRole('list', { name: 'Add this site to your Home Screen' })
const cannot = () => screen.queryByText(/This browser cannot show notifications/)

test.each([
  ['iPhone', 'iOS', IPHONE],
  ['iPad', 'iPadOS', MAC],
])('a Safari tab on %s explains how to add the site to the Home Screen', async (name, system, userAgent) => {
  device(userAgent, { standalone: false })
  await card()

  expect(screen.getByText(`Your reminders will not notify you yet. To get notifications on this ${name}:`)).toBeTruthy()
  expect([...guide()!.querySelectorAll('li')].map((li) => li.textContent)).toEqual([
    'In Safari, tap the Share button (a square with an arrow pointing up). If you do not see it, tap the three dots first.',
    'Tap Add to Home Screen. You may have to scroll down, or tap View More.',
    'Tap Add. If you see Open as Web App, leave it on.',
    'Open Reminders from its new icon, sign in, and allow notifications.',
  ])
  expect(screen.getByText(`This needs ${system} 16.4 or later. You can still save reminders here.`)).toBeTruthy()
  // One message, not two that contradict each other.
  expect(cannot()).toBeNull()
})

test.each([
  ['an Android phone', ANDROID, 5],
  ['a Mac', MAC, 0],
])('%s gets no Home Screen guide', async (_, userAgent, touch) => {
  device(userAgent, { touch })
  await card()

  expect(guide()).toBeNull()
  expect(cannot()).not.toBeNull()
})

test('opened from the Home Screen, there is no guide but the button to allow notifications', async () => {
  device(IPHONE, { standalone: true })
  vi.stubGlobal('Notification', { permission: 'default' })
  vi.stubGlobal('PushManager', class {})
  Object.defineProperty(navigator, 'serviceWorker', { configurable: true, value: {} })
  await card()

  expect(screen.getByRole('button', { name: 'Allow notifications' })).toBeTruthy()
  expect(guide()).toBeNull()
})

test('an iPhone too old for notifications, opened from the Home Screen, is told to update', async () => {
  device(IPHONE, { standalone: true })
  await card()

  expect(screen.getByText(/update this iPhone to iOS 16\.4 or later/)).toBeTruthy()
  expect(guide()).toBeNull()
  expect(cannot()).toBeNull()
})

// Every file of the site's root, as data: URLs.
const files = import.meta.glob<string>('../public/*.{png,ico}', { query: '?inline', import: 'default', eager: true })
/** The width and height in a PNG's header. */
function size(path: string) {
  const data = new DataView(Uint8Array.from(atob(files[`../public${path}`].split(',')[1]), (c) => c.charCodeAt(0)).buffer)
  return `${data.getUint32(16)}x${data.getUint32(20)}`
}
const linked = (rel: string) =>
  new DOMParser().parseFromString(html, 'text/html').querySelector(`link[rel="${rel}"]`)?.getAttribute('href')

test('the Home Screen site is an app of its own that starts, after sign-in too, on the list', () => {
  expect(linked('manifest')).toBe('/manifest.json')
  expect(manifest).toMatchObject({ name: 'Reminders', display: 'standalone', start_url: '/', scope: '/' })
})

test('the icons are there, in the sizes they claim', () => {
  expect(manifest.icons.map((icon) => [icon.sizes, size(icon.src)])).toEqual([
    ['192x192', '192x192'],
    ['512x512', '512x512'],
  ])
  expect(size(linked('apple-touch-icon')!)).toBe('180x180')
  expect(linked('icon')).toBe('/favicon.ico')
  expect(files['../public/favicon.ico']).toBeTruthy()
})
