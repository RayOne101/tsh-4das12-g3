import { useEffect, useMemo, useRef, useState } from 'react'
import {
  ArrowRight,
  BarChart3,
  CalendarClock,
  CalendarDays,
  ChevronRight,
  Clock,
  Coins,
  FileText,
  MapPin,
  Package,
  RefreshCw,
  Route,
  TrendingUp,
  Truck,
  X,
} from 'lucide-react'
import { TransportPaymentBadge } from '@/components/TransportPaymentBadge'
import { type TransportProfile } from '@/lib/api'
import {
  addTransportDays,
  currentTransportDate,
  currentTransportDateTime,
  formatTransportDate,
  formatTransportPrice,
  formatTransportTime,
  getTransportSchedule,
  isUpcomingMove,
  isUpcomingTransportTime,
  type TransportActivity,
  type TransportReservation,
  type TransportSlot,
} from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

interface TransportDashboardProps {
  profile: TransportProfile | null
  activity?: TransportActivity
  loading: boolean
  error: string
  revision: number
  onRetry: () => void
  onCreateProfile: () => void
  onOpenTab: (tab: 'calendar' | 'requests' | 'reservations', target?: { reservationId?: string }) => void
}

type PeriodKey = 'all' | 'month' | '30d' | 'upcoming'
type ChartMetric = 'revenue' | 'count'
type SegmentKey = 'paid' | 'cash' | 'cancelled' | 'other'

interface MonthBucket {
  key: string
  label: string
  fullLabel: string
  paidAmount: number
  cashAmount: number
  otherAmount: number
  totalRevenue: number
  bookedCount: number
  paidCount: number
  cashCount: number
  cancelledCount: number
  reservations: TransportReservation[]
}

const PERIODS: { key: PeriodKey; label: string }[] = [
  { key: 'all', label: 'Tout' },
  { key: 'month', label: 'Ce mois' },
  { key: '30d', label: '30 derniers j.' },
  { key: 'upcoming', label: 'À venir' },
]

const shortMonthFormat = new Intl.DateTimeFormat('fr-FR', { month: 'short', year: '2-digit' })
const longMonthFormat = new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric' })
const percentFormat = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 })

const cardSurface = 'rounded-2xl border border-ink/[0.07] bg-white'

function hasValidAmount(reservation: TransportReservation): reservation is TransportReservation & { amount: number } {
  return typeof reservation.amount === 'number' && Number.isFinite(reservation.amount) && reservation.amount >= 0
}

function monthKeyToDate(key: string) {
  return new Date(`${key}-01T00:00:00Z`)
}

function shiftMonthKey(key: string, delta: number) {
  const date = monthKeyToDate(key)
  date.setUTCMonth(date.getUTCMonth() + delta)
  return date.toISOString().slice(0, 7)
}

function formatMonthLabel(key: string, long = false) {
  const date = monthKeyToDate(key)
  if (Number.isNaN(date.getTime())) return key
  const raw = (long ? longMonthFormat : shortMonthFormat).format(date)
  return raw.charAt(0).toUpperCase() + raw.slice(1)
}

function formatNiceMax(value: number) {
  if (value <= 0) return 4
  const magnitude = 10 ** Math.floor(Math.log10(value))
  const normalized = value / magnitude
  const step = normalized <= 1.2 ? 1.2 : normalized <= 2 ? 2 : normalized <= 4 ? 4 : normalized <= 5 ? 5 : normalized <= 8 ? 8 : 10
  return Math.ceil(step * magnitude)
}

function paymentCategory(reservation: TransportReservation): Exclude<SegmentKey, 'cancelled'> {
  if (reservation.paymentStatus === 'PAID') return 'paid'
  if (reservation.paymentStatus === 'CASH_DUE') return 'cash'
  return 'other'
}

export function TransportDashboard({
  profile,
  activity,
  loading,
  error,
  revision,
  onRetry,
  onCreateProfile,
  onOpenTab,
}: TransportDashboardProps) {
  const [period, setPeriod] = useState<PeriodKey>('all')
  const [metric, setMetric] = useState<ChartMetric>('revenue')
  const [hoveredMonth, setHoveredMonth] = useState<string | null>(null)
  const [selectedMonth, setSelectedMonth] = useState<string | null>(null)
  const [activeSegment, setActiveSegment] = useState<SegmentKey | null>(null)
  const [scheduleState, setScheduleState] = useState<{
    key: string
    slots: TransportSlot[]
    bookedCount: number
    error: boolean
  } | null>(null)
  const detailDialogRef = useRef<HTMLDialogElement>(null)

  const today = currentTransportDate()
  const now = currentTransportDateTime()
  const rangeEnd = addTransportDays(today, 13)
  const scheduleKey = profile ? `${profile.id}:${today}:${revision}` : ''

  useEffect(() => {
    if (!profile) return
    const controller = new AbortController()
    getTransportSchedule(profile.id, today, rangeEnd, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return
        const upcomingOpenSlots = data.slots.filter((slot) => isUpcomingTransportTime(slot, now))
        const upcomingBookings = data.reservations.filter(
          (booking) => booking.status === 'BOOKED' && isUpcomingTransportTime(booking, now),
        )
        const freeSlots = upcomingOpenSlots.filter(
          (slot) => !upcomingBookings.some((b) => b.date === slot.date && (!b.time || b.time === slot.time)),
        )
        setScheduleState({
          key: scheduleKey,
          slots: freeSlots,
          bookedCount: upcomingBookings.length,
          error: false,
        })
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setScheduleState({ key: scheduleKey, slots: [], bookedCount: 0, error: true })
        }
      })
    return () => controller.abort()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [profile?.id, today, rangeEnd, scheduleKey])

  useEffect(() => {
    const dialog = detailDialogRef.current
    if (!dialog) return
    if (selectedMonth && !dialog.open) dialog.showModal()
    if (!selectedMonth && dialog.open) dialog.close()
  }, [selectedMonth])

  const stats = useMemo(() => {
    if (!profile) return null
    const allCarrierReservations = (activity?.reservations ?? []).filter(
      (reservation) => reservation.transporterId === profile.id && !reservation.own,
    )
    const carrierQuotes = (activity?.quotes ?? []).filter((quote) => quote.transporterId === profile.id)
    const openRequests = (activity?.requests ?? []).filter(
      (request) => !request.own && request.status === 'OPEN' && isUpcomingMove(request.date),
    )

    const currentMonth = today.slice(0, 7)
    const thirtyDaysAgo = addTransportDays(today, -29)

    const filteredReservations = allCarrierReservations.filter((reservation) => {
      if (period === 'all') return true
      if (period === 'month') return reservation.date.slice(0, 7) === currentMonth
      if (period === '30d') return reservation.date >= thirtyDaysAgo && reservation.date <= today
      return isUpcomingTransportTime(reservation, now)
    })

    const booked = filteredReservations.filter((reservation) => reservation.status === 'BOOKED')
    const cancelled = filteredReservations.filter((reservation) => reservation.status === 'CANCELLED')

    let paidAmount = 0
    let cashAmount = 0
    let otherAmount = 0
    let paidCount = 0
    let cashCount = 0
    let otherCount = 0
    let missingAmountCount = 0
    let directCount = 0
    let fromQuoteCount = 0

    for (const reservation of booked) {
      if (reservation.offerId) fromQuoteCount += 1
      else directCount += 1

      const category = paymentCategory(reservation)
      const amount = hasValidAmount(reservation) ? reservation.amount : null
      if (amount === null) missingAmountCount += 1

      if (category === 'paid') {
        paidCount += 1
        paidAmount += amount ?? 0
      } else if (category === 'cash') {
        cashCount += 1
        cashAmount += amount ?? 0
      } else {
        otherCount += 1
        otherAmount += amount ?? 0
      }
    }

    const totalRevenue = paidAmount + cashAmount + otherAmount
    const pricedCount = booked.length - missingAmountCount
    const averageTicket = pricedCount > 0 ? totalRevenue / pricedCount : null
    const upcomingBooked = allCarrierReservations
      .filter((reservation) => reservation.status === 'BOOKED' && isUpcomingTransportTime(reservation, now))
      .sort((a, b) => `${a.date}T${a.time ?? '23:59'}`.localeCompare(`${b.date}T${b.time ?? '23:59'}`))
    const upcomingInPeriodCount = booked.filter((reservation) => isUpcomingTransportTime(reservation, now)).length
    const cancellationRate = filteredReservations.length > 0 ? (cancelled.length / filteredReservations.length) * 100 : 0

    const bucketMap = new Map<string, MonthBucket>()
    const ensureBucket = (key: string) => {
      let bucket = bucketMap.get(key)
      if (!bucket) {
        bucket = {
          key,
          label: formatMonthLabel(key),
          fullLabel: formatMonthLabel(key, true),
          paidAmount: 0,
          cashAmount: 0,
          otherAmount: 0,
          totalRevenue: 0,
          bookedCount: 0,
          paidCount: 0,
          cashCount: 0,
          cancelledCount: 0,
          reservations: [],
        }
        bucketMap.set(key, bucket)
      }
      return bucket
    }

    for (const reservation of filteredReservations) {
      if (!/^\d{4}-\d{2}/.test(reservation.date)) continue
      const key = reservation.date.slice(0, 7)
      const bucket = ensureBucket(key)
      bucket.reservations.push(reservation)
      if (reservation.status === 'CANCELLED') {
        bucket.cancelledCount += 1
      } else {
        bucket.bookedCount += 1
        const amount = hasValidAmount(reservation) ? reservation.amount : 0
        const category = paymentCategory(reservation)
        if (category === 'paid') {
          bucket.paidAmount += amount
          bucket.paidCount += 1
        } else if (category === 'cash') {
          bucket.cashAmount += amount
          bucket.cashCount += 1
        } else {
          bucket.otherAmount += amount
        }
        bucket.totalRevenue += amount
      }
    }

    const activeMonthKeys = Array.from(bucketMap.keys()).sort()
    let monthKeys: string[]
    if (activeMonthKeys.length === 0) {
      monthKeys = Array.from({ length: 6 }, (_, index) => shiftMonthKey(currentMonth, index - 5))
    } else {
      const latest = activeMonthKeys[activeMonthKeys.length - 1]
      const endKey = latest > currentMonth ? latest : currentMonth
      const earliest = activeMonthKeys[0]
      const minStart = shiftMonthKey(endKey, -5)
      const maxStart = shiftMonthKey(endKey, -11)
      let startKey = earliest < minStart ? earliest : minStart
      if (startKey < maxStart) startKey = maxStart

      monthKeys = []
      let cursor = startKey
      while (cursor <= endKey && monthKeys.length < 12) {
        ensureBucket(cursor)
        monthKeys.push(cursor)
        cursor = shiftMonthKey(cursor, 1)
      }
      for (const extraKey of activeMonthKeys) {
        if (!monthKeys.includes(extraKey)) monthKeys.push(extraKey)
      }
      monthKeys.sort()
    }
    const months = monthKeys.map((key) => ensureBucket(key))

    const routeMap = new Map<string, { label: string; fromCity: string; toCity: string; count: number; revenue: number }>()
    for (const reservation of booked) {
      const from = reservation.fromCity.trim()
      const to = reservation.toCity.trim()
      const key = `${from.toLowerCase()}->${to.toLowerCase()}`
      const existing = routeMap.get(key)
      const amount = hasValidAmount(reservation) ? reservation.amount : 0
      if (existing) {
        existing.count += 1
        existing.revenue += amount
      } else {
        routeMap.set(key, { label: `${from} → ${to}`, fromCity: from, toCity: to, count: 1, revenue: amount })
      }
    }
    const topRoutes = Array.from(routeMap.values())
      .sort((a, b) => b.revenue - a.revenue || b.count - a.count)
      .slice(0, 3)

    const acceptedQuotes = carrierQuotes.filter((q) => q.status === 'ACCEPTED')
    const pendingQuotes = carrierQuotes.filter((q) => q.status === 'PENDING')
    const closedQuotes = carrierQuotes.filter((q) => q.status === 'CLOSED')
    const quoteConversionRate = carrierQuotes.length > 0 ? (acceptedQuotes.length / carrierQuotes.length) * 100 : null
    const avgQuotedPrice = carrierQuotes.length > 0
      ? carrierQuotes.reduce((sum, q) => sum + q.price, 0) / carrierQuotes.length
      : null

    return {
      totalReservations: filteredReservations.length,
      bookedCount: booked.length,
      cancelledCount: cancelled.length,
      upcomingBooked,
      upcomingInPeriodCount,
      cancellationRate,
      paidAmount,
      cashAmount,
      otherAmount,
      paidCount,
      cashCount,
      otherCount,
      totalRevenue,
      pricedCount,
      missingAmountCount,
      averageTicket,
      directCount,
      fromQuoteCount,
      months,
      topRoutes,
      quotes: {
        total: carrierQuotes.length,
        accepted: acceptedQuotes.length,
        pending: pendingQuotes.length,
        closed: closedQuotes.length,
        conversionRate: quoteConversionRate,
        avgQuotedPrice,
      },
      openRequestsCount: openRequests.length,
    }
  }, [profile, activity, period, today, now])

  if (!profile) {
    return (
      <div className="flex flex-col items-start gap-4 rounded-2xl border border-ink/8 bg-cream/45 p-5 sm:flex-row sm:items-center sm:justify-between">
        <div className="space-y-1">
          <p className="text-sm font-semibold text-ink">Active ton profil transporteur</p>
          <p className="max-w-lg text-xs leading-relaxed text-ink-soft">
            Dès que ton profil est créé, tu pourras suivre ici tes réservations, tes revenus (en ligne et espèces), la conversion de tes devis et tes trajets principaux.
          </p>
        </div>
        <button type="button" onClick={onCreateProfile} className="btn-primary btn-sm shrink-0">
          <Truck className="size-4" aria-hidden="true" />
          Créer mon compte transporteur
        </button>
      </div>
    )
  }

  if (loading && !activity) {
    return (
      <div role="status" className="space-y-3">
        <p className="text-xs text-ink-soft">Chargement de tes statistiques…</p>
        <div className="grid gap-3 lg:grid-cols-12">
          <div className="space-y-3 lg:col-span-8">
            <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {Array.from({ length: 4 }, (_, index) => (
                <div key={index} className="skeleton h-[5.2rem] rounded-2xl" />
              ))}
            </div>
            <div className="grid gap-3 md:grid-cols-[1.5fr_1fr]">
              <div className="skeleton h-[17.5rem] rounded-2xl" />
              <div className="skeleton h-[17.5rem] rounded-2xl" />
            </div>
          </div>
          <div className="space-y-3 lg:col-span-4">
            <div className="skeleton h-32 rounded-2xl" />
            <div className="skeleton h-28 rounded-2xl" />
            <div className="skeleton h-28 rounded-2xl" />
          </div>
        </div>
      </div>
    )
  }

  if (error) {
    return (
      <div className="space-y-3 rounded-2xl border border-rust/20 bg-rust-soft/40 p-4">
        <p role="alert" className="text-sm font-medium text-rust">{error}</p>
        <button type="button" className="btn-ghost btn-sm" onClick={onRetry}>
          <RefreshCw className="size-3.5" aria-hidden="true" />
          Réessayer
        </button>
      </div>
    )
  }

  if (!stats) return null

  const activeMonthKey = hoveredMonth ?? selectedMonth
  const activeMonthBucket = activeMonthKey ? stats.months.find((month) => month.key === activeMonthKey) ?? null : null
  const selectedMonthBucket = selectedMonth ? stats.months.find((month) => month.key === selectedMonth) ?? null : null

  const chartRawMax = stats.months.reduce(
    (max, month) => Math.max(max, metric === 'revenue' ? month.totalRevenue : month.bookedCount + month.cancelledCount),
    0,
  )
  const chartMax = metric === 'revenue' ? formatNiceMax(chartRawMax) : Math.max(4, Math.ceil(chartRawMax / 2) * 2)
  const yTicks = [1, 0.5, 0].map((ratio) => Math.round(chartMax * ratio))

  const donutTotal = metric === 'revenue'
    ? stats.paidAmount + stats.cashAmount + stats.otherAmount
    : stats.bookedCount + stats.cancelledCount

  const segmentConfigs: {
    key: SegmentKey
    label: string
    color: string
    value: number
    amount: number
    count: number
  }[] = [
    {
      key: 'paid',
      label: 'En ligne',
      color: '#356b49',
      value: metric === 'revenue' ? stats.paidAmount : stats.paidCount,
      amount: stats.paidAmount,
      count: stats.paidCount,
    },
    {
      key: 'cash',
      label: 'Espèces',
      color: '#d07a3b',
      value: metric === 'revenue' ? stats.cashAmount : stats.cashCount,
      amount: stats.cashAmount,
      count: stats.cashCount,
    },
    ...(stats.otherCount > 0 ? [{
      key: 'other' as const,
      label: 'Autre',
      color: '#385c73',
      value: metric === 'revenue' ? stats.otherAmount : stats.otherCount,
      amount: stats.otherAmount,
      count: stats.otherCount,
    }] : []),
    ...(metric === 'count' || stats.cancelledCount > 0 ? [{
      key: 'cancelled' as const,
      label: 'Annulées',
      color: '#a6382c',
      value: metric === 'revenue' ? 0 : stats.cancelledCount,
      amount: 0,
      count: stats.cancelledCount,
    }] : []),
  ]

  const visibleSegments = segmentConfigs.filter((segment) => (metric === 'revenue' ? segment.key !== 'cancelled' && segment.value > 0 : segment.value > 0))
  const hoveredSegment = activeSegment ? segmentConfigs.find((segment) => segment.key === activeSegment) ?? null : null
  const radius = 48
  const circumference = 2 * Math.PI * radius
  let cumulativeOffset = 0
  const donutSlices = visibleSegments.map((segment) => {
    const ratio = donutTotal > 0 ? segment.value / donutTotal : 0
    const dash = Math.max(0, ratio * circumference)
    const slice = { ...segment, dash, offset: cumulativeOffset }
    cumulativeOffset += dash
    return slice
  })

  const currentSchedule = scheduleState?.key === scheduleKey ? scheduleState : null
  const totalScheduleSlots = currentSchedule ? currentSchedule.slots.length + currentSchedule.bookedCount : 0
  const occupancyRate = totalScheduleSlots > 0 ? ((currentSchedule?.bookedCount ?? 0) / totalScheduleSlots) * 100 : null

  const maxRouteRevenue = stats.topRoutes[0]?.revenue ?? 0
  const maxRouteCount = stats.topRoutes.reduce((max, route) => Math.max(max, route.count), 0)

  const quoteRows = [
    { key: 'accepted', label: 'Acceptés', count: stats.quotes.accepted, color: 'bg-sage', textColor: 'text-sage' },
    { key: 'pending', label: 'En attente', count: stats.quotes.pending, color: 'bg-clay', textColor: 'text-clay-deep' },
    { key: 'closed', label: 'Clôturés', count: stats.quotes.closed, color: 'bg-ink/30', textColor: 'text-ink-soft' },
  ]
  const bookingSourcesTotal = stats.directCount + stats.fromQuoteCount
  const directShare = bookingSourcesTotal > 0 ? (stats.directCount / bookingSourcesTotal) * 100 : 0
  const quoteShare = bookingSourcesTotal > 0 ? (stats.fromQuoteCount / bookingSourcesTotal) * 100 : 0

  return (
    <div className="space-y-3">
      {/* Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2.5">
          <div role="group" aria-label="Période du trajet" className="inline-flex flex-wrap items-center gap-0.5 rounded-full border border-ink/10 bg-cream/65 p-0.5">
            {PERIODS.map(({ key, label }) => {
              const active = period === key
              return (
                <button
                  key={key}
                  type="button"
                  aria-pressed={active}
                  onClick={() => {
                    setPeriod(key)
                    setSelectedMonth(null)
                    setHoveredMonth(null)
                    setActiveSegment(null)
                  }}
                  className={cn(
                    'rounded-full px-3 py-1 text-[11px] font-semibold transition',
                    active ? 'bg-ink text-cream shadow-xs' : 'text-ink-soft hover:text-ink',
                  )}
                >
                  {label}
                </button>
              )
            })}
          </div>
          <span className="text-[11px] text-ink-soft">
            {stats.totalReservations} réservation{stats.totalReservations > 1 ? 's' : ''}
            {stats.missingAmountCount > 0 && ` · ${stats.missingAmountCount} sans montant`}
          </span>
        </div>

        <button
          type="button"
          onClick={onRetry}
          disabled={loading}
          className="inline-flex items-center gap-1.5 rounded-full border border-ink/10 bg-white px-3 py-1 text-[11px] font-semibold text-ink-soft transition hover:border-ink/25 hover:text-ink disabled:opacity-50"
        >
          <RefreshCw className={cn('size-3', loading && 'animate-spin')} aria-hidden="true" />
          Actualiser
        </button>
      </div>

      {/* Main 8/4 Bento Grid matching the full width of all other Transport tabs */}
      <div className="grid gap-3 lg:grid-cols-12 lg:items-stretch">
        {/* LEFT (8 cols): 4 KPIs on top + Bar chart & Donut side by side */}
        <div className="flex min-w-0 flex-col gap-3 lg:col-span-8">
          <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
            <article className={cn(cardSurface, 'p-3')}>
              <div className="flex items-center justify-between gap-2">
                <p className="truncate text-[10.5px] font-semibold uppercase tracking-[0.08em] text-ink-soft">Revenus</p>
                <span className="grid size-6 shrink-0 place-items-center rounded-lg bg-sage-soft text-sage">
                  <Coins className="size-3.5" aria-hidden="true" />
                </span>
              </div>
              <p className="mt-1.5 truncate text-xl font-bold leading-tight tracking-[-0.03em] text-ink tabular-nums">
                {formatTransportPrice(stats.totalRevenue)}
              </p>
              <p className="mt-0.5 truncate text-[10.5px] text-ink-soft">
                {formatTransportPrice(stats.paidAmount)} en ligne · {formatTransportPrice(stats.cashAmount)} esp.
              </p>
            </article>

            <button
              type="button"
              onClick={() => onOpenTab('reservations')}
              className={cn(cardSurface, 'group p-3 text-left transition hover:border-ink/20 hover:bg-cream/25')}
            >
              <div className="flex items-center justify-between gap-2">
                <p className="truncate text-[10.5px] font-semibold uppercase tracking-[0.08em] text-ink-soft">Réservations</p>
                <span className="grid size-6 shrink-0 place-items-center rounded-lg bg-cream-deep text-ink transition group-hover:bg-ink group-hover:text-cream">
                  <CalendarClock className="size-3.5" aria-hidden="true" />
                </span>
              </div>
              <p className="mt-1.5 flex items-center justify-between text-xl font-bold leading-tight tracking-[-0.03em] text-ink tabular-nums">
                <span>{stats.bookedCount}</span>
                <ChevronRight className="size-3.5 text-ink-soft transition group-hover:translate-x-0.5 group-hover:text-ink" aria-hidden="true" />
              </p>
              <p className="mt-0.5 truncate text-[10.5px] text-ink-soft">
                {stats.upcomingInPeriodCount} à venir
                {stats.cancelledCount > 0 && ` · ${stats.cancelledCount} annulée${stats.cancelledCount > 1 ? 's' : ''}`}
              </p>
            </button>

            <article className={cn(cardSurface, 'p-3')}>
              <div className="flex items-center justify-between gap-2">
                <p className="truncate text-[10.5px] font-semibold uppercase tracking-[0.08em] text-ink-soft">Panier moyen</p>
                <span className="grid size-6 shrink-0 place-items-center rounded-lg bg-clay-soft text-clay-deep">
                  <TrendingUp className="size-3.5" aria-hidden="true" />
                </span>
              </div>
              <p className="mt-1.5 truncate text-xl font-bold leading-tight tracking-[-0.03em] text-ink tabular-nums">
                {stats.averageTicket !== null ? formatTransportPrice(stats.averageTicket) : '—'}
              </p>
              <p className="mt-0.5 truncate text-[10.5px] text-ink-soft">
                {stats.pricedCount > 0
                  ? `${stats.pricedCount} trajet${stats.pricedCount > 1 ? 's' : ''} chiffré${stats.pricedCount > 1 ? 's' : ''}`
                  : 'Aucun trajet chiffré'}
              </p>
            </article>

            <button
              type="button"
              onClick={() => onOpenTab('requests')}
              className={cn(cardSurface, 'group p-3 text-left transition hover:border-ink/20 hover:bg-cream/25')}
            >
              <div className="flex items-center justify-between gap-2">
                <p className="truncate text-[10.5px] font-semibold uppercase tracking-[0.08em] text-ink-soft">Devis actifs</p>
                <span className="grid size-6 shrink-0 place-items-center rounded-lg bg-sky-soft text-sky transition group-hover:bg-sky group-hover:text-white">
                  <FileText className="size-3.5" aria-hidden="true" />
                </span>
              </div>
              <p className="mt-1.5 flex items-center justify-between text-xl font-bold leading-tight tracking-[-0.03em] text-ink tabular-nums">
                <span>{stats.quotes.pending}</span>
                <ChevronRight className="size-3.5 text-ink-soft transition group-hover:translate-x-0.5 group-hover:text-ink" aria-hidden="true" />
              </p>
              <p className="mt-0.5 truncate text-[10.5px] text-ink-soft">
                {stats.openRequestsCount} demande{stats.openRequestsCount > 1 ? 's' : ''}
                {stats.quotes.conversionRate !== null && ` · ${percentFormat.format(stats.quotes.conversionRate)}% acc.`}
              </p>
            </button>
          </div>

          <div className="grid flex-1 gap-3 md:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)]">
            {/* Monthly Bar Chart */}
            <section className={cn(cardSurface, 'flex flex-col p-3.5')} aria-labelledby="transport-chart-monthly-title">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                  <h3 id="transport-chart-monthly-title" className="flex items-center gap-1.5 text-[13px] font-bold text-ink">
                    <BarChart3 className="size-3.5 text-clay-deep" aria-hidden="true" />
                    Évolution mensuelle
                  </h3>
                  <div className="flex items-center gap-2 text-[10.5px] text-ink-soft">
                    {metric === 'revenue' ? (
                      <>
                        <span className="inline-flex items-center gap-1"><span className="size-2 rounded-xs bg-sage" aria-hidden="true" /> En ligne</span>
                        <span className="inline-flex items-center gap-1"><span className="size-2 rounded-xs bg-clay" aria-hidden="true" /> Espèces</span>
                        {stats.otherAmount > 0 && (
                          <span className="inline-flex items-center gap-1"><span className="size-2 rounded-xs bg-sky" aria-hidden="true" /> Autre</span>
                        )}
                      </>
                    ) : (
                      <>
                        <span className="inline-flex items-center gap-1"><span className="size-2 rounded-xs bg-sage" aria-hidden="true" /> Confirmées</span>
                        <span className="inline-flex items-center gap-1"><span className="size-2 rounded-xs bg-rust" aria-hidden="true" /> Annulées</span>
                      </>
                    )}
                  </div>
                </div>
                <div role="group" aria-label="Indicateur du graphique" className="inline-flex rounded-full border border-ink/10 bg-cream/65 p-0.5">
                  <button
                    type="button"
                    aria-pressed={metric === 'revenue'}
                    onClick={() => { setMetric('revenue'); setActiveSegment(null) }}
                    className={cn(
                      'rounded-full px-2.5 py-0.5 text-[10.5px] font-semibold transition',
                      metric === 'revenue' ? 'bg-ink text-cream' : 'text-ink-soft hover:text-ink',
                    )}
                  >
                    Revenus
                  </button>
                  <button
                    type="button"
                    aria-pressed={metric === 'count'}
                    onClick={() => { setMetric('count'); setActiveSegment(null) }}
                    className={cn(
                      'rounded-full px-2.5 py-0.5 text-[10.5px] font-semibold transition',
                      metric === 'count' ? 'bg-ink text-cream' : 'text-ink-soft hover:text-ink',
                    )}
                  >
                    Volume
                  </button>
                </div>
              </div>

              <div className="mt-2 flex min-h-6 flex-wrap items-center justify-between gap-2 rounded-lg bg-cream/55 px-2.5 py-1 text-[11px]">
                {activeMonthBucket ? (
                  <>
                    <span className="font-semibold text-ink">{activeMonthBucket.fullLabel}</span>
                    {metric === 'revenue' ? (
                      <span className="tabular-nums text-ink-soft">
                        <strong className="text-ink">{formatTransportPrice(activeMonthBucket.totalRevenue)}</strong>
                        {' · '}{formatTransportPrice(activeMonthBucket.paidAmount)} en ligne
                        {' · '}{formatTransportPrice(activeMonthBucket.cashAmount)} esp.
                      </span>
                    ) : (
                      <span className="tabular-nums text-ink-soft">
                        <strong className="text-sage">{activeMonthBucket.bookedCount} conf.</strong>
                        {activeMonthBucket.cancelledCount > 0 && (
                          <> · <strong className="text-rust">{activeMonthBucket.cancelledCount} ann.</strong></>
                        )}
                        {activeMonthBucket.totalRevenue > 0 && ` · ${formatTransportPrice(activeMonthBucket.totalRevenue)}`}
                      </span>
                    )}
                  </>
                ) : (
                  <span className="text-ink-soft">
                    {stats.totalReservations === 0
                      ? 'Aucune donnée sur cette période.'
                      : 'Survole un mois · clique pour voir la liste.'}
                  </span>
                )}
              </div>

              <div className="mt-2.5 flex flex-1 items-end gap-2" onMouseLeave={() => setHoveredMonth(null)}>
                <div className="flex h-40 w-8 shrink-0 flex-col justify-between pb-5 text-right text-[10px] tabular-nums text-ink-soft">
                  {yTicks.map((tick, index) => (
                    <span key={`${tick}-${index}`}>{tick}</span>
                  ))}
                </div>
                <div className="relative min-w-0 flex-1 overflow-x-auto">
                  <div className="relative min-w-[16rem]">
                    <div className="relative h-36">
                      <div className="pointer-events-none absolute inset-0 flex flex-col justify-between">
                        {yTicks.map((tick, index) => (
                          <div key={`grid-${tick}-${index}`} className="w-full border-t border-dashed border-ink/10" />
                        ))}
                      </div>
                      <div className="relative z-10 flex h-full items-end gap-1.5 px-1">
                        {stats.months.map((month) => {
                          const isActive = activeMonthKey === month.key
                          const isSelected = selectedMonth === month.key
                          const hasData = month.bookedCount > 0 || month.cancelledCount > 0
                          const totalVal = metric === 'revenue' ? month.totalRevenue : month.bookedCount + month.cancelledCount
                          const paidPct = chartMax > 0 ? ((metric === 'revenue' ? month.paidAmount : month.bookedCount) / chartMax) * 100 : 0
                          const secondPct = chartMax > 0 ? ((metric === 'revenue' ? month.cashAmount : month.cancelledCount) / chartMax) * 100 : 0
                          const thirdPct = metric === 'revenue' && chartMax > 0 ? (month.otherAmount / chartMax) * 100 : 0

                          return (
                            <button
                              key={month.key}
                              type="button"
                              onMouseEnter={() => setHoveredMonth(month.key)}
                              onFocus={() => setHoveredMonth(month.key)}
                              onBlur={() => setHoveredMonth((current) => (current === month.key ? null : current))}
                              onClick={() => setSelectedMonth(month.key)}
                              aria-pressed={isSelected}
                              aria-label={
                                metric === 'revenue'
                                  ? `${month.fullLabel} : ${formatTransportPrice(month.totalRevenue)}, ${month.bookedCount} réservations`
                                  : `${month.fullLabel} : ${month.bookedCount} confirmées, ${month.cancelledCount} annulées`
                              }
                              className={cn(
                                'flex h-full min-w-0 flex-1 flex-col items-center justify-end rounded-lg px-0.5 pt-1 transition focus-visible:outline-2 focus-visible:outline-offset-0 focus-visible:outline-clay',
                                isSelected ? 'bg-clay-soft/60' : isActive ? 'bg-cream/85' : 'hover:bg-cream/55',
                              )}
                            >
                              <div className="flex w-full max-w-10 flex-col-reverse overflow-hidden rounded-t-md">
                                {paidPct > 0 && (
                                  <span
                                    className="block w-full bg-sage transition-all duration-300"
                                    style={{ height: `${Math.max(paidPct * 1.38, 4)}px` }}
                                  />
                                )}
                                {secondPct > 0 && (
                                  <span
                                    className={cn('block w-full transition-all duration-300', metric === 'revenue' ? 'bg-clay' : 'bg-rust')}
                                    style={{ height: `${Math.max(secondPct * 1.38, 4)}px` }}
                                  />
                                )}
                                {thirdPct > 0 && (
                                  <span
                                    className="block w-full bg-sky transition-all duration-300"
                                    style={{ height: `${Math.max(thirdPct * 1.38, 4)}px` }}
                                  />
                                )}
                                {totalVal === 0 && !hasData && (
                                  <span className="block h-[2px] w-full rounded-full bg-ink/12" />
                                )}
                              </div>
                            </button>
                          )
                        })}
                      </div>
                    </div>
                    <div className="mt-1 flex gap-1.5 px-1">
                      {stats.months.map((month) => (
                        <span
                          key={`lbl-${month.key}`}
                          className={cn(
                            'min-w-0 flex-1 truncate text-center text-[10px] transition',
                            activeMonthKey === month.key ? 'font-semibold text-ink' : 'text-ink-soft',
                          )}
                        >
                          {month.label}
                        </span>
                      ))}
                    </div>
                  </div>
                </div>
              </div>
            </section>

            {/* Donut Chart (vertical centered stack inside its card — balanced, crisp) */}
            <section className={cn(cardSurface, 'flex flex-col p-3.5')} aria-labelledby="transport-chart-donut-title">
              <div className="flex items-center justify-between gap-2">
                <h3 id="transport-chart-donut-title" className="text-[13px] font-bold text-ink">
                  {metric === 'revenue' ? 'Répartition' : 'Statuts'}
                </h3>
                <span className="text-[10.5px] text-ink-soft">
                  {metric === 'revenue' ? 'Revenus confirmés' : 'Toutes réserv.'}
                </span>
              </div>

              <div className="my-auto flex flex-col items-center gap-2.5 pt-2">
                <div className="relative size-28 shrink-0">
                  <svg viewBox="0 0 128 128" className="size-full -rotate-90" role="img" aria-label="Répartition des paiements et statuts">
                    <circle cx="64" cy="64" r={radius} fill="none" stroke="#eae5dc" strokeWidth="15" />
                    {donutSlices.map((slice) => {
                      const isFocused = activeSegment === slice.key
                      return (
                        <circle
                          key={slice.key}
                          cx="64"
                          cy="64"
                          r={radius}
                          fill="none"
                          stroke={slice.color}
                          strokeWidth={isFocused ? 19 : 15}
                          strokeDasharray={`${slice.dash} ${circumference}`}
                          strokeDashoffset={-slice.offset}
                          className="cursor-pointer transition-all duration-200"
                          style={{ opacity: activeSegment && !isFocused ? 0.35 : 1 }}
                          onMouseEnter={() => setActiveSegment(slice.key)}
                          onMouseLeave={() => setActiveSegment(null)}
                          onClick={() => setActiveSegment((current) => (current === slice.key ? null : slice.key))}
                        />
                      )
                    })}
                  </svg>
                  <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center px-2 text-center">
                    {hoveredSegment ? (
                      <>
                        <span className="text-[9px] font-semibold uppercase tracking-[0.06em] text-ink-soft">{hoveredSegment.label}</span>
                        <span className="text-xs font-bold leading-tight text-ink tabular-nums">
                          {metric === 'revenue' ? formatTransportPrice(hoveredSegment.amount) : hoveredSegment.count}
                        </span>
                        <span className="text-[10px] font-semibold text-ink-soft">
                          {donutTotal > 0 ? `${percentFormat.format((hoveredSegment.value / donutTotal) * 100)}%` : '—'}
                        </span>
                      </>
                    ) : (
                      <>
                        <span className="text-[9px] font-semibold uppercase tracking-[0.06em] text-ink-soft">Total</span>
                        <span className="text-xs font-bold leading-tight text-ink tabular-nums">
                          {metric === 'revenue' ? formatTransportPrice(donutTotal) : donutTotal}
                        </span>
                        <span className="text-[9.5px] text-ink-soft">
                          {metric === 'revenue' ? `${stats.bookedCount} traj.` : 'réserv.'}
                        </span>
                      </>
                    )}
                  </div>
                </div>

                <ul className="w-full space-y-1">
                  {segmentConfigs.map((segment) => {
                    const share = donutTotal > 0 && (metric !== 'revenue' || segment.key !== 'cancelled')
                      ? (segment.value / donutTotal) * 100
                      : 0
                    const isSelected = activeSegment === segment.key
                    return (
                      <li key={segment.key}>
                        <button
                          type="button"
                          onMouseEnter={() => setActiveSegment(segment.key)}
                          onMouseLeave={() => setActiveSegment(null)}
                          onFocus={() => setActiveSegment(segment.key)}
                          onBlur={() => setActiveSegment(null)}
                          onClick={() => setActiveSegment((current) => (current === segment.key ? null : segment.key))}
                          className={cn(
                            'flex w-full items-center justify-between gap-2 rounded-lg border px-2.5 py-1 text-left text-[11px] transition',
                            isSelected ? 'border-ink/20 bg-cream/75' : 'border-ink/[0.06] hover:bg-cream/45',
                          )}
                        >
                          <span className="flex min-w-0 items-center gap-1.5">
                            <span className="size-2 shrink-0 rounded-full" style={{ backgroundColor: segment.color }} aria-hidden="true" />
                            <span className="truncate font-semibold text-ink">{segment.label}</span>
                          </span>
                          <span className="shrink-0 tabular-nums text-ink-soft">
                            <strong className="text-ink">
                              {segment.key === 'cancelled' ? segment.count : formatTransportPrice(segment.amount)}
                            </strong>
                            {!(metric === 'revenue' && segment.key === 'cancelled') && (
                              <span className="ml-1 text-[10px]">{percentFormat.format(share)}%</span>
                            )}
                          </span>
                        </button>
                      </li>
                    )
                  })}
                </ul>
              </div>
            </section>
          </div>
        </div>

        {/* RIGHT (4 cols): 3 clean stacked insight cards spanning full height */}
        <div className="flex min-w-0 flex-col gap-3 lg:col-span-4">
          {/* Upcoming schedule & 2 next bookings */}
          <section className={cn(cardSurface, 'flex flex-col p-3.5')} aria-labelledby="transport-upcoming-stats-title">
            <div className="flex items-center justify-between gap-2">
              <h3 id="transport-upcoming-stats-title" className="flex items-center gap-1.5 text-[13px] font-bold text-ink">
                <CalendarDays className="size-3.5 text-sage" aria-hidden="true" />
                Prochains trajets
              </h3>
              <button
                type="button"
                onClick={() => onOpenTab('calendar')}
                className="text-[11px] font-semibold text-clay-deep hover:underline"
              >
                Calendrier
              </button>
            </div>

            <div className="mt-2 rounded-xl bg-cream/55 px-2.5 py-1.5">
              <div className="flex items-center justify-between gap-2 text-[10.5px]">
                <span className="flex items-center gap-1 font-medium text-ink-soft">
                  <Clock className="size-3 text-clay" aria-hidden="true" />
                  Planning 14 j.
                </span>
                {occupancyRate !== null ? (
                  <strong className="tabular-nums text-ink">
                    {percentFormat.format(occupancyRate)}% ({currentSchedule?.bookedCount ?? 0}/{totalScheduleSlots})
                  </strong>
                ) : (
                  <span className="text-ink-soft">{currentSchedule?.error ? 'Indisponible' : 'Aucun créneau'}</span>
                )}
              </div>
              {currentSchedule && !currentSchedule.error && (
                <div className="mt-1 h-1.5 overflow-hidden rounded-full bg-white">
                  <div className="h-full rounded-full bg-sage transition-all duration-300" style={{ width: `${occupancyRate ?? 0}%` }} />
                </div>
              )}
            </div>

            {stats.upcomingBooked.length === 0 ? (
              <div className="mt-2 flex items-center justify-between gap-2 text-[11px] text-ink-soft">
                <span>Aucun déménagement à venir.</span>
                <button
                  type="button"
                  onClick={() => onOpenTab('requests')}
                  className="inline-flex shrink-0 items-center gap-1 font-semibold text-ink hover:text-clay-deep"
                >
                  <Package className="size-3" aria-hidden="true" /> Demandes
                </button>
              </div>
            ) : (
              <ul className="mt-2 space-y-1.5">
                {stats.upcomingBooked.slice(0, 2).map((reservation) => (
                  <li key={reservation.id}>
                    <button
                      type="button"
                      onClick={() => onOpenTab('reservations', { reservationId: reservation.id })}
                      className="flex w-full items-center justify-between gap-2 rounded-xl border border-ink/[0.07] px-2.5 py-1.5 text-left text-[11px] transition hover:border-clay/40 hover:bg-cream/40"
                    >
                      <div className="min-w-0">
                        <p className="truncate font-semibold text-ink">
                          {reservation.studentName}
                          <span className="ml-1.5 font-normal text-ink-soft">
                            {formatTransportDate(reservation.date)}
                            {reservation.time && ` · ${formatTransportTime(reservation.time)}`}
                          </span>
                        </p>
                        <p className="flex items-center gap-1 truncate text-[10.5px] text-ink-soft">
                          <MapPin className="size-2.5 shrink-0 text-clay" aria-hidden="true" />
                          {reservation.fromCity} → {reservation.toCity}
                        </p>
                      </div>
                      <div className="flex shrink-0 flex-col items-end gap-0.5">
                        {hasValidAmount(reservation) && (
                          <strong className="tabular-nums text-ink">{formatTransportPrice(reservation.amount)}</strong>
                        )}
                        <TransportPaymentBadge booking={{ ...reservation, amount: null }} />
                      </div>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {/* Top routes */}
          <section className={cn(cardSurface, 'p-3.5')} aria-labelledby="transport-routes-stats-title">
            <div className="flex items-center justify-between gap-2">
              <h3 id="transport-routes-stats-title" className="flex items-center gap-1.5 text-[13px] font-bold text-ink">
                <Route className="size-3.5 text-clay-deep" aria-hidden="true" />
                Trajets principaux
              </h3>
              <span className="text-[10.5px] text-ink-soft">Top 3</span>
            </div>

            {stats.topRoutes.length === 0 ? (
              <p className="mt-2 text-[11px] text-ink-soft">Aucun trajet confirmé sur la période.</p>
            ) : (
              <ul className="mt-2 space-y-1.5">
                {stats.topRoutes.map((route, index) => {
                  const barBase = maxRouteRevenue > 0 ? route.revenue / maxRouteRevenue : maxRouteCount > 0 ? route.count / maxRouteCount : 0
                  return (
                    <li key={route.label} className="space-y-0.5">
                      <div className="flex items-center justify-between gap-2 text-[11px]">
                        <span className="flex min-w-0 items-center gap-1 font-semibold text-ink">
                          <span className="text-[10px] font-bold text-ink-soft">{index + 1}.</span>
                          <span className="truncate">{route.fromCity}</span>
                          <ArrowRight className="size-2.5 shrink-0 text-clay" aria-hidden="true" />
                          <span className="truncate">{route.toCity}</span>
                        </span>
                        <span className="shrink-0 tabular-nums text-ink-soft">
                          <strong className="text-ink">{route.count}</strong> · {formatTransportPrice(route.revenue)}
                        </span>
                      </div>
                      <div className="h-1.5 overflow-hidden rounded-full bg-cream-deep">
                        <div
                          className="h-full rounded-full bg-gradient-to-r from-clay to-clay-deep transition-all duration-300"
                          style={{ width: `${Math.max(barBase * 100, 6)}%` }}
                        />
                      </div>
                    </li>
                  )
                })}
              </ul>
            )}
          </section>

          {/* Quotes conversion & origin */}
          <section className={cn(cardSurface, 'flex flex-1 flex-col p-3.5')} aria-labelledby="transport-quotes-stats-title">
            <div className="flex items-center justify-between gap-2">
              <h3 id="transport-quotes-stats-title" className="flex items-center gap-1.5 text-[13px] font-bold text-ink">
                <FileText className="size-3.5 text-sky" aria-hidden="true" />
                Devis & conversion
              </h3>
              <span className="text-[10.5px] font-semibold text-ink-soft tabular-nums">{stats.quotes.total} envoyés</span>
            </div>

            {stats.quotes.total === 0 ? (
              <p className="mt-2 text-[11px] text-ink-soft">Aucun devis envoyé pour le moment.</p>
            ) : (
              <div className="mt-2 grid grid-cols-3 gap-2">
                {quoteRows.map((row) => {
                  const pct = stats.quotes.total > 0 ? (row.count / stats.quotes.total) * 100 : 0
                  return (
                    <div key={row.key} className="rounded-xl bg-cream/45 px-2.5 py-1.5">
                      <p className="text-[10px] font-medium text-ink-soft">{row.label}</p>
                      <p className={cn('text-sm font-bold leading-tight tabular-nums', row.textColor)}>
                        {row.count} <span className="text-[10px] font-medium text-ink-soft">({percentFormat.format(pct)}%)</span>
                      </p>
                      <div className="mt-1 h-1 overflow-hidden rounded-full bg-cream-deep">
                        <div className={cn('h-full rounded-full transition-all duration-300', row.color)} style={{ width: `${pct}%` }} />
                      </div>
                    </div>
                  )
                })}
              </div>
            )}

            {bookingSourcesTotal > 0 ? (
              <div className="mt-auto pt-2.5">
                <div className="flex h-1.5 overflow-hidden rounded-full bg-cream-deep" aria-hidden="true">
                  {directShare > 0 && <div className="bg-ink transition-all duration-300" style={{ width: `${directShare}%` }} />}
                  {quoteShare > 0 && <div className="bg-clay transition-all duration-300" style={{ width: `${quoteShare}%` }} />}
                </div>
                <div className="mt-1 flex justify-between gap-2 text-[10.5px] text-ink-soft">
                  <span><strong className="text-ink">{stats.directCount}</strong> directe{stats.directCount > 1 ? 's' : ''} ({percentFormat.format(directShare)}%)</span>
                  <span><strong className="text-clay-deep">{stats.fromQuoteCount}</strong> devis ({percentFormat.format(quoteShare)}%)</span>
                </div>
              </div>
            ) : stats.quotes.avgQuotedPrice !== null ? (
              <p className="mt-auto pt-2 text-[10.5px] text-ink-soft">
                Prix moyen proposé : <strong className="text-ink">{formatTransportPrice(stats.quotes.avgQuotedPrice)}</strong>
              </p>
            ) : null}
          </section>
        </div>
      </div>

      {/* Month drill-down dialog */}
      <dialog
        ref={detailDialogRef}
        aria-labelledby="transport-month-detail-title"
        onCancel={(event) => { event.preventDefault(); setSelectedMonth(null) }}
        onClick={(event) => { if (event.target === event.currentTarget) setSelectedMonth(null) }}
        className="fixed inset-0 m-auto max-h-[80dvh] w-[calc(100%-2rem)] max-w-xl overflow-hidden rounded-2xl border border-ink/10 bg-white p-0 text-ink shadow-lift backdrop:bg-ink/45 backdrop:backdrop-blur-xs"
      >
        {selectedMonthBucket && (
          <div className="flex max-h-[80dvh] flex-col">
            <header className="flex items-center justify-between gap-3 border-b border-ink/8 bg-cream/55 px-5 py-3.5">
              <div>
                <h4 id="transport-month-detail-title" className="text-sm font-bold text-ink">
                  {selectedMonthBucket.fullLabel}
                </h4>
                <p className="text-xs text-ink-soft tabular-nums">
                  {selectedMonthBucket.bookedCount} confirmée{selectedMonthBucket.bookedCount > 1 ? 's' : ''}
                  {selectedMonthBucket.cancelledCount > 0 && ` · ${selectedMonthBucket.cancelledCount} annulée${selectedMonthBucket.cancelledCount > 1 ? 's' : ''}`}
                  {' · '}{formatTransportPrice(selectedMonthBucket.totalRevenue)}
                </p>
              </div>
              <button
                type="button"
                aria-label="Fermer le détail du mois"
                onClick={() => setSelectedMonth(null)}
                className="grid size-8 shrink-0 place-items-center rounded-full border border-ink/10 bg-white text-ink-soft transition hover:text-ink"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </header>
            <div className="overflow-y-auto p-4">
              {selectedMonthBucket.reservations.length === 0 ? (
                <p className="text-xs text-ink-soft">Aucune réservation ce mois-ci.</p>
              ) : (
                <ul className="space-y-2">
                  {selectedMonthBucket.reservations.map((reservation) => (
                    <li key={reservation.id}>
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedMonth(null)
                          onOpenTab('reservations', { reservationId: reservation.id })
                        }}
                        className="flex w-full flex-wrap items-center justify-between gap-2 rounded-xl border border-ink/8 bg-white px-3.5 py-2.5 text-left text-xs transition hover:border-clay/45 hover:bg-cream/35"
                      >
                        <div className="min-w-0">
                          <p className="font-semibold text-ink">{reservation.studentName}</p>
                          <p className="text-[11px] text-ink-soft">
                            {reservation.fromCity} → {reservation.toCity} · {formatTransportDate(reservation.date)}
                          </p>
                        </div>
                        <div className="flex shrink-0 items-center gap-2">
                          <span className={cn(
                            'rounded-full px-2 py-0.5 text-[10px] font-semibold',
                            reservation.status === 'BOOKED' ? 'bg-sage-soft text-sage' : 'bg-red-100 text-red-700',
                          )}>
                            {reservation.status === 'BOOKED' ? 'Confirmée' : 'Annulée'}
                          </span>
                          {hasValidAmount(reservation) && (
                            <strong className="tabular-nums text-ink">{formatTransportPrice(reservation.amount)}</strong>
                          )}
                        </div>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        )}
      </dialog>
    </div>
  )
}
