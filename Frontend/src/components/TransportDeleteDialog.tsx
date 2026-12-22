import { useEffect } from 'react'
import { createPortal } from 'react-dom'
import { Trash2, X } from 'lucide-react'
import { formatTransportDate, type TransportRequest } from '@/lib/transportRequests'

export function TransportDeleteDialog({
  request,
  busy,
  onClose,
  onConfirm,
}: {
  request: TransportRequest | null
  busy: boolean
  onClose: () => void
  onConfirm: () => void
}) {
  useEffect(() => {
    if (!request) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) onClose()
    }
    document.addEventListener('keydown', onKey)
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKey)
      document.body.style.overflow = ''
    }
  }, [request, busy, onClose])

  if (!request) return null

  return createPortal(
    <div
      role="presentation"
      className="fixed inset-0 z-[100] flex items-center justify-center p-4"
    >
      {/* Backdrop */}
      <div
        className="absolute inset-0 bg-ink/50 backdrop-blur-sm transition-opacity"
        onClick={() => { if (!busy) onClose() }}
      />

      {/* Modal Card */}
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="delete-dialog-title"
        aria-describedby="delete-dialog-description"
        className="relative w-full max-w-md overflow-hidden rounded-[1.6rem] border border-ink/[0.08] bg-white p-6 shadow-lift transition-all"
      >
        {/* Close button */}
        <button
          type="button"
          disabled={busy}
          onClick={onClose}
          aria-label="Fermer"
          className="absolute right-4 top-4 grid size-8 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink disabled:opacity-50"
        >
          <X className="size-4" />
        </button>

        <div className="flex items-start gap-4">
          <div className="grid size-12 shrink-0 place-items-center rounded-2xl bg-red-100 text-red-600">
            <Trash2 className="size-6" aria-hidden="true" />
          </div>
          <div className="min-w-0 flex-1">
            <h2 id="delete-dialog-title" className="text-[17px] font-bold text-ink">
              Supprimer la demande ?
            </h2>
            <p id="delete-dialog-description" className="mt-2 text-[13px] leading-relaxed text-ink-soft">
              Es-tu sûr de vouloir supprimer cette demande de transport pour le trajet{' '}
              <strong className="text-ink">{request.fromCity} → {request.toCity}</strong> prévu le{' '}
              <strong className="text-ink">{formatTransportDate(request.date)}</strong> ?
            </p>
            <p className="mt-2 text-[12px] text-rust">
              Cette action est irréversible et annulera également les devis associés.
            </p>
          </div>
        </div>

        <div className="mt-6 flex flex-wrap items-center justify-end gap-2.5">
          <button
            type="button"
            disabled={busy}
            onClick={onClose}
            className="rounded-xl border border-ink/10 px-4 py-2 text-[13px] font-semibold text-ink transition hover:bg-cream disabled:opacity-50"
          >
            Annuler
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={onConfirm}
            className="inline-flex items-center gap-1.5 rounded-xl bg-red-600 px-4 py-2 text-[13px] font-semibold text-white shadow-sm transition hover:bg-red-700 disabled:opacity-50"
          >
            {busy ? (
              <>Suppression…</>
            ) : (
              <>
                <Trash2 className="size-3.5" />
                Supprimer
              </>
            )}
          </button>
        </div>
      </div>
    </div>,
    document.body,
  )
}
