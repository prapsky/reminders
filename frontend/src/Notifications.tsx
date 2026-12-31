// Web push for this browser: what the user is told, and the subscription the server sends to.
import { useEffect, useRef, useState } from 'react'
import { api, ApiError } from './api'

type State = 'unsupported' | 'denied' | 'ask' | 'waiting' | 'failed' | 'on' | 'turned-on'

// An iPhone browser tab has none of these until the site is on the Home Screen.
const supported = () => 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window

// The devices where only a site opened from the Home Screen can have web push.
// An iPad calls itself a Mac, but no Mac has a touch screen.
function appleDevice() {
  const agent = navigator.userAgent
  if (agent.includes('iPhone')) return 'iPhone'
  if (agent.includes('iPad') || (agent.includes('Macintosh') && navigator.maxTouchPoints > 1)) return 'iPad'
}

/** What the browser itself says, before any attempt to subscribe. */
function permitted(): State {
  if (!supported()) return 'unsupported'
  if (Notification.permission === 'granted') return 'on'
  return Notification.permission === 'denied' ? 'denied' : 'ask'
}

// The first subscription can take 45 seconds; a push service that never answers must not leave the user waiting.
const LIMIT = 90_000

// base64url without padding, as the server writes its key.
const encode = (key: ArrayBuffer) =>
  btoa(String.fromCharCode(...new Uint8Array(key)))
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replace(/=+$/, '')

async function subscribe(waiting: () => void, wanted: () => boolean) {
  const { publicKey } = await api<{ publicKey: string }>('/api/push-key')
  await navigator.serviceWorker.register('/sw.js')
  // Subscribing needs a worker that is already active.
  const { pushManager } = await navigator.serviceWorker.ready
  let subscription = await pushManager.getSubscription()
  const key = subscription?.options.applicationServerKey
  // Made with another server key: the browser refuses a second one until this is gone.
  if (subscription && (!key || encode(key) !== publicKey)) {
    await subscription.unsubscribe()
    subscription = null
  }
  if (!subscription) {
    waiting()
    subscription = await pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: publicKey })
  }
  // Signed out in the meantime: this subscription is not for whoever is here now.
  if (!wanted()) return
  const { endpoint, keys } = subscription.toJSON()
  await api('/api/phone', { method: 'PUT', body: { endpoint, keys } })
}

/**
 * Lives as long as the app, so that the subscription is sent on each opening of the site and after each sign-in:
 * the server forgets it when the session ends.
 */
export function usePhone(email: string | undefined) {
  // How far the latest attempt has come; unset until there is something to say about one.
  const [attempt, setAttempt] = useState<State>()
  // Replaced on sign-out, so that an attempt made for the session before is dropped.
  const session = useRef({})

  async function connect(tapped: boolean) {
    const started = session.current
    const wanted = () => session.current === started
    const set = (next: State) => wanted() && setAttempt(next)
    // A tap, or a first subscription that takes its time, ends with a confirmation; a quiet renewal does not.
    let told = tapped
    const waiting = () => {
      told = true
      set('waiting')
    }
    let timer: number | undefined
    try {
      // Browsers ask only from a tap, so nothing may be awaited before this.
      if (tapped) {
        const permission = await Notification.requestPermission()
        if (permission !== 'granted') return set(permission === 'denied' ? 'denied' : 'ask')
        waiting()
      }
      await Promise.race([
        subscribe(waiting, wanted),
        new Promise((_, reject) => (timer = window.setTimeout(reject, LIMIT))),
      ])
      set(told ? 'turned-on' : 'on')
    } catch (error) {
      // A stale CSRF cookie: this sets a new one. `signed_out` needs nothing here: App handles it.
      if (error instanceof ApiError && error.code === 'forbidden') await api('/api/account').catch(() => {})
      set('failed')
    } finally {
      window.clearTimeout(timer)
    }
  }

  useEffect(() => {
    if (!email) return
    if (permitted() === 'on') void connect(false)
    return () => {
      session.current = {}
      setAttempt(undefined)
    }
  }, [email])

  const state = email ? (attempt ?? permitted()) : 'on'
  return { state, allow: () => void connect(true) }
}

export function Notifications({ state, allow }: ReturnType<typeof usePhone>) {
  const region = useRef<HTMLDivElement>(null)
  const tapped = useRef(false)

  // The tapped button goes away: keep keyboard and screen-reader users here.
  useEffect(() => {
    const at = document.activeElement
    if (!tapped.current || (at !== document.body && at !== region.current)) return
    ;(region.current?.querySelector('button') ?? region.current)?.focus()
  }, [state])

  function tap() {
    tapped.current = true
    allow()
  }

  const button = (label: string) => (
    <button type="button" className="button" onClick={tap}>
      {label}
    </button>
  )
  return (
    // Stays mounted, so screen readers hear each change. A div: `<output>` may not hold blocks.
    // oxlint-disable-next-line jsx-a11y/prefer-tag-over-role
    <div role="status" ref={region} tabIndex={-1}>
      {state === 'unsupported' && <Unsupported />}
      {state === 'denied' && (
        <div className="card">
          <p>
            Notifications are blocked, so your reminders will not notify you. You can still save them. To turn them on,
            allow notifications for this site in your browser settings, then reload this page.
          </p>
        </div>
      )}
      {state === 'ask' && (
        <div className="card">
          <p>Your reminders will not notify you until you allow notifications.</p>
          {button('Allow notifications')}
        </div>
      )}
      {state === 'waiting' && (
        <div className="card">
          <p>Turning on notifications. This can take up to a minute.</p>
          <div className="skeleton" />
        </div>
      )}
      {state === 'failed' && (
        <div className="card">
          <p className="error">
            We could not turn on notifications, so your reminders may not notify you. Check your connection and try again.
          </p>
          {button('Try again')}
        </div>
      )}
      {state === 'turned-on' && (
        <div className="card">
          <p>Notifications are on. Your reminders will notify you in this browser.</p>
        </div>
      )}
    </div>
  )
}

// One message for each case: how to get notifications, or that there are none here.
function Unsupported() {
  const device = appleDevice()
  const system = device === 'iPad' ? 'iPadOS' : 'iOS'
  if (!device)
    return (
      <div className="card">
        <p>This browser cannot show notifications, so your reminders will not notify you. You can still save them.</p>
      </div>
    )
  // Apple's own: true when the site was opened from the Home Screen. Still unsupported there: the system is too old.
  if ((navigator as Navigator & { standalone?: boolean }).standalone)
    return (
      <div className="card">
        <p>
          Your reminders will not notify you. You can still save them. To get notifications, update this {device} to{' '}
          {system} 16.4 or later (Settings, General, Software Update).
        </p>
      </div>
    )
  return (
    <div className="card">
      <p>Your reminders will not notify you yet. To get notifications on this {device}:</p>
      <ol className="steps" aria-label="Add this site to your Home Screen">
        <li>
          In Safari, tap the <strong>Share</strong> button (a square with an arrow pointing up). If you do not see it,
          tap the three dots first.
        </li>
        <li>
          Tap <strong>Add to Home Screen</strong>. You may have to scroll down, or tap <strong>View More</strong>.
        </li>
        <li>
          Tap <strong>Add</strong>. If you see <strong>Open as Web App</strong>, leave it on.
        </li>
        <li>Open Reminders from its new icon, sign in, and allow notifications.</li>
      </ol>
      <p className="hint">This needs {system} 16.4 or later. You can still save reminders here.</p>
    </div>
  )
}
