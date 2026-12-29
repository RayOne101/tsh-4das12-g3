import { Banknote, CreditCard } from 'lucide-react'
import { formatTransportPrice, type TransportReservation } from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

export function TransportPaymentBadge({ booking }: {
  booking: Pick<TransportReservation, 'amount' | 'own' | 'paymentMethod' | 'paymentStatus' | 'status'>
}) {
  if (!booking.paymentMethod) return null

  const isPaid = booking.paymentMethod === 'STRIPE' && booking.paymentStatus === 'PAID'
  const isCash = booking.paymentMethod === 'CASH'
  const cashLabel = booking.own ? 'Espèces à payer' : 'Espèces à encaisser'
  const label = isPaid ? 'Payé en ligne (test)'
    : !isCash ? 'Paiement en ligne'
      : booking.status === 'CANCELLED' ? 'Paiement prévu en espèces' : cashLabel
  const Icon = isCash ? Banknote : CreditCard

  return (
    <p className={cn(
      'inline-flex max-w-full flex-wrap items-center gap-x-1.5 gap-y-0.5 rounded-lg px-2 py-1 text-[11px] font-semibold',
      isPaid ? 'bg-emerald-50 text-emerald-800' : 'bg-amber-50 text-amber-900',
    )}>
      <Icon className="size-3.5 shrink-0" aria-hidden="true" />
      <span>{label}</span>
      {booking.amount != null && <span>· {formatTransportPrice(booking.amount)}</span>}
    </p>
  )
}
