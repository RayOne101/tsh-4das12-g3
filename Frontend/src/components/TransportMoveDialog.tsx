import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { ArrowRight, CalendarDays, ChevronLeft, ChevronRight, CircleCheck, Clock3, Coins, FileText, Info, MapPin, Package, Send, Truck, X, type LucideIcon } from 'lucide-react'
import { Modal } from '@/components/Modal'
import { TransportMoveAttachments } from '@/components/TransportMoveAttachments'
import { TransportMoveDetailsFields } from '@/components/TransportMoveDetailsFields'
import { TransportPanel, TransportPanelBody } from '@/components/TransportPanel'
import type { TransportProfile } from '@/lib/api'
import { isShortTransportGoogleMapsUrl, resolveTransportGoogleMapsUrl, transportGoogleMapsEmbedUrl } from '@/lib/transportAttachments'
import {
  addTransportDays, currentTransportDate, formatTransportDate, formatTransportPrice, formatTransportTime, getAvailableTransportSlots, isUpcomingMove,
  type MoveDetailsInput, type TransportQuote, type TransportRequest, type TransportSlot,
} from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

export type MoveAction =
  | { kind: 'request'; transporter?: TransportProfile }
  | { kind: 'book'; transporter: TransportProfile }
  | { kind: 'editRequest'; request: TransportRequest; hasPendingQuotes?: boolean }
  | { kind: 'quote'; request: TransportRequest }
  | { kind: 'accept'; quote: TransportQuote; request: TransportRequest }

export interface MoveForm extends MoveDetailsInput {
  amount: string
  googleMapsUrl: string
  furniturePhotos: string[]
}

const titles = {
  request: 'Demander un devis',
  book: 'Réserver un transport',
  editRequest: 'Modifier la demande',
  quote: 'Envoyer un devis',
  accept: 'Réserver avec ce devis',
}

const moveFieldClass = 'w-full rounded-lg border border-ink/15 bg-white px-3 py-2 text-sm text-ink outline-none placeholder:text-ink-soft/75 focus:border-clay focus:ring-1 focus:ring-clay'
const browseWeekButtonClass = 'grid size-8 shrink-0 place-items-center rounded-lg border border-ink/10 bg-white transition hover:bg-cream disabled:opacity-40'

function MoveField({ id, label, icon: Icon, required, children }: {
  id: string
  label: string
  icon: LucideIcon
  required?: boolean
  children: ReactNode
}) {
  return (
    <div className="flex min-w-0 items-start gap-3">
      <span className="grid size-8 shrink-0 place-items-center rounded-xl bg-clay-soft text-clay-deep sm:size-9">
        <Icon className="size-4" aria-hidden="true" />
      </span>
      <div className="min-w-0 flex-1">
        <label htmlFor={id} className="mb-1.5 block text-[13px] font-semibold">
          {label}{required && <span className="ml-1 text-red-700" aria-hidden="true">*</span>}
        </label>
        {children}
      </div>
    </div>
  )
}

function QuoteRequestSummary({ request }: { request: TransportRequest }) {
  const isOpen = request.status === 'OPEN' && isUpcomingMove(request.date)
  const status = request.status === 'BOOKED' ? 'Transport réservé' : isOpen ? 'Demande ouverte' : 'Demande expirée'

  return (
    <div className="flex flex-wrap items-center gap-x-5 gap-y-3 rounded-2xl border border-ink/10 bg-cream/40 px-4 py-3 shadow-sm">
      <div className="flex min-w-0 items-center gap-3 sm:border-r sm:border-ink/10 sm:pr-5">
        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-[#ffb667] to-[#d36c25] text-white sm:size-11">
          <Package className="size-5" aria-hidden="true" />
        </span>
        <div className="min-w-0">
          <p className="text-xs text-ink-soft">Demande concernée</p>
          <p className="break-words text-sm font-semibold sm:text-base">{request.studentName}</p>
        </div>
      </div>
      <p className="flex min-w-0 items-center gap-1.5 text-xs font-semibold sm:text-sm">
        <MapPin className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
        <span className="break-words">{request.fromCity}</span>
        <ArrowRight className="size-3.5 shrink-0 text-clay-deep" aria-hidden="true" />
        <span className="sr-only">vers</span>
        <span className="break-words">{request.toCity}</span>
      </p>
      <p className="flex items-center gap-1.5 text-xs text-ink-soft sm:text-sm">
        <CalendarDays className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
        {formatTransportDate(request.date)}
      </p>
      {request.time && (
        <p className="flex items-center gap-1.5 text-xs text-ink-soft sm:text-sm">
          <Clock3 className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
          Heure souhaitée {formatTransportTime(request.time)}
        </p>
      )}
      <span className={isOpen ? 'rounded-full bg-sage-soft px-2.5 py-1 text-[11px] font-semibold text-sage' : 'rounded-full bg-cream-deep px-2.5 py-1 text-[11px] font-semibold text-ink-soft'}>
        {status}
      </span>
    </div>
  )
}

export function TransportMoveDialog({ action, cities = [], onClose, onSubmit }: {
  action: MoveAction
  cities?: string[]
  onClose: () => void
  onSubmit: (form: MoveForm) => Promise<void>
}) {
  const isEdit = action.kind === 'editRequest'
  const isAccept = action.kind === 'accept'
  const isBooking = action.kind === 'book'
  const editedRequest = isEdit ? action.request : undefined
  const acceptedRequest = isAccept ? action.request : undefined
  const today = currentTransportDate()
  const [form, setForm] = useState<MoveForm>(() => ({
    fromCity: editedRequest?.fromCity ?? '',
    toCity: editedRequest?.toCity ?? '',
    date: editedRequest?.date ?? '',
    volumeDescription: editedRequest?.volumeDescription ?? '',
    notes: editedRequest?.notes ?? '',
    amount: editedRequest?.budget == null ? '' : String(editedRequest.budget),
    time: editedRequest?.time ?? acceptedRequest?.time ?? null,
    googleMapsUrl: editedRequest?.googleMapsUrl ?? acceptedRequest?.googleMapsUrl ?? '',
    furniturePhotos: editedRequest?.furniturePhotos ?? acceptedRequest?.furniturePhotos ?? [],
  }))
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [pendingDetails, setPendingDetails] = useState({ location: false, photos: false })
  const [weekStart, setWeekStart] = useState(editedRequest?.date ?? today)
  const [slotRevision, setSlotRevision] = useState(0)
  const [slotResult, setSlotResult] = useState<{ key: string; slots: TransportSlot[]; failed: boolean } | null>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const fields = useRef<HTMLDivElement>(null)
  const isRequest = action.kind === 'request' || isEdit
  const isQuote = action.kind === 'quote'
  const isInline = isRequest || isQuote || isBooking
  const transporter = action.kind === 'request' || action.kind === 'book' ? action.transporter : undefined
  const transporterId = isAccept ? action.quote.transporterId : transporter?.id ?? editedRequest?.transporterId
  const requiresTime = Boolean(transporterId)
  const browseDates = requiresTime && (isRequest || isBooking)
  const slotDate = acceptedRequest?.date ?? form.date
  const from = browseDates ? (weekStart >= today ? weekStart : today) : slotDate
  const to = browseDates ? addTransportDays(from, 6) : from
  const slotKey = transporterId && isUpcomingMove(from) ? `${transporterId}/${from}/${to}/${slotRevision}` : null
  const currentSlots = slotResult?.key === slotKey ? slotResult : null
  const slots = currentSlots?.slots ?? []
  const dates = [...new Set(slots.map(({ date }) => date))].sort()
  const times = slots.filter(({ date }) => date === slotDate).map(({ time }) => time).sort()
  const selectedTime = form.time && times.includes(form.time) ? form.time : ''
  const submitDisabled = busy || pendingDetails.location || pendingDetails.photos || (requiresTime && !selectedTime)

  useEffect(() => {
    if (!slotKey || !transporterId) return
    const request = new AbortController()
    let refreshing = false

    function load() {
      if (refreshing || !transporterId) return
      refreshing = true
      void getAvailableTransportSlots(transporterId, from, to, request.signal)
        .then((slots) => {
          if (!request.signal.aborted) setSlotResult({ key: slotKey!, slots, failed: false })
        })
        .catch(() => {
          if (!request.signal.aborted) setSlotResult({ key: slotKey!, slots: [], failed: true })
        })
        .finally(() => { refreshing = false })
    }

    load()
    const timer = window.setInterval(load, 15_000)
    window.addEventListener('focus', load)
    return () => {
      request.abort()
      window.clearInterval(timer)
      window.removeEventListener('focus', load)
    }
  }, [from, slotKey, to, transporterId])

  const close = useCallback(() => {
    if (!busy) onClose()
  }, [busy, onClose])

  useEffect(() => {
    if (isInline) heading.current?.focus({ preventScroll: true })
  }, [isInline])

  useEffect(() => {
    if (!isInline) return
    function handleEscape(event: KeyboardEvent) {
      if (event.key === 'Escape' && !event.defaultPrevented) close()
    }
    document.addEventListener('keydown', handleEscape)
    return () => document.removeEventListener('keydown', handleEscape)
  }, [isInline, close])

  useEffect(() => {
    if (error && isInline) fields.current?.scrollTo({ top: 0 })
  }, [error, isInline])

  function set(field: Exclude<keyof MoveForm, 'furniturePhotos'>, value: string) {
    setForm((current) => ({ ...current, [field]: value }))
  }

  function refreshSlots() {
    setSlotRevision((revision) => revision + 1)
  }

  function selectDate(date: string) {
    if (date === form.date) return
    setForm((current) => ({ ...current, date, time: null }))
    setError('')
    if (browseDates && isUpcomingMove(date) && (date < from || date > to)) setWeekStart(date)
  }

  function browseWeek(offset: number) {
    const date = addTransportDays(from, offset)
    setWeekStart(date >= today ? date : today)
    selectDate('')
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitDisabled) return
    let location = form.googleMapsUrl.trim()
    const shortMapLink = isShortTransportGoogleMapsUrl(location)
    if (location && !shortMapLink && !transportGoogleMapsEmbedUrl(location)) {
      setError('Renseigne une adresse, des coordonnées ou un lien Google Maps qui indique un lieu.')
      return
    }
    const input = {
      fromCity: form.fromCity.trim(),
      toCity: form.toCity.trim(),
      date: slotDate,
      volumeDescription: form.volumeDescription.trim(),
      notes: form.notes.trim(),
      amount: form.amount.trim(),
      time: selectedTime || null,
      furniturePhotos: form.furniturePhotos,
    }
    if ((isRequest || isBooking) && (!input.fromCity || !input.toCity || !input.volumeDescription)) {
      setError('Indique le trajet et les objets à transporter.')
      return
    }
    setError('')
    setBusy(true)
    try {
      if (shortMapLink) {
        location = await resolveTransportGoogleMapsUrl(location)
        if (!transportGoogleMapsEmbedUrl(location)) {
          setError('Impossible de trouver le lieu de ce lien Google Maps. Saisis une adresse ou des coordonnées.')
          return
        }
      }
      await onSubmit({ ...input, googleMapsUrl: location ? new URL(location).href : '' })
    } catch (failure) {
      const fallback = isAccept || isBooking ? 'Impossible de continuer vers le paiement.'
        : isQuote ? 'Impossible d’envoyer le devis.' : 'Impossible d’enregistrer ta demande.'
      setError(failure instanceof Error ? failure.message : fallback)
      if (requiresTime) refreshSlots()
    } finally {
      setBusy(false)
    }
  }

  const title = titles[action.kind]
  const detailFields = !isQuote && (
    <TransportMoveDetailsFields
      departureCity={acceptedRequest?.fromCity ?? form.fromCity}
      value={form}
      disabled={busy}
      pending={pendingDetails}
      onChange={(details) => {
        setError('')
        setForm((current) => ({ ...current, ...details }))
      }}
      onPendingChange={(field, pending) => setPendingDetails((current) => ({ ...current, [field]: pending }))}
    />
  )
  const cityList = (isRequest || isBooking) && cities.length > 0 ? 'transport-request-cities' : undefined
  let slotStatus: string | null = null
  if (!slotDate) slotStatus = 'Choisis d’abord une date.'
  else if (!isUpcomingMove(slotDate)) slotStatus = 'Les créneaux sont proposés à partir d’aujourd’hui.'
  else if (!currentSlots && !browseDates) slotStatus = 'Chargement des créneaux…'
  else if (currentSlots?.failed && !browseDates) slotStatus = 'Impossible de charger les créneaux.'
  else if (currentSlots && !currentSlots.failed && times.length === 0 && (!browseDates || dates.length > 0)) {
    slotStatus = 'Aucun créneau libre pour cette date.'
  }

  const timeField = requiresTime && (
    <MoveField id="transport-move-time" label="Heure du déménagement" icon={Clock3} required>
      <select
        id="transport-move-time"
        className={`${moveFieldClass} disabled:bg-cream disabled:text-ink-soft`}
        required
        disabled={busy || times.length === 0}
        aria-describedby={slotStatus ? 'transport-move-time-status' : undefined}
        value={selectedTime}
        onChange={(event) => {
          set('time', event.target.value)
          setError('')
        }}
      >
        <option value="">Choisir un créneau</option>
        {times.map((time) => <option key={time} value={time}>{formatTransportTime(time)}</option>)}
      </select>
      {slotStatus && (
        <p id="transport-move-time-status" role="status" className="mt-1.5 text-xs text-ink-soft">
          {slotStatus}
        </p>
      )}
      {!browseDates && currentSlots && times.length === 0 && (
        <button type="button" className="btn-ghost btn-sm mt-1.5" disabled={busy} onClick={refreshSlots}>
          Actualiser les créneaux
        </button>
      )}
    </MoveField>
  )

  const datePicker = browseDates && (
    <div className="rounded-xl border border-ink/10 bg-cream/55 p-3 sm:col-span-2">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <p className="text-[13px] font-semibold">Dates avec un créneau libre</p>
          <p className="mt-0.5 text-xs text-ink-soft">Du {formatTransportDate(from)} au {formatTransportDate(to)}</p>
        </div>
        <div className="flex gap-1.5">
          <button type="button" className={browseWeekButtonClass} onClick={() => browseWeek(-7)}
            disabled={from === today} aria-label="Voir les 7 jours précédents">
            <ChevronLeft className="size-4" aria-hidden="true" />
          </button>
          <button type="button" className={browseWeekButtonClass} onClick={() => browseWeek(7)}
            aria-label="Voir les 7 jours suivants">
            <ChevronRight className="size-4" aria-hidden="true" />
          </button>
        </div>
      </div>
      {!currentSlots && <p role="status" className="mt-2 text-xs text-ink-soft">Chargement des dates…</p>}
      {currentSlots?.failed && (
        <div className="mt-2 flex flex-wrap items-center gap-2">
          <p role="status" className="text-xs text-red-700">Impossible de charger les dates.</p>
          <button type="button" onClick={refreshSlots} className="btn-ghost btn-sm">Réessayer</button>
        </div>
      )}
      {currentSlots && !currentSlots.failed && dates.length === 0 && (
        <p role="status" className="mt-2 text-xs text-ink-soft">Aucun créneau libre sur cette période.</p>
      )}
      {dates.length > 0 && (
        <div className="mt-2 flex flex-wrap gap-1.5">
          {dates.map((date) => (
            <button key={date} type="button" onClick={() => selectDate(date)} aria-pressed={date === slotDate}
              className={cn(
                'rounded-lg border px-2.5 py-1.5 text-xs font-semibold transition',
                date === slotDate ? 'border-ink bg-ink text-cream' : 'border-ink/10 bg-white text-ink hover:bg-cream-deep',
              )}>
              {formatTransportDate(date)}
            </button>
          ))}
        </div>
      )}
    </div>
  )

  const amountField = (
    <MoveField id="transport-amount" label={isQuote ? 'Prix du devis (DT)' : 'Budget (DT, facultatif)'} icon={Coins} required={isQuote}>
      <input id="transport-amount" className={moveFieldClass} type="number" required={isQuote}
        min={0} max={999999999.99} step={0.01} value={form.amount}
        placeholder={isQuote ? 'Ex. 55' : 'Ex. 50, 100, 200'}
        aria-describedby={isQuote ? 'transport-quote-price-help' : undefined}
        onChange={(event) => set('amount', event.target.value)} />
      {isQuote && <p id="transport-quote-price-help" className="mt-1.5 text-xs text-ink-soft">Indique le prix total de la prestation.</p>}
    </MoveField>
  )

  const requestFields = (
    <>
      <div className="grid gap-3 sm:grid-cols-2 sm:gap-x-5">
        <MoveField id="transport-from-city" label="Ville de départ" icon={MapPin} required>
          <input id="transport-from-city" className={moveFieldClass} required maxLength={100} list={cityList}
            placeholder="Ex. Tunis"
            value={form.fromCity} onChange={(event) => set('fromCity', event.target.value)} />
        </MoveField>
        <MoveField id="transport-to-city" label="Ville d’arrivée" icon={MapPin} required>
          <input id="transport-to-city" className={moveFieldClass} required maxLength={100} list={cityList}
            placeholder="Ex. Sousse"
            value={form.toCity} onChange={(event) => set('toCity', event.target.value)} />
        </MoveField>
        {datePicker}
        <MoveField id="transport-move-date" label="Date souhaitée" icon={CalendarDays} required>
          <input id="transport-move-date" className={moveFieldClass} type="date" required min={currentTransportDate()}
            value={form.date} onChange={(event) => selectDate(event.target.value)} />
        </MoveField>
        {timeField}
        {!isBooking && amountField}
      </div>
      {cityList && (
        <datalist id={cityList}>
          {cities.map((city) => <option key={city} value={city} />)}
        </datalist>
      )}
      <MoveField id="transport-move-volume" label="Objets à transporter" icon={Package} required>
        <textarea id="transport-move-volume" className={moveFieldClass} required maxLength={400} rows={2}
          placeholder="Ex. canapé, cartons, bureau, électroménager…"
          value={form.volumeDescription} onChange={(event) => set('volumeDescription', event.target.value)} />
      </MoveField>
    </>
  )

  if (isInline) {
    const description = action.kind === 'book'
      ? `Choisis un créneau et indique le trajet. Le tarif de réservation de ${action.transporter.name} est de ${formatTransportPrice(action.transporter.baseRate)}.`
      : isQuote
      ? 'Propose un prix et précise les services inclus pour répondre à la demande de l’étudiant.'
      : isEdit
        ? 'Mets à jour le trajet, la date ou les détails de ton déménagement.'
        : transporter
          ? 'Décris ton trajet pour recevoir un prix personnalisé avant de réserver.'
          : 'Décris ton besoin pour recevoir des devis de transporteurs.'
    const submitLabel = isBooking ? 'Continuer vers le paiement' : isEdit ? 'Enregistrer' : isQuote ? 'Envoyer le devis' : title

    return (
      <TransportPanel
        id={isQuote ? 'transport-quote-panel' : 'transport-request-panel'}
        title={title}
        icon={isRequest ? Package : undefined}
        description={description}
        illustration={isQuote}
        headingRef={heading}
        onClose={close}
        closeDisabled={busy}
      >
        <form onSubmit={submit} aria-busy={busy} className="flex min-h-0 flex-1 flex-col">
          <TransportPanelBody bodyRef={fields} label={isBooking ? 'Détails de la réservation' : isQuote ? 'Champs du devis' : 'Champs de la demande de devis'}>
            {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
            {isEdit && action.hasPendingQuotes && (
              <p className="flex items-start gap-2.5 rounded-xl bg-clay-soft/55 px-3 py-2.5 text-xs text-ink">
                <Info className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
                Si tu changes la demande, les devis en attente seront clôturés. Les transporteurs pourront en envoyer de nouveaux.
              </p>
            )}
            {isQuote && (
              <>
                <QuoteRequestSummary request={action.request} />
                <TransportMoveAttachments move={action.request} />
              </>
            )}
            {transporter && (
              <div className="relative isolate flex min-h-16 items-center gap-3 overflow-hidden rounded-2xl border border-clay/10 bg-clay-soft/50 p-3 sm:pr-40">
                <span className="grid size-10 shrink-0 place-items-center rounded-full bg-white text-clay-deep">
                  <Truck className="size-5" aria-hidden="true" />
                </span>
                <div className="flex min-w-0 flex-wrap items-center gap-x-4 gap-y-1">
                  <div className="min-w-0">
                    <p className="text-xs text-ink-soft">Transporteur sélectionné</p>
                    <p className="break-words text-sm font-semibold">{transporter.name}</p>
                  </div>
                  {transporter.active && (
                    <span className="inline-flex items-center gap-1 rounded-full bg-emerald-100 px-2 py-1 text-[11px] font-semibold text-emerald-800">
                      <CircleCheck className="size-3.5" aria-hidden="true" /> Profil actif
                    </span>
                  )}
                </div>
                <img src="/img/transport-profile-van.png" alt=""
                  className="pointer-events-none absolute bottom-0 right-2 -z-10 hidden h-16 w-36 object-contain object-right sm:block" />
              </div>
            )}
            <fieldset disabled={busy} className="min-w-0 space-y-4">
              {isQuote ? amountField : requestFields}
              <MoveField id="transport-move-notes" label="Précisions supplémentaires (facultatif)" icon={FileText}>
                <textarea id="transport-move-notes" className={moveFieldClass} rows={isQuote ? 3 : 2}
                  maxLength={1000}
                  placeholder={isQuote ? 'Ex. aide au chargement incluse, conditions…' : 'Étage, ascenseur, aide au chargement…'}
                  value={form.notes} onChange={(event) => set('notes', event.target.value)} />
              </MoveField>
              {detailFields}
            </fieldset>
            <p className="flex items-center gap-2.5 rounded-xl bg-clay-soft/55 px-3 py-2.5 text-xs text-ink">
              <Info className="size-4 shrink-0 text-clay-deep" aria-hidden="true" />
              {isQuote ? 'Indique les éventuelles conditions de la prestation.'
                : isBooking ? 'Un inventaire précis aide le transporteur à préparer le déménagement.'
                  : 'Un inventaire précis aide le transporteur à estimer le volume et le prix.'}
            </p>
          </TransportPanelBody>
          <footer className="flex shrink-0 flex-wrap items-center justify-between gap-2 border-t border-ink/8 bg-white px-4 py-2.5 sm:px-6 sm:py-3">
            <button type="button" onClick={close} disabled={busy} className="btn-ghost btn-sm border border-ink/10">
              <X className="size-4" aria-hidden="true" /> Annuler
            </button>
            <button type="submit" disabled={submitDisabled} className="btn-primary btn-sm bg-gradient-to-br from-[#d97830] to-[#a84612] text-white">
              <Send className="size-4" aria-hidden="true" />
              {busy ? 'Enregistrement…' : submitLabel}
            </button>
          </footer>
        </form>
      </TransportPanel>
    )
  }

  return (
    <Modal open onClose={close} title={title} size="lg" closeDisabled={busy}>
      <form onSubmit={submit} aria-busy={busy} className="space-y-4">
        {isAccept && (
          <>
            <p className="text-sm text-ink-soft">
              Tu réserves le transport de <strong className="text-ink">{action.quote.transporterName}</strong> pour{' '}
              <strong className="text-ink">{formatTransportPrice(action.quote.price)}</strong> le{' '}
              <strong className="text-ink">{formatTransportDate(action.request.date)}</strong>.
            </p>
            {timeField}
            {detailFields}
          </>
        )}
        {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
        <div className="flex justify-end gap-2 border-t border-ink/[0.06] pt-4">
          <button type="button" onClick={close} disabled={busy} className="btn-ghost btn-sm">Annuler</button>
          <button type="submit" disabled={submitDisabled} className="btn-primary btn-sm bg-emerald-700 text-white hover:bg-emerald-800">
            {busy ? 'Chargement…' : 'Continuer vers le paiement'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
