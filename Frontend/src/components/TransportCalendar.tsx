import { useEffect, useState } from 'react'
import { ArrowRight, CalendarDays, ChevronLeft, ChevronRight, ToggleLeft, ToggleRight } from 'lucide-react'
import type { TransportProfile } from '@/lib/api'
import {
  addTransportDays,
  currentTransportClock,
  currentTransportDate,
  getTransportSchedule,
  setTransportSlot,
  type TransportReservation,
  type TransportSlot,
} from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

const hours = Array.from({ length: 24 }, (_, hour) => `${String(hour).padStart(2, '0')}:00`)
const weekdayFormat = new Intl.DateTimeFormat('fr-TN', { weekday: 'short', timeZone: 'UTC' })
const dateFormat = new Intl.DateTimeFormat('fr-TN', { dateStyle: 'full', timeZone: 'UTC' })
const weekFormat = new Intl.DateTimeFormat('fr-TN', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' })
const arrowClass = 'grid size-9 shrink-0 place-items-center rounded-full border border-ink/10 text-ink-soft transition hover:bg-cream hover:text-ink'

function calendarDate(date: string) {
  return new Date(`${date}T00:00:00Z`)
}

type Schedule = Awaited<ReturnType<typeof getTransportSchedule>>

function BookingDescription({ booking }: { booking: TransportReservation }) {
  return (
    <div className="min-w-0 space-y-0.5">
      <p className="flex flex-wrap items-center gap-x-1.5 gap-y-0.5 break-words font-semibold text-ink">
        <span>{booking.fromCity}</span>
        <ArrowRight className="size-3 shrink-0 text-clay-deep" aria-hidden="true" />
        <span>{booking.toCity}</span>
      </p>
      <p className="break-words text-ink-soft">{booking.studentName}</p>
    </div>
  )
}

export function TransportCalendar({ profile, revision, onCreateProfile }: {
  profile: TransportProfile | null
  revision: number
  onCreateProfile: () => void
}) {
  const today = currentTransportDate()
  const clock = currentTransportClock()
  const now = `${today}T${clock}`
  const [day, setDay] = useState(today)
  const [reload, setReload] = useState(0)
  const [snapshot, setSnapshot] = useState<{ key: string; schedule: Schedule } | null>(null)
  const [loadError, setLoadError] = useState<{ key: string; text: string } | null>(null)
  const [writeError, setWriteError] = useState<{ key: string; date: string; text: string } | null>(null)
  const [saving, setSaving] = useState<string | null>(null)
  const daysSinceMonday = (calendarDate(day).getUTCDay() + 6) % 7
  const from = addTransportDays(day, -daysSinceMonday)
  const to = addTransportDays(from, 6)
  const weekDays = Array.from({ length: 7 }, (_, offset) => addTransportDays(from, offset))
  const profileId = profile?.id
  const scope = `${profileId ?? ''}:${from}`
  const schedule = snapshot?.key === scope ? snapshot.schedule : null
  const error = loadError?.key === scope ? loadError.text : ''

  useEffect(() => {
    if (!profileId) return
    const request = new AbortController()
    getTransportSchedule(profileId, from, to, request.signal)
      .then((result) => {
        if (request.signal.aborted) return
        setSnapshot({ key: scope, schedule: result })
        setLoadError(null)
      })
      .catch(() => {
        if (!request.signal.aborted) setLoadError({ key: scope, text: 'Impossible de charger le planning.' })
      })
    return () => request.abort()
  }, [profileId, from, to, scope, reload, revision])

  useEffect(() => {
    if (!profileId) return
    const refresh = () => setReload((value) => value + 1)
    const timer = window.setInterval(() => {
      if (!document.hidden) refresh()
    }, 15_000)
    window.addEventListener('focus', refresh)
    return () => {
      window.removeEventListener('focus', refresh)
      window.clearInterval(timer)
    }
  }, [profileId])

  const bookings = schedule?.reservations.filter((booking) => booking.status === 'BOOKED') ?? []
  const bookedDates = new Set(bookings.map((booking) => booking.date))
  const availableDates = new Set(schedule?.slots.filter(({ date, time }) => (
    `${date}T${time}` > now
      && !bookings.some((booking) => booking.date === date && (!booking.time || booking.time === time))
  )).map(({ date }) => date))
  const selectedBookings = bookings.filter((booking) => booking.date === day)
  const unscheduled = selectedBookings.filter((booking) => !booking.time)
  const bookingsByTime = new Map(selectedBookings.map((booking) => [booking.time, booking]))
  const openTimes = new Set(schedule?.slots.filter((slot) => slot.date === day).map((slot) => slot.time))

  async function changeAvailability(slot: TransportSlot, available: boolean) {
    if (!profileId || saving) return
    setSaving(`${slot.date}T${slot.time}`)
    setWriteError(null)
    try {
      await setTransportSlot(profileId, slot, available)
      setSnapshot((current) => {
        if (current?.key !== scope) return current
        const slots = current.schedule.slots.filter(({ date, time }) => date !== slot.date || time !== slot.time)
        return { key: scope, schedule: { ...current.schedule, slots: available ? [...slots, slot] : slots } }
      })
    } catch (failure) {
      setWriteError({
        key: scope,
        date: slot.date,
        text: failure instanceof Error ? failure.message : 'Impossible de modifier ce créneau.',
      })
    } finally {
      setSaving(null)
      setReload((value) => value + 1)
    }
  }

  if (!profile) {
    return (
      <div className="flex flex-col items-start gap-3 rounded-2xl border border-ink/8 bg-cream/40 p-5">
        <p className="text-sm text-ink-soft">Crée ton profil transporteur pour publier tes créneaux.</p>
        <button type="button" className="btn-ink btn-sm" onClick={onCreateProfile}>Créer mon profil transporteur</button>
      </div>
    )
  }

  return (
    <section aria-label="Disponibilités de transport" className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <CalendarDays className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
          <p className="text-sm font-semibold capitalize">{weekFormat.formatRange(calendarDate(from), calendarDate(to))}</p>
        </div>
        <div className="flex items-center gap-1.5">
          <button type="button" className={arrowClass} aria-label="Semaine précédente" onClick={() => setDay(addTransportDays(day, -7))}>
            <ChevronLeft className="size-4" aria-hidden="true" />
          </button>
          <button type="button" className="btn-ghost btn-sm" onClick={() => setDay(today)}>Aujourd’hui</button>
          <button type="button" className={arrowClass} aria-label="Semaine suivante" onClick={() => setDay(addTransportDays(day, 7))}>
            <ChevronRight className="size-4" aria-hidden="true" />
          </button>
        </div>
      </div>

      <div role="group" aria-label="Jours de la semaine" className="grid grid-cols-7 gap-1 sm:gap-2">
        {weekDays.map((date) => {
          const selected = date === day
          const available = availableDates.has(date)
          const reserved = bookedDates.has(date)
          const weekday = calendarDate(date)
          return (
            <button
              key={date}
              type="button"
              aria-label={`${dateFormat.format(weekday)}${available ? ', créneaux libres' : ''}${reserved ? ', réservations' : ''}`}
              aria-current={date === today ? 'date' : undefined}
              aria-pressed={selected}
              className={cn(
                'flex min-w-0 flex-col items-center gap-0.5 rounded-xl border px-1 py-2 transition sm:gap-1 sm:py-2.5',
                selected ? 'border-ink bg-ink text-cream' : 'border-ink/8 bg-cream/45 text-ink hover:border-clay/45 hover:bg-clay-soft/50',
              )}
              onClick={() => setDay(date)}
            >
              <span className={cn('text-[10px] capitalize sm:text-xs', selected ? 'text-cream/75' : 'text-ink-soft')}>
                {weekdayFormat.format(weekday)}
              </span>
              <time dateTime={date} className="text-sm font-semibold tabular-nums sm:text-base">{weekday.getUTCDate()}</time>
              <span className="flex h-1.5 items-center gap-1" aria-hidden="true">
                {available && <span className={cn('size-1.5 rounded-full', selected ? 'bg-sage-soft' : 'bg-sage')} />}
                {reserved && <span className="size-1.5 rounded-[2px] bg-clay" />}
              </span>
            </button>
          )
        })}
      </div>

      <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1 border-t border-ink/8 pt-3">
        <h3 className="text-base font-bold capitalize">{dateFormat.format(calendarDate(day))}</h3>
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-soft">
          <span className="inline-flex items-center gap-1.5"><span className="size-1.5 rounded-full bg-sage" aria-hidden="true" /> Créneaux libres</span>
          <span className="inline-flex items-center gap-1.5"><span className="size-1.5 rounded-[2px] bg-clay" aria-hidden="true" /> Réservations</span>
          <span>Heure de Tunis</span>
        </div>
      </div>

      {error && (
        <div className="space-y-2">
          <p role="alert" className="text-sm text-rust">{error}</p>
          <button type="button" className="btn-ghost btn-sm" onClick={() => setReload((value) => value + 1)}>Réessayer</button>
        </div>
      )}
      {!error && !schedule && <p role="status" className="text-sm text-ink-soft">Chargement du planning…</p>}
      {writeError?.key === scope && writeError.date === day && <p role="alert" className="text-sm text-rust">{writeError.text}</p>}
      {Boolean(unscheduled.length) && (
        <div className="space-y-2 rounded-xl border border-clay/25 bg-clay-soft/45 p-3 text-[12px]">
          <p className="font-semibold text-ink">Horaire à préciser</p>
          <p className="text-ink-soft">Une réservation sans heure bloque les créneaux de cette journée.</p>
          <ul className="space-y-2">
            {unscheduled.map((booking) => <li key={booking.id}><BookingDescription booking={booking} /></li>)}
          </ul>
        </div>
      )}

      {schedule && (
        <ul className="grid gap-2 min-[460px]:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
          {hours.map((time) => {
            const booked = bookingsByTime.get(time)
            const open = openTimes.has(time)
            const past = `${day}T${time}` <= now
            const blocked = unscheduled.length > 0
            const canEdit = !booked && !blocked && !past && !error
            const status = booked ? 'Réservé' : blocked ? 'Indisponible' : past ? 'Passé' : open ? 'Libre' : 'Fermé'
            const statusColor = booked || blocked ? 'bg-clay-soft text-ink' : open && !past ? 'bg-sage-soft text-sage' : 'bg-cream text-ink-soft'
            return (
              <li
                key={time}
                className={cn('min-w-0 space-y-2 rounded-xl border px-3 py-2.5 text-xs', booked ? 'border-clay/25 bg-clay-soft/30' : 'border-ink/8')}
              >
                <div className="flex min-h-6 items-center justify-between gap-2">
                  <time dateTime={`${day}T${time}`} className="shrink-0 font-semibold tabular-nums text-ink">{time}</time>
                  {canEdit ? (
                    <button
                      type="button"
                      aria-label={`Disponibilité du créneau de ${time}`}
                      aria-pressed={open}
                      title={open ? 'Fermer ce créneau' : 'Ouvrir ce créneau'}
                      disabled={saving !== null}
                      onClick={() => { void changeAvailability({ date: day, time }, !open) }}
                      className={cn(
                        'inline-flex min-h-7 cursor-pointer items-center gap-1 rounded-full border border-transparent px-2.5 text-[11px] font-semibold transition hover:border-current disabled:cursor-wait disabled:opacity-55',
                        statusColor,
                      )}
                    >
                      {open ? <ToggleRight className="size-3.5" aria-hidden="true" /> : <ToggleLeft className="size-3.5" aria-hidden="true" />}
                      {saving === `${day}T${time}` ? 'Enregistrement…' : status}
                    </button>
                  ) : (
                    <span className={cn('rounded-full px-2 py-0.5 text-[11px] font-semibold', statusColor)}>{status}</span>
                  )}
                </div>
                {booked && <BookingDescription booking={booked} />}
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}
