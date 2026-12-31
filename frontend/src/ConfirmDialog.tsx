import { useEffect, useId, useRef, type ReactNode } from 'react'

type Props = { title: string; confirmLabel: string; onConfirm: () => void; onCancel: () => void; children: ReactNode }

/** A modal question, shown for as long as it is mounted. Escape and Cancel both mean no. */
export function ConfirmDialog({ title, confirmLabel, onConfirm, onCancel, children }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const cancel = useRef<HTMLButtonElement>(null)
  const id = useId()

  useEffect(() => {
    dialog.current!.showModal()
    // The safe choice first.
    cancel.current!.focus()
  }, [])

  return (
    <dialog ref={dialog} className="dialog" aria-labelledby={`${id}-title`} aria-describedby={`${id}-text`} onClose={onCancel}>
      <h2 id={`${id}-title`}>{title}</h2>
      <div id={`${id}-text`}>{children}</div>
      <div className="actions">
        <button ref={cancel} type="button" className="button secondary" onClick={onCancel}>
          Cancel
        </button>
        <button type="button" className="button danger" onClick={onConfirm}>
          {confirmLabel}
        </button>
      </div>
    </dialog>
  )
}
