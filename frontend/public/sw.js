// Web push for reminders (CONTRACT.md, "Push message"). The text is the user's: it is only ever shown as text,
// and no address is taken from a message.

// A changed file is fetched again when the site is opened; this puts it to work at once. Safe: it serves no files.
self.addEventListener('install', () => self.skipWaiting())

// Every push must show a notification, or the browser withdraws the permission.
function show(data) {
  let message
  try {
    message = data.json()
  } catch {
    // No data, or not JSON: the fallback below.
  }
  const { title, body, tag } = message ?? {}
  if (typeof title !== 'string' || !title)
    return self.registration.showNotification('Reminders', { body: 'You have a reminder. Open the site to see it.' })
  return self.registration.showNotification(title, { body, tag })
}

// `waitUntil` keeps the worker alive until the notification is there.
self.addEventListener('push', (event) => event.waitUntil(show(event.data)))

// The site's tab that shows `/` already, or else any of its tabs as it is (no half-written reminder is lost), or a new one.
async function openSite() {
  const tabs = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
  const tab = tabs.find((t) => new URL(t.url).pathname === '/') ?? tabs[0]
  return tab ? tab.focus() : self.clients.openWindow('/')
}

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  event.waitUntil(openSite())
})
