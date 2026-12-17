import { useEffect, useId, useRef } from 'react'
import { TriangleAlert } from 'lucide-react'
import { Modal } from '@/components/Modal'
import { formatTransportDate, formatTransportTime, type TransportReservation } from '@/lib/transportRequests'

export function TransportCancelReservationDialog({
  reservation,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  reservation: TransportReservation | null
  busy: boolean
  error?: string
  onClose: () => void
  onConfirm: () => void | Promise<void>
}) {
  const descriptionId = useId()
  const previousReservationId = useRef<string>()
  const reservationId = reservation?.id

  useEffect(() => {
    const previousId = previousReservationId.current
    previousReservationId.current = reservationId
    if (!previousId || reservationId) return

    const target = document.getElementById(`transport-cancel-reservation-trigger-${previousId}`)
      ?? document.querySelector<HTMLElement>('#transport-catalog [role="region"]')
    target?.focus({ preventScroll: true })
  }, [reservationId])

  if (!reservation) return null

  return (
    <Modal
      open
      title="Annuler la réservation ?"
      descriptionId={descriptionId}
      closeDisabled={busy}
      onClose={onClose}
      footer={
        <div className="flex flex-wrap justify-end gap-2.5">
          <button
            autoFocus
            type="button"
            disabled={busy}
            onClick={onClose}
            className="rounded-xl border border-ink/15 bg-white px-4 py-2 text-[13px] font-semibold text-ink transition hover:bg-cream-deep disabled:opacity-50"
          >
            Garder la réservation
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={onConfirm}
            className="rounded-xl bg-red-700 px-4 py-2 text-[13px] font-semibold text-white shadow-sm transition hover:bg-red-800 disabled:opacity-50"
          >
            {busy ? 'Annulation…' : 'Annuler la réservation'}
          </button>
        </div>
      }
    >
      <div className="flex items-start gap-3">
        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-red-100 text-red-700">
          <TriangleAlert className="size-5" aria-hidden="true" />
        </span>
        <p id={descriptionId} className="min-w-0 break-words text-sm leading-relaxed text-ink-soft">
          Le déménagement de <strong className="text-ink">{reservation.fromCity}</strong> à{' '}
          <strong className="text-ink">{reservation.toCity}</strong> prévu le{' '}
          <strong className="text-ink">{formatTransportDate(reservation.date)}</strong>
          {reservation.time && <> à <strong className="text-ink">{formatTransportTime(reservation.time)}</strong></>} ne sera plus réservé.
        </p>
      </div>
      {busy && <p role="status" className="sr-only">Annulation de la réservation en cours.</p>}
      {error && (
        <p role="alert" className="mt-4 rounded-xl bg-red-100 px-3 py-2 text-sm text-red-800">{error}</p>
      )}
    </Modal>
  )
}
