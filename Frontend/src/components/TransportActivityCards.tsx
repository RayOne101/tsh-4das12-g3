import { ArrowRight, CalendarDays, ChevronDown, MessageSquare, Pencil, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import { TransportMoveAttachments } from '@/components/TransportMoveAttachments'
import { TransportPaymentBadge } from '@/components/TransportPaymentBadge'
import { USE_MOCKS } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { TND } from '@/lib/data'
import { transportContactPath } from '@/lib/transportChat'
import { currentTransportDateTime, formatTransportDate, formatTransportTime, isUpcomingMove, isUpcomingTransportTime, type MoveDetails, type TransportActivity, type TransportQuote, type TransportRequest, type TransportReservation } from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

export function TransportContactLink({ kind, id, name, className }: {
  kind: Parameters<typeof transportContactPath>[0]
  id: string
  name: string
  className?: string
}) {
  const { authEnabled } = useAuth()
  if (USE_MOCKS || !authEnabled) return null

  return (
    <Link to={transportContactPath(kind, id)} aria-label={`Contacter ${name}`} className={cn('btn-ghost btn-sm', className)}>
      <MessageSquare className="size-3.5 shrink-0" aria-hidden="true" />
      Contacter
    </Link>
  )
}

function MoveRoute({ move }: { move: MoveDetails }) {
  return (
    <>
      <div className="mt-4 rounded-xl border border-ink/[0.06] bg-cream/40 p-3">
        <p className="flex items-center gap-2 text-[12.5px] font-semibold">
          <span>{move.fromCity}</span>
          <ArrowRight aria-hidden="true" className="size-3.5 shrink-0 text-clay" />
          <span>{move.toCity}</span>
        </p>
        <p className="mt-2 flex items-center gap-1.5 text-[11px] text-ink-soft">
          <CalendarDays aria-hidden="true" className="size-3.5 text-clay" />
          {formatTransportDate(move.date)}
          {move.time && <span>· {formatTransportTime(move.time)}</span>}
        </p>
      </div>
      <div className="mt-3 space-y-1 break-words text-[12px] text-ink-soft">
        <p>{move.volumeDescription}</p>
        {move.notes && <p>{move.notes}</p>}
      </div>
      <TransportMoveAttachments move={move} />
    </>
  )
}

const cardClass = 'min-w-0 rounded-[1.6rem] border border-ink/[0.07] bg-white p-5'
const statusClass = 'mt-1 inline-block rounded-full px-2 py-0.5 text-[10px] font-semibold'
const removeButtonClass = 'grid size-8 place-items-center rounded-full text-red-500 transition hover:bg-red-50 hover:text-red-700'

const quoteStatus = {
  PENDING: 'En attente',
  ACCEPTED: 'Accepté',
  CLOSED: 'Clos',
}

export function TransportRequestCards({ requests, quotes, highlightedId, canSendQuote, canReserve, canContactStudent, onQuote, onReserve, onEdit, onDelete }: {
  requests: TransportActivity['requests']
  quotes: TransportQuote[]
  highlightedId?: string | null
  canSendQuote: boolean
  canReserve: boolean
  canContactStudent: boolean
  onQuote: (request: TransportRequest) => void
  onReserve: (quote: TransportQuote, request: TransportRequest) => void
  onEdit: (request: TransportRequest) => void
  onDelete?: (request: TransportRequest) => void
}) {
  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
      {requests.map((request) => {
        const requestQuotes = quotes.filter((quote) => quote.requestId === request.id)
        const pendingQuote = requestQuotes.find((quote) => quote.status === 'PENDING')
        const canReceiveQuotes = request.status === 'OPEN' && isUpcomingMove(request.date)
        const canEditRequest = canReserve && request.own && canReceiveQuotes
        const canDeleteRequest = Boolean(onDelete && canReserve && request.own && request.status === 'OPEN')
        const canContact = request.own ? canReserve && Boolean(request.transporterId) : canContactStudent
        const canQuote = canSendQuote && !request.own && canReceiveQuotes && !pendingQuote
        const highlighted = request.id === highlightedId
        return (
          <article key={request.id} id={`transport-request-${request.id}`} tabIndex={highlighted ? -1 : undefined}
            className={cn(cardClass, highlighted && 'ring-2 ring-clay')}>
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <h3 className="break-words text-sm font-semibold">
                  {request.own ? request.transporterName ?? 'Tous les transporteurs' : request.studentName}
                </h3>
                <p className={cn(statusClass, 'bg-sage-soft text-sage')}>
                  {request.status === 'BOOKED' ? 'Transport réservé' : canReceiveQuotes ? 'Demande ouverte' : 'Demande expirée'}
                </p>
              </div>
              {(canEditRequest || canDeleteRequest) && (
                <div className="-mr-1 -mt-1 flex shrink-0 items-center gap-1">
                  {canEditRequest && (
                    <button
                      id={`transport-edit-request-trigger-${request.id}`}
                      type="button"
                      title="Modifier"
                      aria-label="Modifier la demande"
                      className="grid size-8 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
                      onClick={() => onEdit(request)}
                    >
                      <Pencil className="size-4" />
                    </button>
                  )}
                  {canDeleteRequest && (
                    <button
                      id={`transport-delete-request-trigger-${request.id}`}
                      type="button"
                      title="Supprimer"
                      aria-label="Supprimer la demande"
                      className={removeButtonClass}
                      onClick={() => onDelete?.(request)}
                    >
                      <X className="size-4 stroke-[2.5]" />
                    </button>
                  )}
                </div>
              )}
            </div>
            <MoveRoute move={request} />
            {request.budget !== null && <p className="mt-3 text-[12px]">Budget proposé <strong>{TND(request.budget)}</strong></p>}
            {requestQuotes.length > 0 && (
              <ul className="mt-4 space-y-3 border-t border-ink/[0.06] pt-3">
                {requestQuotes.map((quote) => (
                  <li key={quote.id} className="space-y-1 rounded-xl bg-cream p-3 text-[12px]">
                    <p className="font-semibold">{quote.transporterName} · {TND(quote.price)}</p>
                    <p className="text-ink-soft">Devis {quoteStatus[quote.status].toLowerCase()}</p>
                    {quote.notes && <p className="whitespace-pre-line break-words text-ink-soft">{quote.notes}</p>}
                    {canReserve && request.own && (
                      <div className="mt-2 flex flex-wrap gap-2">
                        <TransportContactLink kind="quote" id={quote.id} name={quote.transporterName} />
                        {canEditRequest && quote.status === 'PENDING' && (
                          <button
                            type="button"
                            className="btn-ink btn-sm bg-emerald-700 text-white hover:bg-emerald-800 hover:text-white"
                            onClick={() => onReserve(quote, request)}
                          >
                            Confirmer
                          </button>
                        )}
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
            {(canContact || canQuote) && (
              <div className="mt-4 flex flex-wrap gap-2">
                {canContact && (
                  <TransportContactLink
                    kind="request"
                    id={request.id}
                    name={request.own ? request.transporterName ?? 'le transporteur' : request.studentName}
                    className="flex-1"
                  />
                )}
                {canQuote && (
                  <button
                    id={`transport-send-quote-trigger-${request.id}`}
                    type="button"
                    className="btn-primary btn-sm flex-1"
                    onClick={() => onQuote(request)}
                  >
                    Envoyer un devis
                  </button>
                )}
              </div>
            )}
          </article>
        )
      })}
    </div>
  )
}

export function TransportReservationCards({
  reservations,
  highlightedId,
  timeFilter = 'all',
  expandHistory = false,
  onCancel,
}: {
  reservations: TransportReservation[]
  highlightedId?: string | null
  timeFilter?: 'all' | 'upcoming' | 'past'
  expandHistory?: boolean
  onCancel: (reservation: TransportReservation) => void
}) {
  if (reservations.length === 0) return null

  const now = currentTransportDateTime()
  const upcoming: TransportReservation[] = []
  const history: TransportReservation[] = []
  for (const reservation of reservations) {
    if (isUpcomingTransportTime(reservation, now)) upcoming.push(reservation)
    else history.push(reservation)
  }

  if (timeFilter === 'past') {
    return (
      <div className="space-y-3">
        <p className="text-xs font-semibold uppercase tracking-[0.12em] text-ink-soft">
          Réservations passées ({history.length})
        </p>
        <ReservationList reservations={history.length > 0 ? history : reservations} highlightedId={highlightedId} />
      </div>
    )
  }

  if (timeFilter === 'upcoming') {
    return <ReservationList reservations={upcoming.length > 0 ? upcoming : reservations} highlightedId={highlightedId} onCancel={onCancel} />
  }

  return (
    <div className="space-y-4">
      {upcoming.length > 0 ? (
        <ReservationList reservations={upcoming} highlightedId={highlightedId} onCancel={onCancel} />
      ) : (
        <p className="text-sm text-ink-soft">Aucune réservation à venir.</p>
      )}
      {history.length > 0 && (
        <details open={expandHistory || history.some(({ id }) => id === highlightedId) || undefined}
          className="group rounded-2xl border border-ink/8 bg-cream/40 p-4">
          <summary className="flex cursor-pointer list-none items-center justify-between gap-2 text-sm font-semibold [&::-webkit-details-marker]:hidden">
            Historique des réservations ({history.length})
            <ChevronDown className="size-4 text-ink-soft transition group-open:rotate-180" aria-hidden="true" />
          </summary>
          <div className="mt-4"><ReservationList reservations={history} highlightedId={highlightedId} /></div>
        </details>
      )}
    </div>
  )
}

function ReservationList({ reservations, highlightedId, onCancel }: {
  reservations: TransportReservation[]
  highlightedId?: string | null
  onCancel?: (reservation: TransportReservation) => void
}) {
  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
      {reservations.map((reservation) => {
        const name = reservation.own ? reservation.transporterName : reservation.studentName
        const isBooked = reservation.status === 'BOOKED'
        const highlighted = reservation.id === highlightedId
        return (
          <article key={reservation.id} id={`transport-reservation-${reservation.id}`} tabIndex={highlighted ? -1 : undefined}
            className={cn(cardClass, highlighted && 'ring-2 ring-clay')}>
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <h3 className="break-words text-sm font-semibold">{name}</h3>
                <p className={cn(statusClass, isBooked ? 'bg-sage-soft text-sage' : 'bg-red-100 text-red-700')}>
                  {isBooked ? 'Transport réservé' : 'Réservation annulée'}
                </p>
              </div>
              {isBooked && reservation.paymentStatus !== 'PAID' && onCancel && (
                <button
                  id={`transport-cancel-reservation-trigger-${reservation.id}`}
                  type="button"
                  title="Annuler la réservation"
                  aria-label="Annuler la réservation"
                  className={cn(removeButtonClass, '-mr-1 -mt-1 shrink-0')}
                  onClick={() => onCancel(reservation)}
                >
                  <X aria-hidden="true" className="size-4 stroke-[2.5]" />
                </button>
              )}
            </div>
            <div className="mt-2 empty:hidden"><TransportPaymentBadge booking={reservation} /></div>
            <MoveRoute move={reservation} />
            <TransportContactLink kind="reservation" id={reservation.id} name={name} className="mt-4 w-full" />
          </article>
        )
      })}
    </div>
  )
}
