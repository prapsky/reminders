
// Without this, a changed worker waits until every tab is closed. Safe: it serves no files.
self.addEventListener('install', () => self.skipWaiting())

// Every push must show a notification, or the browser withdraws the permission.
function show(data) {
  let message
  try {
    message = data.json()
  } catch {
  }
  const { title, body, tag } = message ?? {}
  if (typeof title !== 'string' || !title)
    return self.registration.showNotification('Reminders', { body: 'You have a reminder. Open the site to see it.' })
  return self.registration.showNotification(title, { body, tag })
}

// `waitUntil` keeps the worker alive until the notification is there.
self.addEventListener('push', (event) => event.waitUntil(show(event.data)))

async function openSite() {
  const tabs = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
  const tab = tabs.find((t) => new URL(t.url).pathname === '/') ?? tabs[0]
  return tab ? tab.focus() : self.clients.openWindow('/')
}

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  event.waitUntil(openSite())
})
