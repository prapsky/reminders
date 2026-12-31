// The only way the site talks to the backend. Every failure is thrown as an ApiError.

const errorCodes = [
  'invalid_input',
  'signed_out',
  'wrong_credentials',
  'forbidden',
  'not_found',
  'email_taken',
  'too_large',
  'too_many_attempts',
  'link_not_valid',
  'server_error',
] as const

export type ErrorCode = (typeof errorCodes)[number]
export type FieldCode = 'missing' | 'too_long' | 'too_short' | 'not_valid' | 'in_past'
export type FieldErrors = Partial<Record<string, FieldCode>>

export class ApiError extends Error {
  override name = 'ApiError'
  code: ErrorCode
  fields: FieldErrors

  constructor(code: ErrorCode = 'server_error', fields: FieldErrors = {}) {
    super(code)
    this.code = code
    this.fields = fields
  }
}

type Options = { method?: 'GET' | 'POST' | 'PUT' | 'DELETE'; body?: unknown }

/** Resolves with the reply, typed by the caller from CONTRACT.md, or undefined for 204. */
export async function api<T>(path: string, { method = 'GET', body }: Options = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') {
    const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1]
    if (token) headers['X-XSRF-TOKEN'] = token
  }

  let ok: boolean
  let reply: unknown
  try {
    const res = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      // A request that never answers must not leave the page loading for ever.
      signal: AbortSignal.timeout(30_000),
    })
    if (res.status === 204) return undefined as T
    ok = res.ok
    reply = await res.json()
  } catch {
    throw new ApiError()
  }

  if (ok) return reply as T
  const { error, fields } = (reply ?? {}) as { error?: ErrorCode; fields?: FieldErrors }
  if (error && errorCodes.includes(error)) throw new ApiError(error, fields ?? {})
  throw new ApiError()
}
