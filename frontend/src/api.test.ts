import { afterEach, expect, test, vi } from 'vitest'
import { api, ApiError } from './api'

afterEach(() => {
  vi.unstubAllGlobals()
  document.cookie = 'XSRF-TOKEN=; max-age=0'
})

function fakeFetch(body: string | null, status = 200) {
  const fetch = vi.fn<typeof globalThis.fetch>(async () => new Response(body, { status }))
  vi.stubGlobal('fetch', fetch)
  return fetch
}

const sentHeaders = (fetch: ReturnType<typeof fakeFetch>) => new Headers(fetch.mock.calls[0][1]?.headers)

test.each(['POST', 'PUT', 'DELETE'] as const)('%s returns the CSRF cookie in its header', async (method) => {
  document.cookie = 'XSRF-TOKEN=test-token'
  const fetch = fakeFetch(null, 204)

  await expect(api('/api/session', { method })).resolves.toBeUndefined()
  expect(sentHeaders(fetch).get('X-XSRF-TOKEN')).toBe('test-token')
})

test('a GET sends no CSRF header', async () => {
  document.cookie = 'XSRF-TOKEN=test-token'
  const fetch = fakeFetch('{"email":"a@example.test"}')

  await expect(api('/api/account')).resolves.toEqual({ email: 'a@example.test' })
  expect(sentHeaders(fetch).has('X-XSRF-TOKEN')).toBe(false)
})

test('a body is sent as JSON', async () => {
  const fetch = fakeFetch('{}', 202)

  await api('/api/password-reset-requests', { method: 'POST', body: { email: 'a@example.test' } })
  expect(sentHeaders(fetch).get('Content-Type')).toBe('application/json')
  expect(fetch.mock.calls[0][1]?.body).toBe('{"email":"a@example.test"}')
})

test('an error body becomes an ApiError with its code and fields', async () => {
  fakeFetch('{"error":"invalid_input","fields":{"title":"missing","date":"in_past"}}', 400)

  const failure = await api<never>('/api/reminders', { method: 'POST', body: {} }).catch((e: ApiError) => e)
  expect(failure).toBeInstanceOf(ApiError)
  expect(failure.code).toBe('invalid_input')
  expect(failure.fields).toEqual({ title: 'missing', date: 'in_past' })
})

test.each([
  ['an HTML error page', '<html>Bad Request</html>', 400],
  ['an HTML page with 200', '<html></html>', 200],
  ['an empty error', '', 502],
  ['an unknown error body', '{"message":"boom"}', 500],
  ['a JSON null error', 'null', 500],
])('%s becomes server_error', async (_name, body, status) => {
  fakeFetch(body, status)

  await expect(api('/api/account')).rejects.toMatchObject({ name: 'ApiError', code: 'server_error', fields: {} })
})

test('a network failure becomes server_error', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

  await expect(api('/api/account')).rejects.toMatchObject({ name: 'ApiError', code: 'server_error', fields: {} })
})
