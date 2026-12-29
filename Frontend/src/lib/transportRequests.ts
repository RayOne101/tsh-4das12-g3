import { ApiError, apiFetch, USE_MOCKS, type TransportProfile } from './api'

export interface MoveDetails {
  fromCity: string
  toCity: string
  date: string
  time?: string | null
  volumeDescription: string
  notes: string | null
  googleMapsUrl?: string | null
  furniturePhotos?: string[]
}

export interface MoveDetailsInput extends MoveDetails {
  notes: string
}

export interface TransportRequestInput extends MoveDetailsInput {
  budget?: number
  transporterId?: string
}

export interface TransportDirectBookingInput extends MoveDetailsInput {
  transporterId: string
  time: string
}

export interface TransportRequest extends MoveDetails {
  id: string
  studentName: string
  transporterId: string | null
  transporterName: string | null
  budget: number | null
  status: 'OPEN' | 'BOOKED'
  own: boolean
  revision?: number
}

export interface TransportQuote {
  id: string
  requestId: string
  transporterId: string
  transporterName: string
  price: number
  notes: string | null
  status: 'PENDING' | 'ACCEPTED' | 'CLOSED'
}

export interface TransportReservation extends MoveDetails {
  id: string
  studentName: string
  transporterId: string
  transporterName: string
  offerId: string | null
  status: 'BOOKED' | 'CANCELLED'
  own: boolean
  amount?: number | null
  paymentMethod?: 'CASH' | 'STRIPE' | null
  paymentStatus?: 'CASH_DUE' | 'PAID' | null
}

export interface TransportActivity {
  requests: TransportRequest[]
  quotes: TransportQuote[]
  reservations: TransportReservation[]
}

export interface TransportSlot {
  date: string
  time: string
}

interface TransportSchedule {
  slots: TransportSlot[]
  reservations: TransportReservation[]
}

interface DemoAccount {
  email: string
  name: string
  profile: TransportProfile | null
}

interface Transporter {
  id: string
  name: string
}

type DemoRecord<T> = Omit<T, 'own'> & { studentEmail: string }

interface DemoActivity {
  requests: DemoRecord<TransportRequest>[]
  quotes: TransportQuote[]
  reservations: DemoRecord<TransportReservation>[]
}

export type ProfileResults = Record<string, { profile: TransportProfile | null; error?: string }>

export const demoProfilesKey = 'tsh.demo.transport.profiles'

const STORAGE_KEY = 'tsh.demo.transport.activity'
const LEGACY_DEMO_REQUEST_IDS = new Set(['r1', 'r2', 'r3', 'r4'])
const dateFormatter = new Intl.DateTimeFormat('fr-TN', { dateStyle: 'long' })
const priceFormatter = new Intl.NumberFormat('fr-TN', { maximumFractionDigits: 3 })
const tunisClock = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Africa/Tunis',
  year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})

export function formatTransportDate(date: string) {
  const localDate = new Date(`${date}T00:00:00`)
  return Number.isNaN(localDate.getTime()) ? date : dateFormatter.format(localDate)
}

export function formatTransportPrice(amount: number) {
  return `${priceFormatter.format(amount)} DT`
}

export function addTransportDays(date: string, days: number) {
  const next = new Date(`${date}T00:00:00Z`)
  next.setUTCDate(next.getUTCDate() + days)
  return next.toISOString().slice(0, 10)
}

export function currentTransportDate() {
  return currentTransportDateTime().slice(0, 10)
}

export function currentTransportDateTime() {
  return tunisClock.format().replace(' ', 'T')
}

export function isUpcomingTransportTime({ date, time }: Pick<MoveDetails, 'date' | 'time'>, now = currentTransportDateTime()) {
  return time ? `${date}T${time.slice(0, 5)}` > now : date >= now.slice(0, 10)
}

export function formatTransportTime(time: string) {
  return time.slice(0, 5).replace(':', ' h ')
}

export function isUpcomingMove(date: string) {
  return /^\d{4}-\d{2}-\d{2}$/.test(date) && date >= currentTransportDate()
}

export function readDemoProfiles(): ProfileResults {
  if (!USE_MOCKS) return {}
  try {
    return JSON.parse(localStorage.getItem(demoProfilesKey) ?? '{}') as ProfileResults
  } catch {
    return {}
  }
}

export function saveDemoProfile(account: string, profile: TransportProfile): ProfileResults {
  const profiles = { ...readDemoProfiles(), [account]: { profile } }
  localStorage.setItem(demoProfilesKey, JSON.stringify(profiles))
  return profiles
}

export function readDemoActivity(): DemoActivity {
  const saved = localStorage.getItem(STORAGE_KEY)
  if (!saved) return { requests: [], quotes: [], reservations: [] }

  const activity = JSON.parse(saved) as DemoActivity
  // Older versions saved the fixture requests without a student account.
  const fixtureIds = new Set(activity.requests
    .filter(({ id, studentEmail }) => studentEmail === '' && LEGACY_DEMO_REQUEST_IDS.has(id))
    .map(({ id }) => id))
  if (fixtureIds.size === 0) return activity

  return {
    requests: activity.requests.filter(({ id }) => !fixtureIds.has(id)),
    quotes: activity.quotes.filter(({ requestId }) => !fixtureIds.has(requestId)),
    reservations: activity.reservations,
  }
}

export function canViewDemoTransportRequest(
  request: Pick<TransportRequest, 'transporterId' | 'status' | 'date'>,
  profile: TransportProfile | null,
  hasQuote: boolean,
) {
  return Boolean(profile && (
    request.transporterId === profile.id || hasQuote
    || (profile.active && request.transporterId === null && request.status === 'OPEN' && isUpcomingMove(request.date))
  ))
}

function saveDemoActivity(activity: DemoActivity) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(activity))
}

function withDemoScheduleWrite<T>(write: () => T) {
  return navigator.locks ? navigator.locks.request(STORAGE_KEY, write) : write()
}

function demoSlotsKey(profileId: string) {
  return `tsh.demo.transport.slots.${profileId}`
}

function readDemoSlots(profileId: string): TransportSlot[] {
  return JSON.parse(localStorage.getItem(demoSlotsKey(profileId)) ?? '[]') as TransportSlot[]
}

function getDemoBookings(profileId: string, activity: DemoActivity) {
  return activity.reservations.filter((booking) => booking.transporterId === profileId && booking.status === 'BOOKED')
}

function slotIsUpcoming(slot: TransportSlot) {
  return /^([01]\d|2[0-3]):00$/.test(slot.time) && isUpcomingTransportTime(slot)
}

function slotIsBooked(slot: TransportSlot, bookings: DemoActivity['reservations']) {
  return bookings.some((booking) => booking.date === slot.date && (!booking.time || booking.time === slot.time))
}

function requireDemoSlot(profileId: string, slot: TransportSlot, activity: DemoActivity) {
  const active = Object.values(readDemoProfiles()).some(({ profile }) => profile?.id === profileId && profile.active)
  const published = readDemoSlots(profileId).some(({ date, time }) => date === slot.date && time === slot.time)
  if (!active || !published || !slotIsUpcoming(slot) || slotIsBooked(slot, getDemoBookings(profileId, activity))) {
    throw new ApiError('Ce créneau n’est plus disponible. Choisis un autre horaire.', {}, 409)
  }
}

export async function getAvailableTransportSlots(profileId: string, from: string, to: string, signal?: AbortSignal): Promise<TransportSlot[]> {
  if (!USE_MOCKS) {
    const range = new URLSearchParams({ from, to })
    return apiFetch<TransportSlot[]>(`/transports/profils/${encodeURIComponent(profileId)}/creneaux?${range}`, { signal }, false)
  }
  signal?.throwIfAborted()
  const active = Object.values(readDemoProfiles()).some(({ profile }) => profile?.id === profileId && profile.active)
  if (!active) return []
  const bookings = getDemoBookings(profileId, readDemoActivity())
  return readDemoSlots(profileId).filter((slot) => (
    slot.date >= from && slot.date <= to && slotIsUpcoming(slot) && !slotIsBooked(slot, bookings)
  ))
}

export async function getTransportSchedule(profileId: string, from: string, to: string, signal?: AbortSignal): Promise<TransportSchedule> {
  if (!USE_MOCKS) {
    const range = new URLSearchParams({ from, to })
    return apiFetch<TransportSchedule>(`/transports/mon-planning?${range}`, { signal })
  }
  signal?.throwIfAborted()
  return {
    slots: readDemoSlots(profileId).filter(({ date }) => date >= from && date <= to),
    reservations: getDemoBookings(profileId, readDemoActivity())
      .filter(({ date }) => date >= from && date <= to)
      .map((booking) => ({ ...booking, own: false })),
  }
}

export async function setTransportSlot(profileId: string, slot: TransportSlot, available: boolean) {
  if (!USE_MOCKS) {
    return apiFetch<void>('/transports/mon-planning/creneaux', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...slot, available }),
    })
  }
  return withDemoScheduleWrite(() => {
    const bookings = getDemoBookings(profileId, readDemoActivity())
    if (!slotIsUpcoming(slot) || slotIsBooked(slot, bookings)) {
      throw new ApiError('Ce créneau ne peut plus être modifié.', {}, 409)
    }
    const slots = readDemoSlots(profileId).filter(({ date, time }) => date !== slot.date || time !== slot.time)
    if (available) slots.push(slot)
    slots.sort((a, b) => a.date.localeCompare(b.date) || a.time.localeCompare(b.time))
    localStorage.setItem(demoSlotsKey(profileId), JSON.stringify(slots))
  })
}

export async function getTransportActivity(account: DemoAccount, signal: AbortSignal): Promise<TransportActivity> {
  if (!USE_MOCKS) {
    const [requests, quotes, reservations] = await Promise.all([
      apiFetch<TransportRequest[]>('/transports/demandes', { signal }),
      apiFetch<TransportQuote[]>('/transports/offres', { signal }),
      apiFetch<TransportReservation[]>('/transports/reservations', { signal }),
    ])
    return { requests, quotes, reservations }
  }

  const activity = readDemoActivity()
  const profileId = account.profile?.id
  const carrierQuotes = activity.quotes.filter((quote) => quote.transporterId === profileId)
  const ownRequestIds = new Set(activity.requests.filter((request) => request.studentEmail === account.email).map(({ id }) => id))
  const visibleRequests = activity.requests.filter((request) => (
    ownRequestIds.has(request.id)
    || canViewDemoTransportRequest(request, account.profile, carrierQuotes.some((quote) => quote.requestId === request.id))
  ))
  return {
    requests: visibleRequests.map((request) => {
      const own = ownRequestIds.has(request.id)
      const canSeeDetails = own || request.transporterId === profileId
      return {
        ...request,
        own,
        googleMapsUrl: canSeeDetails ? request.googleMapsUrl ?? null : null,
        furniturePhotos: canSeeDetails ? request.furniturePhotos ?? [] : [],
      }
    }),
    quotes: activity.quotes.filter((quote) => ownRequestIds.has(quote.requestId) || quote.transporterId === profileId),
    reservations: activity.reservations
      .filter((reservation) => reservation.studentEmail === account.email || reservation.transporterId === profileId)
      .map((reservation) => ({ ...reservation, own: reservation.studentEmail === account.email })),
  }
}

function post(path: string, body: object) {
  return apiFetch<unknown>(`/transports${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export async function createTransportRequest(input: TransportRequestInput, account: DemoAccount, transporter?: Transporter) {
  if (!USE_MOCKS) return post('/demandes', input)
  const activity = readDemoActivity()
  if (transporter && input.time) requireDemoSlot(transporter.id, { date: input.date, time: input.time }, activity)
  activity.requests.unshift({
    ...input,
    googleMapsUrl: input.googleMapsUrl || null,
    furniturePhotos: input.furniturePhotos ?? [],
    id: crypto.randomUUID(),
    studentName: account.name,
    studentEmail: account.email,
    transporterId: transporter?.id ?? null,
    transporterName: transporter?.name ?? null,
    budget: input.budget ?? null,
    status: 'OPEN',
  })
  saveDemoActivity(activity)
}

export async function updateTransportRequest(
  request: TransportRequest,
  input: Omit<TransportRequestInput, 'transporterId'>,
  account: DemoAccount,
) {
  const revision = request.revision ?? 0
  if (!USE_MOCKS) {
    return apiFetch<TransportRequest>(`/transports/demandes/${encodeURIComponent(request.id)}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...input, requestRevision: revision }),
    })
  }

  const activity = readDemoActivity()
  const existing = activity.requests.find(({ id, studentEmail }) => id === request.id && studentEmail === account.email)
  if (!existing || existing.status !== 'OPEN' || !isUpcomingMove(existing.date)) {
    throw new Error('Cette demande ne peut plus être modifiée.')
  }
  if ((existing.revision ?? 0) !== revision) {
    throw new Error('La demande a changé. Recharge-la avant de la modifier.')
  }
  if (!isUpcomingMove(input.date)) throw new Error('Choisis une date à venir.')

  const update = {
    fromCity: input.fromCity.trim(),
    toCity: input.toCity.trim(),
    date: input.date,
    time: input.time ?? null,
    volumeDescription: input.volumeDescription.trim(),
    budget: input.budget ?? null,
    notes: input.notes.trim() || null,
    googleMapsUrl: (input.googleMapsUrl ?? existing.googleMapsUrl) || null,
    furniturePhotos: input.furniturePhotos ?? existing.furniturePhotos ?? [],
  }
  const existingPhotos = existing.furniturePhotos ?? []
  const unchanged = existing.fromCity === update.fromCity && existing.toCity === update.toCity
    && existing.date === update.date && (existing.time ?? null) === update.time && existing.volumeDescription === update.volumeDescription
    && existing.budget === update.budget && (existing.notes?.trim() || null) === update.notes
    && (existing.googleMapsUrl ?? null) === update.googleMapsUrl
    && existingPhotos.length === update.furniturePhotos.length
    && existingPhotos.every((photo, index) => photo === update.furniturePhotos[index])
  if (unchanged) return

  if (existing.transporterId && update.time) {
    requireDemoSlot(existing.transporterId, { date: update.date, time: update.time }, activity)
  }

  Object.assign(existing, update, { revision: revision + 1 })
  for (const quote of activity.quotes) {
    if (quote.requestId === request.id && quote.status === 'PENDING') quote.status = 'CLOSED'
  }
  saveDemoActivity(activity)
}

export async function deleteTransportRequest(requestId: string, account: DemoAccount) {
  if (!USE_MOCKS) {
    return apiFetch<void>(`/transports/demandes/${encodeURIComponent(requestId)}`, {
      method: 'DELETE',
    })
  }

  const activity = readDemoActivity()
  const existing = activity.requests.find(({ id, studentEmail }) => id === requestId && studentEmail === account.email)
  if (!existing || existing.status !== 'OPEN') {
    throw new Error('Cette demande ne peut plus être supprimée.')
  }

  activity.requests = activity.requests.filter((request) => request.id !== requestId)
  activity.quotes = activity.quotes.filter((quote) => quote.requestId !== requestId)
  saveDemoActivity(activity)
}

export async function sendTransportQuote(
  requestId: string,
  { requestRevision, ...input }: { price: number; notes: string; requestRevision?: number },
  profile: TransportProfile,
) {
  if (!USE_MOCKS) return post(`/demandes/${encodeURIComponent(requestId)}/offres`, { ...input, requestRevision })
  const activity = readDemoActivity()
  const request = activity.requests.find(({ id }) => id === requestId)
  if (!profile.active || request?.status !== 'OPEN' || !isUpcomingMove(request.date)
    || (request.transporterId && request.transporterId !== profile.id)) {
    throw new Error('Cette demande ne peut plus recevoir de devis.')
  }
  if (requestRevision !== undefined && requestRevision !== (request.revision ?? 0)) {
    throw new Error('La demande a changé. Recharge-la avant d’envoyer un devis.')
  }
  if (activity.quotes.some((quote) => quote.requestId === requestId && quote.transporterId === profile.id && quote.status === 'PENDING')) {
    throw new Error('Tu as déjà envoyé un devis pour cette demande.')
  }
  activity.quotes.unshift({
    ...input,
    id: crypto.randomUUID(),
    requestId,
    transporterId: profile.id,
    transporterName: profile.name,
    status: 'PENDING',
  })
  saveDemoActivity(activity)
}

export async function acceptTransportQuote(
  offerId: string,
  time: string,
  account: DemoAccount,
  details: Pick<MoveDetailsInput, 'googleMapsUrl' | 'furniturePhotos'> = {},
) {
  if (!USE_MOCKS) return post('/reservations', { offerId, time, ...details })
  return withDemoScheduleWrite(() => {
    const activity = readDemoActivity()
    const existing = activity.reservations.find((booking) => booking.offerId === offerId && booking.studentEmail === account.email)
    if (existing?.status === 'BOOKED' && existing.time === time) return

    const offer = activity.quotes.find(({ id }) => id === offerId)
    const request = activity.requests.find(({ id }) => id === offer?.requestId)
    if (offer?.status !== 'PENDING' || request?.status !== 'OPEN'
      || request.studentEmail !== account.email || !isUpcomingMove(request.date)) {
      throw new ApiError('Ce devis ne peut plus être accepté.', {}, 409)
    }
    const { fromCity, toCity, date, volumeDescription, notes, studentEmail, studentName } = request
    requireDemoSlot(offer.transporterId, { date, time }, activity)
    activity.reservations.unshift({
      id: crypto.randomUUID(),
      transporterId: offer.transporterId,
      transporterName: offer.transporterName,
      offerId,
      fromCity,
      toCity,
      date,
      time,
      volumeDescription,
      notes,
      googleMapsUrl: (details.googleMapsUrl ?? request.googleMapsUrl) || null,
      furniturePhotos: details.furniturePhotos ?? request.furniturePhotos ?? [],
      studentEmail,
      studentName,
      status: 'BOOKED',
      amount: offer.price,
      paymentMethod: 'CASH',
      paymentStatus: 'CASH_DUE',
    })
    request.status = 'BOOKED'
    for (const quote of activity.quotes) {
      if (quote.requestId === request.id) quote.status = quote.id === offerId ? 'ACCEPTED' : 'CLOSED'
    }
    saveDemoActivity(activity)
  })
}

export async function reserveTransportDirect(input: TransportDirectBookingInput, account: DemoAccount) {
  if (!USE_MOCKS) {
    return apiFetch<TransportReservation>('/transports/reservations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(input),
    })
  }

  return withDemoScheduleWrite(() => {
    const activity = readDemoActivity()
    const profile = Object.values(readDemoProfiles()).find(({ profile }) => profile?.id === input.transporterId)?.profile
    if (!profile?.active || profile.id === account.profile?.id) {
      throw new ApiError('Ce transporteur est indisponible pour cette réservation.', {}, 409)
    }
    requireDemoSlot(profile.id, input, activity)
    const booking: DemoRecord<TransportReservation> = {
      ...input,
      id: crypto.randomUUID(),
      transporterName: profile.name,
      studentName: account.name,
      studentEmail: account.email,
      offerId: null,
      status: 'BOOKED',
      googleMapsUrl: input.googleMapsUrl || null,
      furniturePhotos: input.furniturePhotos ?? [],
      amount: profile.baseRate,
      paymentMethod: 'CASH',
      paymentStatus: 'CASH_DUE',
    }
    activity.reservations.unshift(booking)
    saveDemoActivity(activity)
    return { ...booking, own: true }
  })
}

export async function cancelTransportReservation(reservationId: string, account: DemoAccount) {
  if (!USE_MOCKS) {
    return apiFetch<void>(`/transports/reservations/${encodeURIComponent(reservationId)}/annulation`, {
      method: 'PATCH',
    })
  }

  return withDemoScheduleWrite(() => {
    const activity = readDemoActivity()
    const reservation = activity.reservations.find(({ id, studentEmail, transporterId }) => (
      id === reservationId && (studentEmail === account.email || transporterId === account.profile?.id)
    ))
    if (!reservation) throw new ApiError('Cette réservation est introuvable.', {}, 404)
    if (reservation.status === 'CANCELLED') return

    reservation.status = 'CANCELLED'
    saveDemoActivity(activity)
  })
}
