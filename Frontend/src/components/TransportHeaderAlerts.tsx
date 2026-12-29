import { useEffect, useId, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Bell, CalendarCheck, FileText, MessageSquare } from 'lucide-react'
import { getUnreadTransportMessages, transportMessageReadEvent } from '@/lib/transportChat'
import {
  getTransportNotifications,
  markAllTransportNotificationsRead,
  markTransportNotificationRead,
  transportNotificationPath,
  type TransportNotificationInbox,
} from '@/lib/transportNotifications'
import { cn } from '@/lib/utils'

const shortcutClass = 'relative grid size-8 shrink-0 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink focus-visible:outline focus-visible:outline-2 focus-visible:outline-clay'
const dateFormat = new Intl.DateTimeFormat('fr-TN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Africa/Tunis' })
const emptyInbox: TransportNotificationInbox = { unreadCount: 0, notifications: [] }

function CountBadge({ count }: { count: number }) {
  return count > 0 && (
    <span aria-hidden="true" className="absolute -right-1 -top-1 grid h-4 min-w-4 place-items-center rounded-full bg-clay px-0.5 text-[9px] font-bold leading-none text-ink ring-1 ring-white">
      {count > 99 ? '99+' : count}
    </span>
  )
}

export function TransportHeaderAlerts({ live, demoMessageCount, onOpen }: {
  live: boolean
  demoMessageCount: number
  onOpen: () => void
}) {
  const [messageCount, setMessageCount] = useState(0)
  const [inbox, setInbox] = useState(emptyInbox)
  const [loading, setLoading] = useState(live)
  const [loadError, setLoadError] = useState(false)
  const [markError, setMarkError] = useState(false)
  const [markingAll, setMarkingAll] = useState(false)
  const [open, setOpen] = useState(false)
  const container = useRef<HTMLDivElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const refreshNow = useRef<() => void>(() => {})
  const inboxRevision = useRef(0)
  const panelId = useId()
  const location = useLocation()
  const totalMessages = live ? messageCount : demoMessageCount

  useEffect(() => {
    if (!live) return

    const request = new AbortController()
    let running = false
    let refreshQueued = false

    async function refresh() {
      if (request.signal.aborted || document.hidden) return
      if (running) {
        refreshQueued = true
        return
      }

      running = true
      const revision = inboxRevision.current
      const [messages, notifications] = await Promise.allSettled([
        getUnreadTransportMessages(request.signal),
        getTransportNotifications(request.signal),
      ])
      running = false
      if (request.signal.aborted) return

      if (messages.status === 'fulfilled') setMessageCount(messages.value.count)
      if (revision === inboxRevision.current) {
        setLoadError(notifications.status === 'rejected')
        if (notifications.status === 'fulfilled') setInbox(notifications.value)
        setLoading(false)
      }

      if (refreshQueued) {
        refreshQueued = false
        void refresh()
      }
    }

    refreshNow.current = refresh
    void refresh()
    const interval = window.setInterval(refresh, 5000)
    window.addEventListener(transportMessageReadEvent, refresh)
    window.addEventListener('focus', refresh)
    window.addEventListener('online', refresh)
    document.addEventListener('visibilitychange', refresh)

    return () => {
      request.abort()
      window.clearInterval(interval)
      window.removeEventListener(transportMessageReadEvent, refresh)
      window.removeEventListener('focus', refresh)
      window.removeEventListener('online', refresh)
      document.removeEventListener('visibilitychange', refresh)
      refreshNow.current = () => {}
    }
  }, [live])

  useEffect(() => {
    setOpen(false)
  }, [location.pathname, location.search])

  useEffect(() => {
    if (!open) return
    heading.current?.focus()

    function closeOutside(event: Event) {
      if (event.target instanceof Node && !container.current?.contains(event.target)) setOpen(false)
    }

    function closeOnEscape(event: KeyboardEvent) {
      if (event.key !== 'Escape' || event.defaultPrevented) return
      event.preventDefault()
      setOpen(false)
      trigger.current?.focus()
    }

    document.addEventListener('pointerdown', closeOutside)
    document.addEventListener('focusin', closeOutside)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('pointerdown', closeOutside)
      document.removeEventListener('focusin', closeOutside)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [open])

  function toggleBell() {
    if (open) {
      setOpen(false)
      return
    }
    onOpen()
    setOpen(true)
    refreshNow.current()
  }

  async function readNotification(id: string) {
    setMarkError(false)
    try {
      await markTransportNotificationRead(id)
      inboxRevision.current++
      refreshNow.current()
    } catch {
      setMarkError(true)
    }
  }

  async function readAllNotifications() {
    setMarkingAll(true)
    setMarkError(false)
    try {
      await markAllTransportNotificationsRead()
      inboxRevision.current++
      refreshNow.current()
    } catch {
      setMarkError(true)
    } finally {
      setMarkingAll(false)
    }
  }

  return (
    <div ref={container} className="flex items-center gap-1">
      <Link
        to="/app/messages"
        title="Messages"
        aria-label={totalMessages > 0 ? `Messages, ${totalMessages} non ${totalMessages === 1 ? 'lu' : 'lus'}` : 'Messages'}
        className={cn(shortcutClass, totalMessages > 0 && 'bg-clay/10 text-ink')}
      >
        <MessageSquare className="size-4" aria-hidden="true" />
        <CountBadge count={totalMessages} />
      </Link>

      {live && (
        <>
          <span className="sr-only" aria-live="polite" aria-atomic="true">
            {`${messageCount} ${messageCount === 1 ? 'message non lu' : 'messages non lus'}. ${inbox.unreadCount} ${inbox.unreadCount === 1 ? 'notification non lue' : 'notifications non lues'}.`}
          </span>
          <button
            ref={trigger}
            type="button"
            title="Notifications"
            aria-label={inbox.unreadCount > 0 ? `Notifications, ${inbox.unreadCount} non ${inbox.unreadCount === 1 ? 'lue' : 'lues'}` : 'Notifications'}
            aria-expanded={open}
            aria-controls={open ? panelId : undefined}
            onClick={toggleBell}
            className={cn(shortcutClass, (open || inbox.unreadCount > 0) && 'bg-clay/10 text-ink')}
          >
            <Bell className="size-4" aria-hidden="true" />
            <CountBadge count={inbox.unreadCount} />
          </button>

          {open && (
            <section
              id={panelId}
              aria-labelledby={`${panelId}-title`}
              className="absolute right-0 top-full z-10 mt-3 w-[min(23rem,calc(100vw_-_3.5rem))] overflow-hidden rounded-2xl border border-ink/[0.08] bg-white text-ink shadow-xl"
            >
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-ink/[0.08] px-4 py-3">
                <h2 ref={heading} id={`${panelId}-title`} tabIndex={-1} className="text-sm font-semibold focus:outline-none">Notifications</h2>
                {inbox.unreadCount > 0 && (
                  <button
                    type="button"
                    onClick={() => void readAllNotifications()}
                    disabled={markingAll}
                    className="rounded-md px-1.5 py-1 text-[11px] font-semibold text-ink-soft transition hover:bg-cream hover:text-ink disabled:opacity-50"
                  >
                    {markingAll ? 'Mise à jour…' : 'Tout marquer comme lu'}
                  </button>
                )}
              </div>

              {loadError && (
                <div role="status" className="flex flex-wrap items-center gap-2 px-4 py-3 text-xs text-rust">
                  <p>Impossible de charger les notifications.</p>
                  <button type="button" className="font-semibold underline" onClick={() => refreshNow.current()}>Réessayer</button>
                </div>
              )}
              {markError && <p role="status" className="px-4 py-3 text-xs text-rust">La mise à jour des notifications a échoué.</p>}
              {loading && <p role="status" className="px-4 py-5 text-sm text-ink-soft">Chargement…</p>}
              {!loading && !loadError && inbox.notifications.length === 0 && (
                <p className="px-4 py-5 text-sm text-ink-soft">Aucune notification pour le moment.</p>
              )}
              {inbox.notifications.length > 0 && (
                <ul className="max-h-[min(24rem,calc(100dvh_-_9rem))] divide-y divide-ink/[0.06] overflow-y-auto overscroll-contain">
                  {inbox.notifications.map((notification) => {
                    const isBooking = notification.type === 'NEW_BOOKING'
                    const Icon = isBooking ? CalendarCheck : FileText
                    return (
                      <li key={notification.id}>
                        <Link
                          to={transportNotificationPath(notification)}
                          onClick={() => {
                            setOpen(false)
                            if (!notification.read) void readNotification(notification.id)
                          }}
                          className={cn('flex items-start gap-2.5 px-4 py-3 outline-offset-[-2px] transition hover:bg-cream focus-visible:outline focus-visible:outline-2 focus-visible:outline-clay', !notification.read && 'bg-clay/[0.08]')}
                        >
                          <span className="grid size-8 shrink-0 place-items-center rounded-xl bg-cream-deep text-ink-soft">
                            <Icon className="size-4" aria-hidden="true" />
                          </span>
                          <span className="min-w-0 flex-1">
                            <span className="block text-xs font-semibold">{isBooking ? 'Nouvelle réservation' : 'Nouveau devis'}</span>
                            <span className="mt-0.5 block break-words text-xs text-ink-soft">
                              {notification.actorName} {isBooking ? 'a réservé un créneau.' : 'a envoyé un devis pour ta demande.'}
                            </span>
                            <time dateTime={notification.createdAt} className="mt-1 block text-[10px] text-ink-soft">
                              {dateFormat.format(new Date(notification.createdAt))}
                            </time>
                          </span>
                          {!notification.read && <span className="mt-1.5 size-2 shrink-0 rounded-full bg-clay"><span className="sr-only">Non lue</span></span>}
                        </Link>
                      </li>
                    )
                  })}
                </ul>
              )}
            </section>
          )}
        </>
      )}
    </div>
  )
}
