import { useEffect, useRef, useState } from 'react'
import { api, ApiError, renewCsrfCookie } from './api'
import { ConfirmDialog } from './ConfirmDialog'

type Props = { id: number; title: string; when: string; onDeleted: () => void }

/** The Delete button of one row, its question, and what went wrong. */
export function DeleteReminder({ id, title, when, onDeleted }: Props) {
  const [step, setStep] = useState<'idle' | 'asking' | 'deleting' | 'cancelled' | 'failed'>('idle')
  const button = useRef<HTMLButtonElement>(null)

  // The dialog is gone, or the button was disabled: either way focus was lost.
  useEffect(() => {
    if (step === 'cancelled' || step === 'failed') button.current?.focus()
  }, [step])

  async function remove() {
    setStep('deleting')
    try {
      await api(`/api/reminders/${id}`, { method: 'DELETE' })
    } catch (error) {
      const { code } = error as ApiError
      if (code !== 'not_found') {
        if (code === 'forbidden') await renewCsrfCookie().catch(() => {})
        setStep('failed')
        return
      }
    }
    onDeleted()
  }

  return (
    <>
      <button
        ref={button}
        type="button"
        id={`delete-${id}`}
        className="delete"
        aria-labelledby={`delete-${id} title-${id} due-${id}`}
        disabled={step === 'deleting'}
        onClick={() => setStep('asking')}
      >
        {step === 'deleting' ? 'Deleting…' : 'Delete'}
      </button>
      {step === 'asking' && (
        <ConfirmDialog title="Delete this reminder?" confirmLabel="Delete" onConfirm={remove} onCancel={() => setStep('cancelled')}>
          <p>
            <strong>{title}</strong>
            <br />
            {when}
          </p>
          <p>This cannot be undone.</p>
        </ConfirmDialog>
      )}
      {step === 'failed' && (
        <p className="error" role="alert">
          We could not confirm that this reminder was deleted. Please try again.
        </p>
      )}
    </>
  )
}
