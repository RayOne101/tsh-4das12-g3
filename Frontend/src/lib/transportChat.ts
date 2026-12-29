import { apiFetch } from './api'

export type TransportContactKind = 'transporter' | 'request' | 'reservation' | 'quote'

export interface TransportChatSummary {
  id: string
  name: string
  lastMessage: string | null
  lastAt: string | null
  unread: number
}

export interface TransportChatMessage {
  id: string
  text: string
  createdAt: string
  mine: boolean
}

const chatApi = '/transports/conversations'
export const maxTransportMessageLength = 2000
export const transportMessageReadEvent = 'tsh:transport-message-read'

export function transportContactPath(kind: TransportContactKind, id: string) {
  const query = new URLSearchParams({ scope: 'transport', contact: kind, contactId: id })
  return `/app/messages?${query}`
}

export function listTransportConversations(signal?: AbortSignal) {
  return apiFetch<TransportChatSummary[]>(chatApi, { signal, cache: 'no-store' })
}

export function getUnreadTransportMessages(signal?: AbortSignal) {
  return apiFetch<{ count: number }>(`${chatApi}/non-lus`, { signal, cache: 'no-store' })
}

export function openTransportConversation(kind: TransportContactKind, id: string, signal?: AbortSignal) {
  return apiFetch<TransportChatSummary>(chatApi, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ kind, id }),
    signal,
  })
}

export function getTransportMessages(id: string, signal?: AbortSignal) {
  return apiFetch<TransportChatMessage[]>(`${chatApi}/${encodeURIComponent(id)}/messages`, { signal, cache: 'no-store' })
}

export function sendTransportMessage(id: string, text: string, signal?: AbortSignal) {
  return apiFetch<TransportChatMessage>(`${chatApi}/${encodeURIComponent(id)}/messages`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ text }),
    signal,
  })
}

export async function markTransportMessagesRead(id: string, messageId: string) {
  await apiFetch<void>(`${chatApi}/${encodeURIComponent(id)}/lecture`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ messageId }),
  })
  window.dispatchEvent(new Event(transportMessageReadEvent))
}
