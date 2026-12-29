import { apiFetch } from './api'

export interface TransportNotification {
  id: string
  type: 'NEW_BOOKING' | 'NEW_QUOTE'
  targetId: string
  actorName: string
  createdAt: string
  read: boolean
}

export interface TransportNotificationInbox {
  unreadCount: number
  notifications: TransportNotification[]
}

const notificationsApi = '/transports/notifications'

export function getTransportNotifications(signal?: AbortSignal) {
  return apiFetch<TransportNotificationInbox>(notificationsApi, { signal, cache: 'no-store' })
}

export function markTransportNotificationRead(id: string) {
  return apiFetch<void>(`${notificationsApi}/${encodeURIComponent(id)}/lecture`, { method: 'PUT' })
}

export function markAllTransportNotificationsRead() {
  return apiFetch<void>(`${notificationsApi}/lecture`, { method: 'PUT' })
}

export function transportNotificationPath(notification: TransportNotification) {
  const query = notification.type === 'NEW_BOOKING'
    ? new URLSearchParams({ tab: 'reservations', reservation: notification.targetId })
    : new URLSearchParams({ tab: 'requests', request: notification.targetId })
  return `/demenagement?${query}`
}
