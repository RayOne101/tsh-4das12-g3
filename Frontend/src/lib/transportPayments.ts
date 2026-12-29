import { apiFetch } from './api'
import type { MoveDetailsInput } from './transportRequests'

export const TRANSPORT_PAYMENT_PATH = '/demenagement/paiement'
const PAYMENTS_API = '/transports/paiements'

export type TransportPaymentMethod = 'CASH' | 'STRIPE'
export type TransportPaymentStatus = 'CASH_DUE' | 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED'
export type TransportPaymentMode = 'STRIPE_TEST' | 'SANDBOX' | 'DISABLED'

export interface TransportPaymentBooking extends Partial<MoveDetailsInput> {
  offerId?: string
  transporterId?: string
  time: string
}

export interface TransportPaymentDraft {
  booking: TransportPaymentBooking
  amount: number
  transporterName?: string
}

export interface TransportPaymentConfig {
  mode: TransportPaymentMode
}

export interface TransportPaymentResult {
  id: string
  method: TransportPaymentMethod
  status: TransportPaymentStatus
  amount: number
  currency: 'TND'
  stripeAmount?: number | null
  stripeCurrency?: string | null
  clientSecret?: string | null
  sandbox?: boolean
}

export function getTransportPaymentConfig() {
  return apiFetch<TransportPaymentConfig>(`${PAYMENTS_API}/config`, { cache: 'no-store' })
}

export function createTransportPayment(
  checkoutId: string,
  method: TransportPaymentMethod,
  draft: TransportPaymentDraft,
) {
  return apiFetch<TransportPaymentResult>(PAYMENTS_API, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...draft.booking, checkoutId, method, expectedAmount: draft.amount }),
  })
}

export function getTransportPayment(checkoutId: string, signal?: AbortSignal) {
  return apiFetch<TransportPaymentResult>(`${PAYMENTS_API}/${checkoutId}`, { signal, cache: 'no-store' })
}

export function confirmTransportPayment(checkoutId: string, cardNumber?: string) {
  return apiFetch<TransportPaymentResult>(`${PAYMENTS_API}/${checkoutId}/confirmation`, {
    method: 'POST',
    headers: cardNumber ? { 'Content-Type': 'application/json' } : undefined,
    body: cardNumber ? JSON.stringify({ cardNumber }) : undefined,
  })
}

export function cancelTransportPayment(checkoutId: string) {
  return apiFetch<TransportPaymentResult>(`${PAYMENTS_API}/${checkoutId}`, { method: 'DELETE' })
}
