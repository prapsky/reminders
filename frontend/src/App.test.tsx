import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, test, vi } from 'vitest'
import { App } from './App'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

// Fake of `GET /api/health` as CONTRACT.md describes it.
const healthy = () => new Response('{"status":"ok"}', { headers: { 'Content-Type': 'application/json' } })

test('the start page shows loading, then the reply from the backend', async () => {
  const fetch = vi.fn(async () => healthy())
  vi.stubGlobal('fetch', fetch)
  render(<App />)

  expect(screen.getByRole('heading', { level: 1, name: 'Reminders' })).toBeTruthy()
  expect(screen.getByRole('status').textContent).toContain('Connecting to the server')
  expect(await screen.findByText('Server status: ok')).toBeTruthy()
  expect(fetch).toHaveBeenCalledWith('/api/health', expect.anything())
})

test('when the server cannot be reached, the user can try again with the keyboard', async () => {
  const fetch = vi.fn(async () => healthy()).mockRejectedValueOnce(new TypeError('Failed to fetch'))
  vi.stubGlobal('fetch', fetch)
  const user = userEvent.setup()
  render(<App />)

  expect((await screen.findByRole('alert')).textContent).toContain('cannot reach the server')
  await user.tab()
  expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Try again' }))
  await user.keyboard('{Enter}')

  expect(await screen.findByText('Server status: ok')).toBeTruthy()
  expect(screen.queryByRole('alert')).toBeNull()
  // Focus must not be lost when the button goes away.
  expect(document.activeElement).not.toBe(document.body)
})
