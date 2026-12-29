import { useEffect, useMemo, useState } from 'react'
import {
  ArrowRight,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  Clock,
  Plus,
  Trash2,
  X,
} from 'lucide-react'
import { TransportContactLink } from '@/components/TransportActivityCards'
import { TransportMoveAttachments } from '@/components/TransportMoveAttachments'
import { TransportPaymentBadge } from '@/components/TransportPaymentBadge'
import type { TransportProfile } from '@/lib/api'
import {
  currentTransportDateTime,
  formatTransportTime,
  getTransportSchedule,
  isUpcomingTransportTime,
  setTransportSlot,
  type TransportReservation,
  type TransportSlot,
} from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

const HOURS = Array.from({ length: 24 }, (_, hour) => `${String(hour).padStart(2, '0')}:00`)
const WEEKDAYS = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim']
const monthTitleFormat = new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric', timeZone: 'UTC' })
const fullDateFormat = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'full', timeZone: 'UTC' })
const navButtonClass = 'grid size-7 shrink-0 place-items-center rounded-full border border-ink/10 bg-white text-ink-soft transition enabled:hover:border-ink/25 enabled:hover:bg-cream enabled:hover:text-ink disabled:opacity-35'

type Schedule = Awaited<ReturnType<typeof getTransportSchedule>>

function parseUtcDate(date: string) {
  return new Date(`${date}T00:00:00Z`)
}

function toIsoDate(date: Date) {
  return date.toISOString().slice(0, 10)
}

function monthBounds(monthKey: string) {
  const [year, month] = monthKey.split('-').map(Number)
  const first = new Date(Date.UTC(year, month - 1, 1))
  const last = new Date(Date.UTC(year, month, 0))
  return {
    from: toIsoDate(first),
    to: toIsoDate(last),
    firstDate: first,
    daysInMonth: last.getUTCDate(),
  }
}

function shiftMonth(monthKey: string, delta: number) {
  const [year, month] = monthKey.split('-').map(Number)
  return toIsoDate(new Date(Date.UTC(year, month - 1 + delta, 1))).slice(0, 7)
}

function buildCalendarCells(monthKey: string) {
  const { firstDate, daysInMonth } = monthBounds(monthKey)
  // Convert Sunday=0..Saturday=6 into Monday=0..Sunday=6
  const startOffset = (firstDate.getUTCDay() + 6) % 7
  const totalCells = Math.ceil((startOffset + daysInMonth) / 7) * 7
  const gridStart = new Date(firstDate)
  gridStart.setUTCDate(firstDate.getUTCDate() - startOffset)

  return Array.from({ length: totalCells }, (_, index) => {
    const cellDate = new Date(gridStart)
    cellDate.setUTCDate(gridStart.getUTCDate() + index)
    const iso = toIsoDate(cellDate)
    return {
      iso,
      dayNumber: cellDate.getUTCDate(),
      monthKey: iso.slice(0, 7),
      inCurrentMonth: iso.slice(0, 7) === monthKey,
    }
  })
}

function formatMonthTitle(monthKey: string) {
  const label = monthTitleFormat.format(parseUtcDate(`${monthKey}-01`))
  return label.charAt(0).toUpperCase() + label.slice(1)
}

function BookingDescription({ booking }: { booking: TransportReservation }) {
  return (
    <div className="min-w-0 space-y-1 text-xs">
      <p className="flex flex-wrap items-center gap-x-1.5 gap-y-0.5 break-words font-semibold text-ink">
        <span>{booking.fromCity}</span>
        <ArrowRight className="size-3 shrink-0 text-clay-deep" aria-hidden="true" />
        <span>{booking.toCity}</span>
      </p>
      <p className="break-words text-ink-soft">{booking.studentName}</p>
      <TransportPaymentBadge booking={booking} />
      <TransportMoveAttachments move={booking} />
      <TransportContactLink kind="reservation" id={booking.id} name={booking.studentName} className="mt-1.5" />
    </div>
  )
}

export function TransportCalendar({ profile, revision, onCreateProfile }: {
  profile: TransportProfile | null
  revision: number
  onCreateProfile: () => void
}) {
  const now = currentTransportDateTime()
  const today = now.slice(0, 10)
  const currentMonth = today.slice(0, 7)

  const [monthKey, setMonthKey] = useState(currentMonth)
  const [selectedDay, setSelectedDay] = useState(today)
  const [adding, setAdding] = useState(false)
  const [pickedHours, setPickedHours] = useState<string[]>([])
  const [reload, setReload] = useState(0)
  const [snapshot, setSnapshot] = useState<{ key: string; schedule: Schedule } | null>(null)
  const [loadError, setLoadError] = useState<{ key: string; text: string } | null>(null)
  const [writeError, setWriteError] = useState<{ key: string; date: string; text: string } | null>(null)
  const [busyKey, setBusyKey] = useState<string | null>(null)

  const { from, to } = useMemo(() => monthBounds(monthKey), [monthKey])
  const calendarCells = useMemo(() => buildCalendarCells(monthKey), [monthKey])

  const profileId = profile?.id
  const scope = `${profileId ?? ''}:${monthKey}`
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

  const activeBookings = useMemo(() => (
    schedule?.reservations.filter((booking) => (
      booking.status === 'BOOKED' && isUpcomingTransportTime(booking, now)
    )) ?? []
  ), [schedule, now])

  const upcomingSlots = useMemo(() => (
    schedule?.slots.filter((slot) => isUpcomingTransportTime(slot, now)) ?? []
  ), [schedule, now])

  const bookedCountByDate = useMemo(() => {
    const map = new Map<string, number>()
    for (const booking of activeBookings) {
      map.set(booking.date, (map.get(booking.date) ?? 0) + 1)
    }
    return map
  }, [activeBookings])

  const freeCountByDate = useMemo(() => {
    const map = new Map<string, number>()
    for (const slot of upcomingSlots) {
      const blocked = activeBookings.some((b) => b.date === slot.date && (!b.time || b.time === slot.time))
      if (!blocked) map.set(slot.date, (map.get(slot.date) ?? 0) + 1)
    }
    return map
  }, [upcomingSlots, activeBookings])

  const selectedBookings = activeBookings
    .filter((booking) => booking.date === selectedDay)
    .sort((a, b) => (a.time ?? '00:00').localeCompare(b.time ?? '00:00'))
  const unscheduled = selectedBookings.filter((booking) => !booking.time)
  const scheduledBookings = selectedBookings.filter((booking) => Boolean(booking.time))
  const bookedTimes = new Set(scheduledBookings.map((booking) => booking.time as string))

  const dayFreeSlots = unscheduled.length
    ? []
    : upcomingSlots
        .filter((slot) => slot.date === selectedDay && !bookedTimes.has(slot.time))
        .map((slot) => slot.time)
        .sort()
  const openTimes = new Set(dayFreeSlots)

  const addableHours = unscheduled.length
    ? []
    : HOURS.filter((time) => (
        !openTimes.has(time)
        && !bookedTimes.has(time)
        && isUpcomingTransportTime({ date: selectedDay, time }, now)
      ))

  const monthFreeTotal = Array.from(freeCountByDate.values()).reduce((sum, value) => sum + value, 0)
  const monthBookedTotal = activeBookings.length
  const isPastDay = selectedDay < today
  const canOpenAdder = Boolean(schedule && !error && !isPastDay && unscheduled.length === 0 && addableHours.length > 0)

  function selectDate(iso: string, cellMonth: string) {
    setSelectedDay(iso)
    setAdding(false)
    setPickedHours([])
    setWriteError(null)
    if (cellMonth !== monthKey) setMonthKey(cellMonth)
  }

  function changeMonth(delta: number) {
    const nextMonth = shiftMonth(monthKey, delta)
    if (nextMonth < currentMonth) return
    setMonthKey(nextMonth)
    setAdding(false)
    setPickedHours([])
    setWriteError(null)
    const { from: nextFrom } = monthBounds(nextMonth)
    setSelectedDay(nextMonth === currentMonth ? today : nextFrom)
  }

  function togglePickedHour(time: string) {
    setPickedHours((current) => (
      current.includes(time) ? current.filter((item) => item !== time) : [...current, time].sort()
    ))
  }

  async function addSelectedSlots() {
    if (!profileId || busyKey || pickedHours.length === 0) return
    const hoursToAdd = [...pickedHours]
    setBusyKey('add')
    setWriteError(null)
    const added: TransportSlot[] = []
    let firstError: string | null = null

    for (const time of hoursToAdd) {
      const slot: TransportSlot = { date: selectedDay, time }
      try {
        await setTransportSlot(profileId, slot, true)
        added.push(slot)
      } catch (failure) {
        firstError = failure instanceof Error ? failure.message : `Impossible d’ajouter le créneau ${time}.`
        break
      }
    }

    if (added.length > 0) {
      setSnapshot((current) => {
        if (current?.key !== scope) return current
        const existingKeys = new Set(current.schedule.slots.map((s) => `${s.date}T${s.time}`))
        const nextSlots = [...current.schedule.slots]
        for (const slot of added) {
          if (!existingKeys.has(`${slot.date}T${slot.time}`)) nextSlots.push(slot)
        }
        return { key: scope, schedule: { ...current.schedule, slots: nextSlots } }
      })
    }

    if (firstError) {
      setWriteError({ key: scope, date: selectedDay, text: firstError })
      setPickedHours(hoursToAdd.filter((time) => !added.some((slot) => slot.time === time)))
    } else {
      setPickedHours([])
      setAdding(false)
    }

    setBusyKey(null)
    setReload((value) => value + 1)
  }

  async function removeSlot(time: string) {
    if (!profileId || busyKey) return
    const slot: TransportSlot = { date: selectedDay, time }
    setBusyKey(`${selectedDay}T${time}`)
    setWriteError(null)
    try {
      await setTransportSlot(profileId, slot, false)
      setSnapshot((current) => {
        if (current?.key !== scope) return current
        return {
          key: scope,
          schedule: {
            ...current.schedule,
            slots: current.schedule.slots.filter((s) => s.date !== slot.date || s.time !== slot.time),
          },
        }
      })
    } catch (failure) {
      setWriteError({
        key: scope,
        date: selectedDay,
        text: failure instanceof Error ? failure.message : 'Impossible de supprimer ce créneau.',
      })
    } finally {
      setBusyKey(null)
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
    <section aria-label="Disponibilités de transport" className="grid gap-3.5 lg:grid-cols-2 lg:items-stretch">
      {/* LEFT: Classic square full-month calendar */}
      <div className="flex flex-col rounded-2xl border border-ink/[0.08] bg-cream/30 p-3">
        <div className="mb-2 flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <CalendarDays className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
            <h3 className="truncate text-sm font-bold text-ink">{formatMonthTitle(monthKey)}</h3>
          </div>
          <div className="flex items-center gap-1">
            <button
              type="button"
              className={navButtonClass}
              aria-label="Mois précédent"
              disabled={monthKey <= currentMonth}
              onClick={() => changeMonth(-1)}
            >
              <ChevronLeft className="size-4" aria-hidden="true" />
            </button>
            {monthKey !== currentMonth && (
              <button
                type="button"
                className="rounded-full border border-ink/10 bg-white px-2.5 py-1 text-[11px] font-semibold text-ink-soft transition hover:border-ink/25 hover:text-ink"
                onClick={() => selectDate(today, currentMonth)}
              >
                Aujourd’hui
              </button>
            )}
            <button
              type="button"
              className={navButtonClass}
              aria-label="Mois suivant"
              onClick={() => changeMonth(1)}
            >
              <ChevronRight className="size-4" aria-hidden="true" />
            </button>
          </div>
        </div>

        {/* Weekday headers */}
        <div className="mb-1 grid grid-cols-7 gap-1 text-center text-[10px] font-semibold uppercase tracking-[0.06em] text-ink-soft" aria-hidden="true">
          {WEEKDAYS.map((label) => (
            <span key={label} className="py-0.5">{label}</span>
          ))}
        </div>

        {/* Square month grid */}
        <div role="grid" aria-label={`Calendrier de ${formatMonthTitle(monthKey)}`} className="mb-2 grid grid-cols-7 gap-1">
          {calendarCells.map((cell) => {
            const isSelected = cell.iso === selectedDay
            const isToday = cell.iso === today
            const isPast = cell.inCurrentMonth && cell.iso < today
            const freeCount = cell.inCurrentMonth ? (freeCountByDate.get(cell.iso) ?? 0) : 0
            const bookedCount = cell.inCurrentMonth ? (bookedCountByDate.get(cell.iso) ?? 0) : 0

            return (
              <button
                key={cell.iso}
                type="button"
                onClick={() => selectDate(cell.iso, cell.monthKey)}
                disabled={cell.monthKey < currentMonth}
                aria-current={isToday ? 'date' : undefined}
                aria-pressed={isSelected}
                aria-label={`${fullDateFormat.format(parseUtcDate(cell.iso))}${freeCount > 0 ? `, ${freeCount} créneau${freeCount > 1 ? 'x' : ''} libre${freeCount > 1 ? 's' : ''}` : ''}${bookedCount > 0 ? `, ${bookedCount} réservation${bookedCount > 1 ? 's' : ''}` : ''}`}
                className={cn(
                  'relative flex h-9 flex-col items-center justify-center rounded-lg border text-[11.5px] font-semibold sm:h-10 transition focus-visible:outline-2 focus-visible:outline-offset-0 focus-visible:outline-clay disabled:cursor-default disabled:opacity-25',
                  isSelected
                    ? 'border-ink bg-ink text-cream shadow-xs'
                    : cell.inCurrentMonth
                      ? isToday
                        ? 'border-clay/60 bg-white text-ink hover:bg-clay-soft/45'
                        : isPast
                          ? 'border-transparent bg-transparent text-ink-soft/50 hover:bg-white/70'
                          : 'border-ink/[0.06] bg-white text-ink hover:border-clay/45 hover:bg-clay-soft/35'
                      : 'border-transparent bg-transparent text-ink-soft/40 hover:bg-white/60',
                )}
              >
                <time dateTime={cell.iso} className="tabular-nums">{cell.dayNumber}</time>
                {(freeCount > 0 || bookedCount > 0) && (
                  <span className="absolute bottom-1 flex items-center gap-0.5" aria-hidden="true">
                    {freeCount > 0 && (
                      <span className={cn('size-1.5 rounded-full', isSelected ? 'bg-sage-soft' : 'bg-sage')} />
                    )}
                    {bookedCount > 0 && (
                      <span className={cn('size-1.5 rounded-[2px]', isSelected ? 'bg-clay-soft' : 'bg-clay')} />
                    )}
                  </span>
                )}
              </button>
            )
          })}
        </div>

        {/* Compact legend & month totals */}
        <div className="mt-2 flex flex-wrap items-center justify-between gap-2 border-t border-ink/[0.08] pt-2 text-[10.5px] text-ink-soft lg:mt-auto">
          <div className="flex items-center gap-3">
            <span className="inline-flex items-center gap-1.5">
              <span className="size-2 rounded-full bg-sage" aria-hidden="true" /> Libre ({monthFreeTotal})
            </span>
            <span className="inline-flex items-center gap-1.5">
              <span className="size-2 rounded-[2px] bg-clay" aria-hidden="true" /> Réservé ({monthBookedTotal})
            </span>
          </div>
          <span>Heure de Tunis</span>
        </div>
      </div>

      {/* RIGHT: Selected day panel with clean "+" add slot button */}
      <div className="flex min-w-0 flex-col space-y-3 rounded-2xl border border-ink/[0.08] bg-white p-3.5">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-ink/[0.08] pb-2.5">
          <div className="min-w-0">
            <h3 className="text-base font-bold capitalize text-ink">
              {fullDateFormat.format(parseUtcDate(selectedDay))}
            </h3>
            <p className="mt-0.5 text-xs text-ink-soft">
              {isPastDay
                ? 'Date passée (lecture seule).'
                : `${dayFreeSlots.length} créneau${dayFreeSlots.length > 1 ? 'x' : ''} libre${dayFreeSlots.length > 1 ? 's' : ''} · ${selectedBookings.length} réservation${selectedBookings.length > 1 ? 's' : ''}`}
            </p>
          </div>

          <button
            type="button"
            disabled={!canOpenAdder || busyKey !== null}
            aria-expanded={adding}
            aria-label="Ajouter un créneau"
            onClick={() => {
              setAdding((open) => !open)
              setPickedHours([])
              setWriteError(null)
            }}
            className={cn(
              'inline-flex min-h-8 shrink-0 items-center gap-1.5 rounded-full px-3 text-[11.5px] font-semibold transition disabled:cursor-not-allowed disabled:opacity-40',
              adding
                ? 'border border-ink/15 bg-white text-ink hover:bg-cream'
                : 'bg-ink text-cream shadow-xs hover:bg-clay hover:text-ink',
            )}
          >
            {adding ? <X className="size-3.5" aria-hidden="true" /> : <Plus className="size-4 stroke-[2.4]" aria-hidden="true" />}
            <span>{adding ? 'Fermer' : 'Ajouter un créneau'}</span>
          </button>
        </div>

        {error && (
          <div className="space-y-2 rounded-xl border border-rust/20 bg-rust-soft/40 p-3.5">
            <p role="alert" className="text-sm text-rust">{error}</p>
            <button type="button" className="btn-ghost btn-sm" onClick={() => setReload((value) => value + 1)}>Réessayer</button>
          </div>
        )}
        {!error && !schedule && <p role="status" className="text-sm text-ink-soft">Chargement du planning…</p>}
        {writeError?.key === scope && writeError.date === selectedDay && (
          <p role="alert" className="rounded-xl bg-rust-soft/50 px-3 py-2 text-xs font-medium text-rust">{writeError.text}</p>
        )}

        {/* Inline Add Slot Picker (only visible after clicking "+") */}
        {adding && canOpenAdder && (
          <div className="space-y-2.5 rounded-xl border border-clay/30 bg-clay-soft/25 p-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-xs font-bold text-ink">
                Choisis une ou plusieurs heures libres
              </p>
              {pickedHours.length > 0 && (
                <button
                  type="button"
                  onClick={() => setPickedHours([])}
                  className="text-[11px] font-semibold text-ink-soft hover:text-ink"
                >
                  Tout décocher ({pickedHours.length})
                </button>
              )}
            </div>

            <div role="group" aria-label="Heures disponibles à ajouter" className="flex flex-wrap gap-1.5">
              {addableHours.map((time) => {
                const selected = pickedHours.includes(time)
                return (
                  <button
                    key={time}
                    type="button"
                    aria-pressed={selected}
                    disabled={busyKey !== null}
                    onClick={() => togglePickedHour(time)}
                    className={cn(
                      'rounded-full border px-2.5 py-1 text-[11px] font-semibold tabular-nums transition disabled:opacity-50',
                      selected
                        ? 'border-sage bg-sage text-white shadow-xs'
                        : 'border-ink/12 bg-white text-ink hover:border-sage/60 hover:bg-sage-soft/40',
                    )}
                  >
                    {time}
                  </button>
                )
              })}
            </div>

            <div className="flex flex-wrap items-center justify-end gap-2 border-t border-ink/[0.06] pt-3">
              <button
                type="button"
                disabled={busyKey !== null}
                onClick={() => { setAdding(false); setPickedHours([]) }}
                className="btn-ghost btn-sm"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={pickedHours.length === 0 || busyKey !== null}
                onClick={() => { void addSelectedSlots() }}
                className="btn-primary btn-sm"
              >
                <Plus className="size-3.5" aria-hidden="true" />
                {busyKey === 'add'
                  ? 'Ajout…'
                  : pickedHours.length > 1
                    ? `Ajouter ${pickedHours.length} créneaux`
                    : 'Ajouter ce créneau'}
              </button>
            </div>
          </div>
        )}

        {/* Unscheduled booking notice */}
        {unscheduled.length > 0 && (
          <div className="space-y-2 rounded-2xl border border-clay/25 bg-clay-soft/40 p-4 text-xs">
            <p className="font-semibold text-ink">Réservé · horaire à préciser</p>
            <p className="text-ink-soft">Une réservation sans heure bloque l’ajout de créneaux sur cette journée.</p>
            <ul className="space-y-2">
              {unscheduled.map((booking) => <li key={booking.id}><BookingDescription booking={booking} /></li>)}
            </ul>
          </div>
        )}

        {/* Scheduled Reservations */}
        {schedule && scheduledBookings.length > 0 && (
          <div className="space-y-2">
            <h4 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-[0.12em] text-ink-soft">
              <span className="size-2 rounded-[2px] bg-clay" aria-hidden="true" />
              Réservations ({scheduledBookings.length})
            </h4>
            <ul className="grid gap-2.5 sm:grid-cols-2">
              {scheduledBookings.map((booking) => (
                <li
                  key={booking.id}
                  className="space-y-2 rounded-2xl border border-clay/25 bg-clay-soft/25 p-3.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="inline-flex items-center gap-1.5 text-xs font-bold tabular-nums text-ink">
                      <Clock className="size-3.5 text-clay-deep" aria-hidden="true" />
                      {formatTransportTime(booking.time as string)}
                    </span>
                    <span className="rounded-full bg-clay-soft px-2.5 py-0.5 text-[10.5px] font-semibold text-clay-deep">
                      Réservé
                    </span>
                  </div>
                  <BookingDescription booking={booking} />
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Free published slots */}
        {schedule && dayFreeSlots.length > 0 && (
          <div className="space-y-2">
            <h4 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-[0.12em] text-ink-soft">
              <span className="size-2 rounded-full bg-sage" aria-hidden="true" />
              Créneaux libres ({dayFreeSlots.length})
            </h4>
            <ul className="flex flex-wrap gap-2">
              {dayFreeSlots.map((time) => {
                const isRemoving = busyKey === `${selectedDay}T${time}`
                return (
                  <li
                    key={time}
                    className="inline-flex items-center gap-2 rounded-xl border border-sage/25 bg-sage-soft/35 pl-3 pr-1.5 py-1.5 text-xs"
                  >
                    <time dateTime={`${selectedDay}T${time}`} className="font-bold tabular-nums text-ink">
                      {time}
                    </time>
                    <span className="rounded-full bg-white/80 px-2 py-0.5 text-[10px] font-semibold text-sage">
                      Libre
                    </span>
                    <button
                      type="button"
                      disabled={busyKey !== null}
                      aria-label={`Supprimer le créneau de ${time}`}
                      title="Supprimer ce créneau"
                      onClick={() => { void removeSlot(time) }}
                      className="grid size-6 place-items-center rounded-lg text-ink-soft transition hover:bg-white hover:text-rust disabled:opacity-45"
                    >
                      <Trash2 className={cn('size-3.5', isRemoving && 'animate-pulse')} aria-hidden="true" />
                    </button>
                  </li>
                )
              })}
            </ul>
          </div>
        )}

        {/* Calm empty state */}
        {schedule && !error && !adding && dayFreeSlots.length === 0 && scheduledBookings.length === 0 && unscheduled.length === 0 && (
          <div className="flex flex-col items-start gap-2.5 rounded-xl border border-dashed border-ink/15 bg-cream/25 p-3.5 sm:flex-row sm:items-center sm:justify-between">
            <div className="space-y-0.5">
              <p className="text-sm font-semibold text-ink">Aucun créneau pour cette date</p>
              <p className="text-xs text-ink-soft">
                {isPastDay || addableHours.length === 0
                  ? 'Aucun horaire restant ne peut être ajouté pour cette journée.'
                  : 'Clique sur « Ajouter un créneau » pour publier tes disponibilités.'}
              </p>
            </div>
            {canOpenAdder && (
              <button
                type="button"
                onClick={() => setAdding(true)}
                className="btn-ghost btn-sm shrink-0 border border-ink/15 bg-white"
              >
                <Plus className="size-3.5" aria-hidden="true" />
                Ajouter
              </button>
            )}
          </div>
        )}
      </div>
    </section>
  )
}
