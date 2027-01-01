import { useEffect, useRef, useState } from 'react'
import { api, type ApiError } from './api'
import { ConfirmDialog } from './ConfirmDialog'

/** The Delete account button, its question, and what went wrong. */
export function DeleteAccount({ onDeleted }: { onDeleted: () => void }) {
  const [step, setStep] = useState<'idle' | 'asking' | 'deleting' | 'cancelled' | 'failed'>('idle')
  const button = useRef<HTMLButtonElement>(null)

  // The dialog is gone, or the button was disabled: either way focus was lost.
  useEffect(() => {
    if (step === 'cancelled' || step === 'failed') button.current?.focus()
  }, [step])

  async function remove() {
    setStep('deleting')
    try {
      await api('/api/account', { method: 'DELETE' })
      onDeleted()
    } catch (error) {
      const ended = (error as ApiError).code === 'signed_out'
      // Sets a new CSRF cookie after `forbidden`. After a lost reply, `signed_out` here means the account is
      // gone, as wished: `onDeleted` takes back the word about an ended session.
      await api('/api/account').catch((check: ApiError) => {
        if (!ended && check.code === 'signed_out') onDeleted()
      })
      setStep('failed')
    }
  }

  return (
    <div className="delete-account">
      <button
        ref={button}
        type="button"
        className="delete"
        disabled={step === 'deleting'}
        onClick={() => setStep('asking')}
      >
        {step === 'deleting' ? 'Deleting account…' : 'Delete account'}
      </button>
      {step === 'asking' && (
        <ConfirmDialog title="Delete your account?" confirmLabel="Delete account" onConfirm={remove} onCancel={() => setStep('cancelled')}>
          <p>Your account and all your reminders will be deleted for good. They cannot be restored.</p>
        </ConfirmDialog>
      )}
      {step === 'failed' && (
        <p className="error" role="alert">
          We could not delete your account. It is still here. Please try again.
        </p>
      )}
    </div>
  )
}
