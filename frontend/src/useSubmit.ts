import { useEffect, useRef, useState, type FormEvent } from 'react'
import { ApiError, renewCsrfCookie, type FieldCode } from './api'

/**
 * What every form that saves does: busy while it runs, keeps the refusal, moves focus to it.
 * After success it stays busy, because the page is about to be left.
 */
export function useSubmit(
  send: (data: FormData) => Promise<void>,
  refresh: () => Promise<unknown> = renewCsrfCookie,
) {
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<ApiError>()
  const form = useRef<HTMLFormElement>(null)

  useEffect(() => {
    if (failure) form.current?.querySelector<HTMLElement>('[aria-invalid], button')?.focus()
  }, [failure])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setFailure(undefined)
    try {
      await send(data)
    } catch (error) {
      const refused = error as ApiError
      if (refused.code === 'forbidden') await refresh().catch(() => {})
      setFailure(refused)
      setBusy(false)
    }
  }

  return { form, busy, failure, submit }
}

/** The message for a field the server refused, if it did. */
export function fieldError<Name extends string>(
  failure: ApiError | undefined,
  messages: Record<Name, Partial<Record<FieldCode, string>>>,
  name: Name,
) {
  const code = failure?.fields[name]
  return code && (messages[name][code] ?? 'Check this field.')
}
