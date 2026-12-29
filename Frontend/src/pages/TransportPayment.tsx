import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { ArrowLeft, Banknote, CircleCheck, CircleX, CreditCard, LoaderCircle, Truck } from 'lucide-react'
import { ApiError, USE_MOCKS } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import {
  TRANSPORT_PAYMENT_PATH,
  cancelTransportPayment,
  confirmTransportPayment,
  createTransportPayment,
  getTransportPayment,
  getTransportPaymentConfig,
  type TransportPaymentDraft,
  type TransportPaymentMethod,
  type TransportPaymentMode,
  type TransportPaymentResult,
} from '@/lib/transportPayments'
import {
  acceptTransportQuote,
  formatTransportDate,
  formatTransportPrice,
  formatTransportTime,
  readDemoProfiles,
  reserveTransportDirect,
} from '@/lib/transportRequests'
import { createTransportCard, stripeTestEnabled } from '@/lib/transportStripe'

const RESERVATIONS_PATH = '/demenagement?tab=reservations'
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const PRIMARY_BUTTON = 'inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-sage px-5 py-2.5 text-sm font-semibold text-white transition hover:brightness-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sage disabled:opacity-50'
const SECONDARY_BUTTON = 'inline-flex min-h-10 items-center justify-center gap-2 rounded-xl border border-ink/15 px-4 py-2 text-sm font-semibold transition hover:bg-cream focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sage disabled:opacity-50'

function formatAmount(amount: number, currency: string) {
  if (currency === 'TND') return formatTransportPrice(amount)
  return new Intl.NumberFormat('fr-FR', { style: 'currency', currency }).format(amount)
}

function paymentUrl(id: string) {
  return `${TRANSPORT_PAYMENT_PATH}?checkout=${encodeURIComponent(id)}`
}

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError && !/^API \d+$/.test(error.message) ? error.message : fallback
}

type PaymentPopup = {
  kind: 'success' | 'refused' | 'cash'
  message: string
}

export function TransportPayment() {
  const { session, isAuthenticated } = useAuth()
  const accountEmail = session?.email
  const location = useLocation()
  const navigate = useNavigate()
  const draft = (location.state as { draft?: TransportPaymentDraft } | null)?.draft
  const params = new URLSearchParams(location.search)
  const requestedCheckoutId = params.get('checkout')
  const checkoutId = requestedCheckoutId && UUID.test(requestedCheckoutId) ? requestedCheckoutId : null
  const cleanUrl = checkoutId ? paymentUrl(checkoutId) : TRANSPORT_PAYMENT_PATH
  const [attemptId, setAttemptId] = useState(() => crypto.randomUUID())
  const [recoverRevision, setRecoverRevision] = useState(0)
  const [accountPayment, setAccountPayment] = useState<{
    email: string | undefined
    payment: TransportPaymentResult
  } | null>(null)
  const payment = accountPayment?.email === accountEmail ? accountPayment?.payment ?? null : null
  const [recovering, setRecovering] = useState(false)
  const [busy, setBusy] = useState(false)
  const [awaitingVerification, setAwaitingVerification] = useState(false)
  const [selected, setSelected] = useState<TransportPaymentMethod>('CASH')
  const [error, setError] = useState('')
  const [popup, setPopup] = useState<PaymentPopup | null>(null)
  const knownCheckout = useRef<{ id: string; email: string } | null>(null)
  const [paymentMode, setPaymentMode] = useState<TransportPaymentMode>('DISABLED')

  useEffect(() => {
    if (USE_MOCKS) return
    let active = true
    getTransportPaymentConfig()
      .then((config) => { if (active) setPaymentMode(config.mode) })
      .catch(() => { if (active) setPaymentMode('DISABLED') })
    return () => { active = false }
  }, [])

  const sandboxAvailable = !USE_MOCKS && paymentMode === 'SANDBOX'
  const realStripeAvailable = !USE_MOCKS && paymentMode === 'STRIPE_TEST' && stripeTestEnabled
  const onlineAvailable = sandboxAvailable || realStripeAvailable

  function displayResult(result: TransportPaymentResult, showFailure = true) {
    setAccountPayment({ email: accountEmail, payment: result })
    if (result.status === 'PAID') {
      setAwaitingVerification(false)
      setPopup({ kind: 'success', message: 'Le paiement en ligne est accepté. Ta réservation a été confirmée et le transporteur la voit comme payée.' })
    } else if (result.status === 'CASH_DUE') {
      setPopup({ kind: 'cash', message: 'Ta réservation est confirmée. Tu paieras le transporteur en espèces au moment du déménagement.' })
    } else if (result.status === 'FAILED' && showFailure) {
      setAwaitingVerification(false)
      setPopup({ kind: 'refused', message: 'La carte a été refusée. Tu peux réessayer avec une autre carte ou choisir les espèces.' })
    }
  }

  useEffect(() => {
    if (location.pathname + location.search !== cleanUrl) {
      navigate(cleanUrl, { replace: true, state: location.state })
    }
  }, [cleanUrl, location.pathname, location.search, location.state, navigate])

  useEffect(() => {
    if (!accountEmail || !checkoutId) return
    if (knownCheckout.current?.id === checkoutId && knownCheckout.current.email === accountEmail) return
    const request = new AbortController()
    setError('')
    setRecovering(true)
    getTransportPayment(checkoutId, request.signal)
      .then((result) => {
        if (request.signal.aborted) return
        knownCheckout.current = { id: result.id, email: accountEmail }
        setPopup(null)
        setSelected(result.method)
        displayResult(result)
      })
      .catch((error: unknown) => {
        if (!request.signal.aborted) {
          setError(errorMessage(error, 'La récupération du paiement a échoué.'))
        }
      })
      .finally(() => { if (!request.signal.aborted) setRecovering(false) })
    return () => request.abort()
  }, [accountEmail, checkoutId, recoverRevision])

  async function startPayment() {
    if (!draft || !session || busy) return
    setBusy(true)
    setError('')
    try {
      if (USE_MOCKS) {
        const account = {
          email: session.email,
          name: session.name,
          profile: readDemoProfiles()[session.email]?.profile ?? null,
        }
        const booking = draft.booking
        if (booking.offerId) {
          await acceptTransportQuote(booking.offerId, booking.time, account, booking)
        } else if (booking.transporterId && booking.fromCity && booking.toCity && booking.date && booking.volumeDescription) {
          const { transporterId, fromCity, toCity, date, time, volumeDescription } = booking
          await reserveTransportDirect({
            ...booking, transporterId, fromCity, toCity, date, time, volumeDescription, notes: booking.notes ?? '',
          }, account)
        } else {
          throw new ApiError('Il manque des informations pour réserver ce déménagement.')
        }
        displayResult({ id: attemptId, method: 'CASH', status: 'CASH_DUE', amount: draft.amount, currency: 'TND' })
      } else {
        let result: TransportPaymentResult
        try {
          result = await createTransportPayment(attemptId, selected, draft)
        } catch (error) {
          // A lost response can leave a server-side checkout with this same ID.
          if (error instanceof ApiError && error.status !== 409 && (error.status ?? 500) < 500) throw error
          result = await getTransportPayment(attemptId).catch(() => { throw error })
        }
        knownCheckout.current = { id: result.id, email: session.email }
        displayResult(result)
        navigate(paymentUrl(result.id), { replace: true, state: { draft } })
      }
    } catch (error) {
      setError(errorMessage(error, 'Impossible de préparer ce paiement. Réessaie.'))
    } finally {
      setBusy(false)
    }
  }

  async function reconcile(cardError?: { type: string; message?: string }, cardNumber?: string) {
    if (!payment) return
    setError('')
    try {
      const result = await confirmTransportPayment(payment.id, cardNumber)
      displayResult(result, !cardError)
      if (result.status === 'PAID' || result.status === 'CASH_DUE') return
      if (result.status === 'CANCELLED') {
        setAwaitingVerification(false)
        return
      }
      if (cardError?.type === 'card_error' || result.status === 'FAILED') {
        setAwaitingVerification(false)
        setPopup({ kind: 'refused', message: cardError?.message ?? 'La carte a été refusée. Tu peux réessayer ou payer en espèces.' })
      } else if (cardError) {
        setError(cardError.message ?? 'Les informations de paiement n’ont pas pu être validées.')
      } else {
        setAwaitingVerification(true)
        setError('Le paiement est en cours de vérification. Tu peux réessayer dans quelques instants.')
      }
    } catch {
      if (cardError?.type === 'card_error') {
        setPopup({ kind: 'refused', message: cardError.message ?? 'La carte a été refusée. Tu peux réessayer ou payer en espèces.' })
      } else {
        setAwaitingVerification(true)
        setError('Le statut du paiement n’a pas pu être vérifié. Vérifie-le avant de réessayer.')
      }
    }
  }

  function chooseAgain() {
    setAccountPayment(null)
    setAwaitingVerification(false)
    setSelected('CASH')
    setAttemptId(crypto.randomUUID())
    setError('')
    knownCheckout.current = null
    navigate(TRANSPORT_PAYMENT_PATH, { replace: true, state: { draft } })
  }

  async function cancelOnline() {
    if (!payment || busy) return
    setBusy(true)
    setError('')
    try {
      const result = await cancelTransportPayment(payment.id)
      if (result.status === 'CANCELLED') {
        if (draft) chooseAgain()
        else displayResult(result, false)
      } else {
        displayResult(result, false)
        if (result.status === 'PENDING' || result.status === 'FAILED') {
          setError('Le paiement en ligne est toujours en cours.')
        }
      }
    } catch (error) {
      setError(errorMessage(error, 'Impossible d’annuler ce paiement en ligne. Réessaie.'))
    } finally {
      setBusy(false)
    }
  }

  function closePopup() {
    if (popup?.kind !== 'refused') navigate(RESERVATIONS_PATH, { replace: true })
    setPopup(null)
  }

  if (!isAuthenticated) {
    return <Navigate replace to={`/connexion?returnTo=${encodeURIComponent(cleanUrl)}`} />
  }

  const amount = payment?.amount ?? draft?.amount
  const { booking } = draft ?? {}
  const stripeInProgress = payment?.method === 'STRIPE' && (payment.status === 'PENDING' || payment.status === 'FAILED')
  const absentCheckout = !draft && !checkoutId

  return (
    <section className="mx-auto w-full max-w-5xl px-5 py-8 sm:px-8 sm:py-12">
      <Link to="/demenagement" className="inline-flex items-center gap-2 text-sm font-semibold text-sage hover:underline">
        <ArrowLeft className="size-4" aria-hidden="true" /> Déménagement
      </Link>
      <h1 className="display mt-4 text-3xl text-ink sm:text-5xl">Paiement du déménagement</h1>

      <div className="mt-7 grid items-start gap-5 sm:grid-cols-[1fr_1.7fr]">
        <aside className="rounded-2xl border border-ink/10 bg-white p-5 sm:p-6" aria-labelledby="transport-summary-title">
          <div className="flex items-center gap-3">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-sage-soft text-sage">
              <Truck className="size-5" aria-hidden="true" />
            </span>
            <h2 id="transport-summary-title" className="font-semibold text-ink">Ta réservation</h2>
          </div>
          {draft?.transporterName && <p className="mt-4 font-medium text-ink">{draft.transporterName}</p>}
          {booking?.fromCity && booking.toCity && (
            <p className="mt-1 text-sm text-ink-soft">{booking.fromCity} → {booking.toCity}</p>
          )}
          {booking?.date && (
            <p className="mt-1 text-sm text-ink-soft">{formatTransportDate(booking.date)} à {formatTransportTime(booking.time)}</p>
          )}
          {amount !== undefined && (
            <div className="mt-4 flex items-center justify-between gap-3 border-t border-ink/10 pt-4">
              <span className="text-sm text-ink-soft">Montant</span>
              <strong className="whitespace-nowrap text-xl text-ink">{formatAmount(amount, 'TND')}</strong>
            </div>
          )}
        </aside>

        <div className="rounded-2xl border border-ink/10 bg-white p-5 sm:p-6">
          {absentCheckout && (
            <p className="text-sm text-ink-soft">Choisis d’abord un transporteur et un créneau pour accéder au paiement.</p>
          )}
          {recovering && (
            <p role="status" className="flex items-center gap-2 text-sm text-ink-soft">
              <LoaderCircle className="size-4 animate-spin" aria-hidden="true" /> Vérification du paiement…
            </p>
          )}
          {!recovering && !payment && draft && !checkoutId && (
            <>
              <fieldset disabled={busy}>
                <legend className="mb-3 font-semibold text-ink">Choisis un mode de paiement</legend>
                <PaymentOption
                  icon={Banknote}
                  value="CASH"
                  label="En espèces"
                  detail="Paie directement le transporteur le jour du déménagement."
                  selected={selected}
                  onChange={setSelected}
                />
                <PaymentOption
                  icon={CreditCard}
                  value="STRIPE"
                  label="Carte bancaire"
                  detail={sandboxAvailable
                    ? 'Saisis les informations de ta carte pour confirmer la réservation.'
                    : realStripeAvailable
                      ? 'Paiement sécurisé par carte.'
                      : paymentMode === 'STRIPE_TEST'
                        ? 'Clé publique de paiement manquante dans Frontend/.env.local.'
                        : 'Paiement en ligne indisponible sur cette instance.'}
                  selected={selected}
                  onChange={setSelected}
                  disabled={!onlineAvailable}
                />
              </fieldset>
              <button type="button" className={`${PRIMARY_BUTTON} mt-5 w-full sm:w-auto`} disabled={busy} onClick={() => void startPayment()}>
                {busy && <LoaderCircle className="size-4 animate-spin" aria-hidden="true" />}
                {selected === 'CASH' ? 'Confirmer en espèces' : 'Continuer vers le paiement'}
              </button>
            </>
          )}
          {stripeInProgress && (
            <>
              <h2 className="font-semibold text-ink">Paiement par carte</h2>
              {payment.stripeAmount != null && payment.stripeCurrency && (
                <p className="mt-2 text-sm text-ink-soft">
                  Montant à payer <strong className="text-ink">{formatAmount(payment.stripeAmount, payment.stripeCurrency)}</strong>
                </p>
              )}
              {!awaitingVerification && payment.clientSecret && payment.sandbox && sandboxAvailable && (
                <SandboxCardForm
                  key={payment.id}
                  checkoutId={payment.id}
                  busy={busy}
                  onBusy={setBusy}
                  onResult={(cardNumber) => reconcile(undefined, cardNumber)}
                  onCancel={() => void cancelOnline()}
                />
              )}
              {!awaitingVerification && payment.clientSecret && !payment.sandbox && realStripeAvailable && (
                <StripeCardForm
                  key={payment.id}
                  clientSecret={payment.clientSecret}
                  checkoutId={payment.id}
                  busy={busy}
                  onBusy={setBusy}
                  onResult={reconcile}
                  onCancel={() => void cancelOnline()}
                />
              )}
            </>
          )}
          {payment?.status === 'CANCELLED' && (
            <>
              <p className="mb-4 text-sm text-ink-soft">Le paiement en ligne a été annulé.</p>
              {draft
                ? <button type="button" onClick={chooseAgain} className={PRIMARY_BUTTON}>Choisir un mode de paiement</button>
                : <Link to="/demenagement" className={PRIMARY_BUTTON}>Retour au déménagement</Link>}
            </>
          )}
          {(payment?.status === 'PAID' || payment?.status === 'CASH_DUE') && (
            <Link to={RESERVATIONS_PATH} className={PRIMARY_BUTTON}>Voir mes réservations</Link>
          )}
          {!recovering && !payment && checkoutId && error && (
            <button type="button" className={SECONDARY_BUTTON} onClick={() => setRecoverRevision((revision) => revision + 1)}>
              Vérifier à nouveau le paiement
            </button>
          )}
          {error && <p className="mt-4 rounded-xl bg-red-50 px-3 py-2 text-sm text-red-700" role="alert">{error}</p>}
        </div>
      </div>
      {popup && payment && <TransportPaymentPopup popup={popup} onClose={closePopup} />}
    </section>
  )
}

function PaymentOption({ icon: Icon, value, label, detail, selected, disabled, onChange }: {
  icon: typeof Banknote
  value: TransportPaymentMethod
  label: string
  detail: string
  selected: TransportPaymentMethod
  disabled?: boolean
  onChange: (value: TransportPaymentMethod) => void
}) {
  return (
    <label className={`mb-2 flex cursor-pointer items-center gap-3 rounded-xl border p-3 transition has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-sage has-[:disabled]:cursor-default has-[:disabled]:opacity-55 ${selected === value ? 'border-sage bg-sage-soft/35' : 'border-ink/10'}`}>
      <Icon className="size-5 shrink-0 text-sage" aria-hidden="true" />
      <span className="flex-1">
        <span className="block text-sm font-semibold text-ink">{label}</span>
        <span className="block text-xs leading-relaxed text-ink-soft">{detail}</span>
      </span>
      <input
        name="transport-payment-method"
        type="radio"
        value={value}
        checked={selected === value}
        disabled={disabled}
        onChange={() => onChange(value)}
        className="size-4 accent-sage"
      />
    </label>
  )
}

function SandboxCardForm({ checkoutId, busy, onBusy, onResult, onCancel }: {
  checkoutId: string
  busy: boolean
  onBusy: (busy: boolean) => void
  onResult: (cardNumber: string) => Promise<void>
  onCancel: () => void
}) {
  const [cardNumber, setCardNumber] = useState('4242 4242 4242 4242')
  const [error, setError] = useState('')

  async function submitCard(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const digits = cardNumber.replace(/\D/g, '')
    if (digits.length < 13 || digits.length > 19) {
      setError('Saisis un numéro de carte valide (13 à 19 chiffres).')
      return
    }
    onBusy(true)
    try {
      setError('')
      await onResult(digits)
    } finally {
      onBusy(false)
    }
  }

  return (
    <form className="mt-4" onSubmit={submitCard}>
      <p className="text-sm text-ink-soft">
        Saisissez les informations de la carte pour confirmer la réservation.
      </p>
      <label className="mt-3 block text-sm font-medium text-ink" htmlFor={`sandbox-card-${checkoutId}`}>
        Numéro de carte
      </label>
      <input
        id={`sandbox-card-${checkoutId}`}
        className="mt-1 w-full rounded-xl border border-ink/15 bg-cream/30 px-3 py-2 text-sm text-ink focus-visible:outline-2 focus-visible:outline-sage"
        inputMode="numeric"
        autoComplete="cc-number"
        value={cardNumber}
        onChange={(event) => setCardNumber(event.target.value)}
        disabled={busy}
      />
      {error && <p role="alert" className="mt-2 text-sm text-red-700">{error}</p>}
      <div className="mt-4 flex flex-wrap gap-2">
        <button className={`${PRIMARY_BUTTON} w-full sm:w-auto`} type="submit" disabled={busy}>
          {busy && <LoaderCircle className="size-4 animate-spin" aria-hidden="true" />}
          Valider le paiement
        </button>
        <button type="button" className={SECONDARY_BUTTON} disabled={busy} onClick={onCancel}>
          Annuler
        </button>
      </div>
    </form>
  )
}

function StripeCardForm({ clientSecret, checkoutId, busy, onBusy, onResult, onCancel }: {
  clientSecret: string
  checkoutId: string
  busy: boolean
  onBusy: (busy: boolean) => void
  onResult: (error?: { type: string; message?: string }) => Promise<void>
  onCancel: () => void
}) {
  const container = useRef<HTMLDivElement>(null)
  const card = useRef<Awaited<ReturnType<typeof createTransportCard>> | null>(null)
  const [ready, setReady] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    let cancelled = false
    createTransportCard(clientSecret)
      .then((created) => {
        if (cancelled || !container.current) {
          created.element.destroy()
          return
        }
        card.current = created
        created.element.on('ready', () => { if (!cancelled) setReady(true) })
        created.element.on('loaderror', () => {
          if (!cancelled) setError("Le formulaire de paiement n'a pas pu être chargé.")
        })
        created.element.mount(container.current)
      })
      .catch(() => { if (!cancelled) setError("Le formulaire de paiement n'a pas pu être chargé.") })
    return () => {
      cancelled = true
      card.current?.element.destroy()
      card.current = null
    }
  }, [clientSecret])

  async function submitCard(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || !ready || !card.current) return
    onBusy(true)
    try {
      const result = await card.current.confirm(new URL(paymentUrl(checkoutId), window.location.origin).href)
      if (result.error?.type === 'validation_error') {
        setError(result.error.message ?? 'Vérifie les informations de la carte.')
      } else {
        setError('')
        await onResult(result.error)
      }
    } catch {
      await onResult()
    } finally {
      onBusy(false)
    }
  }

  return (
    <form className="mt-4" onSubmit={submitCard}>
      {!ready && !error && <p role="status" className="text-sm text-ink-soft">Chargement du formulaire de paiement…</p>}
      <div ref={container} />
      {error && <p role="alert" className="mt-2 text-sm text-red-700">{error}</p>}
      <div className="mt-4 flex flex-wrap gap-2">
        <button className={`${PRIMARY_BUTTON} w-full sm:w-auto`} type="submit" disabled={!ready || busy}>
          {busy && <LoaderCircle className="size-4 animate-spin" aria-hidden="true" />}
          Valider le paiement
        </button>
        <button type="button" className={SECONDARY_BUTTON} disabled={busy} onClick={onCancel}>
          Annuler
        </button>
      </div>
    </form>
  )
}

function TransportPaymentPopup({ popup, onClose }: { popup: PaymentPopup; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const rejected = popup.kind === 'refused'
  const Icon = rejected ? CircleX : CircleCheck
  const title = rejected ? 'Paiement refusé' : popup.kind === 'cash' ? 'Réservation confirmée' : 'Paiement accepté'

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => { element?.close() }
  }, [])

  return (
    <dialog
      ref={dialog}
      aria-labelledby="transport-payment-popup-title"
      aria-describedby="transport-payment-popup-detail"
      onCancel={(event) => { event.preventDefault(); onClose() }}
      className="fixed inset-0 m-auto w-[calc(100%-2rem)] max-w-md rounded-2xl border border-ink/10 bg-white p-6 text-ink shadow-lift backdrop:bg-ink/50"
    >
      <span className={`grid size-12 place-items-center rounded-2xl ${rejected ? 'bg-red-50 text-red-700' : 'bg-sage-soft text-sage'}`}>
        <Icon className="size-6" aria-hidden="true" />
      </span>
      <h2 id="transport-payment-popup-title" className="mt-4 text-xl font-bold">{title}</h2>
      <p id="transport-payment-popup-detail" className="mt-2 text-sm leading-relaxed text-ink-soft">{popup.message}</p>
      <button type="button" autoFocus onClick={onClose} className={`${PRIMARY_BUTTON} mt-5 w-full`}>
        {rejected ? 'Revenir au paiement' : 'Voir mes réservations'}
      </button>
    </dialog>
  )
}
