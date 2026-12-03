import { useEffect, useRef, type ReactNode } from 'react'

/**
 * A native modal `<dialog>`, mounted while it is open (the parent renders it conditionally).
 *
 * - `showModal()` gives the browser's modal behaviour: the rest of the page is inert, the focus stays
 *   inside, and the dialog is announced with its name (`labelledBy`).
 * - Escape fires `cancel`; it is turned into `onClose`, so the parent's state decides what closes it.
 * - On open, a focusable title (`tabIndex={-1}`, the element named by `labelledBy`) receives the focus,
 *   so the dialog starts at its beginning.
 * - On unmount the focus goes back to the element that had it before the dialog opened, if that is
 *   still on the page (the parent may move it elsewhere afterwards).
 * - Where `showModal` does not exist (jsdom in unit tests) the dialog is shown with `open`.
 */
export function ModalDialog({ labelledBy, onClose, children }: { labelledBy: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return undefined
    const opener = dialog.ownerDocument.activeElement
    if (typeof dialog.showModal === 'function') {
      if (!dialog.open) dialog.showModal()
    } else {
      dialog.setAttribute('open', '')
    }
    // Start at the top: the browser focuses the first control (e.g. "Close" at the very end); a focusable
    // title (`tabIndex={-1}`) is focused instead, so the dialog is read and shown from its beginning.
    const title = dialog.ownerDocument.getElementById(labelledBy)
    if (title?.hasAttribute('tabindex') && dialog.contains(title)) title.focus()
    return () => {
      if (typeof dialog.close === 'function' && dialog.open) dialog.close()
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus()
    }
  }, [labelledBy])

  return (
    <dialog
      ref={ref}
      aria-labelledby={labelledBy}
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      className="m-auto max-h-[85dvh] w-[min(36rem,calc(100%-2rem))] animate-fade-in overflow-y-auto rounded-card border border-line-accent/50 bg-surface-raised p-card text-ink shadow-card backdrop:bg-navy-950/75 max-sm:p-4"
    >
      {children}
    </dialog>
  )
}
