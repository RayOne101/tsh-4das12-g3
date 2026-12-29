import { useEffect, useMemo, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import {
  CalendarDays,
  Check,
  FileText,
  MapPin,
  Package,
  Plus,
  SlidersHorizontal,
  Truck,
  X,
} from 'lucide-react'
import { TransportContactLink, TransportRequestCards, TransportReservationCards } from '@/components/TransportActivityCards'
import { TransportCalendar } from '@/components/TransportCalendar'
import { TransportCancelReservationDialog } from '@/components/TransportCancelReservationDialog'
import { TransportDeleteDialog } from '@/components/TransportDeleteDialog'
import { TransportMoveDialog, type MoveAction, type MoveForm } from '@/components/TransportMoveDialog'
import { TransportPanel, TransportPanelBody } from '@/components/TransportPanel'
import { TransportProfileEditor, type TransportProfileForm } from '@/components/TransportProfileEditor'
import { useAuth } from '@/lib/auth'
import {
  ApiError,
  USE_MOCKS,
  deactivateTransportProfile,
  getOwnTransportProfile,
  saveTransportProfile,
  searchTransportProfiles,
  type TransportProfile,
} from '@/lib/api'
import { TND } from '@/lib/data'
import { useToast } from '@/lib/toast'
import {
  acceptTransportQuote,
  cancelTransportReservation,
  createTransportRequest,
  deleteTransportRequest,
  demoProfilesKey,
  getTransportActivity,
  readDemoProfiles,
  saveDemoProfile,
  sendTransportQuote,
  updateTransportRequest,
  type ProfileResults,
  type TransportActivity,
  type TransportRequest,
  type TransportReservation,
} from '@/lib/transportRequests'
import { cn } from '@/lib/utils'

function initialOffer(name = ''): TransportProfileForm {
  return {
    name,
    phone: '+216 ',
    city: 'Tunis',
    zones: 'Grand Tunis',
    vehicle: 'Fourgonnette utilitaire',
    capacity: '10',
    baseRate: '50',
    availability: 'Disponible 7j/7',
    helperIncluded: true,
    description: '',
  }
}

const requiredFields = {
  name: ['le nom complet', 100],
  city: ['la ville', 80],
  zones: ['les zones desservies', 200],
  vehicle: ['le véhicule', 80],
  availability: ['les disponibilités', 120],
} as const

function validateOffer(form: TransportProfileForm) {
  const errors: Record<string, string> = {}
  for (const [field, [label, limit]] of Object.entries(requiredFields)) {
    const value = form[field as keyof typeof requiredFields].trim()
    if (!value) errors[field] = `Indique ${label}.`
    else if (value.length > limit) errors[field] = `${limit} caractères maximum.`
  }
  if (!/^\+216\d{8}$/.test(form.phone)) errors.phone = 'Saisis +216 suivi de 8 chiffres.'
  if (!/^\d{1,4}(\.\d{1,2})?$/.test(form.capacity) || Number(form.capacity) <= 0) {
    errors.capacity = 'Indique un volume positif, avec 4 chiffres et 2 décimales maximum.'
  }
  if (!/^\d{1,6}(\.\d{1,3})?$/.test(form.baseRate) || Number(form.baseRate) <= 0) {
    errors.baseRate = 'Indique un tarif positif, avec 6 chiffres et 3 décimales maximum.'
  }
  if (form.description.trim().length > 500) errors.description = '500 caractères maximum.'
  return errors
}

function profileForm(profile: TransportProfile | null, name?: string) {
  if (!profile) return initialOffer(name)
  return { ...profile, phone: profile.phone ?? '', capacity: String(profile.capacity), baseRate: String(profile.baseRate) }
}

type CatalogTab = 'transporters' | 'requests' | 'reservations'

function matchesCity(move: { fromCity: string; toCity: string }, search: string) {
  const city = search.toLowerCase()
  return move.fromCity.toLowerCase().includes(city) || move.toCity.toLowerCase().includes(city)
}

export function Transport() {
  const { session, addTransporterRole } = useAuth()
  const { toast } = useToast()
  const [params, setParams] = useSearchParams()

  const [selectedTab, setSelectedTab] = useState<CatalogTab>('transporters')
  const [transporters, setTransporters] = useState<TransportProfile[]>([])
  const [activity, setActivity] = useState<{ account: string; data: TransportActivity } | null>(null)
  const [activityRevision, setActivityRevision] = useState(0)
  const [activityError, setActivityError] = useState('')
  const [activityLoading, setActivityLoading] = useState(false)
  const [selectedCity, setSelectedCity] = useState('Toutes')
  const [onlyWithHelper, setOnlyWithHelper] = useState(false)
  const [vehicleFilter, setVehicleFilter] = useState('')
  const [filtersOpen, setFiltersOpen] = useState(false)
  const catalogScroll = useRef<HTMLDivElement>(null)
  const [listRevision, setListRevision] = useState(0)
  const [listError, setListError] = useState('')
  const [listLoading, setListLoading] = useState(!USE_MOCKS)

  const [offerOpen, setOfferOpen] = useState(false)
  const offerTrigger = useRef<HTMLButtonElement>(null)
  const [moveAction, setMoveAction] = useState<MoveAction | null>(null)
  const [moveBusy, setMoveBusy] = useState(false)
  const [requestToDelete, setRequestToDelete] = useState<TransportRequest | null>(null)
  const [reservationToCancel, setReservationToCancel] = useState<TransportReservation | null>(null)
  const [reservationCancelError, setReservationCancelError] = useState('')

  const [offerForm, setOfferForm] = useState(() => initialOffer(session?.name))
  const [ownProfiles, setOwnProfiles] = useState<ProfileResults>(readDemoProfiles)
  const [profileRetry, setProfileRetry] = useState(0)
  const [offerErrors, setOfferErrors] = useState<Record<string, string>>({})
  const [offerError, setOfferError] = useState('')
  const [offerBusy, setOfferBusy] = useState(false)
  const account = session?.email
  const name = session?.name
  const profileResult = account === undefined ? undefined : ownProfiles[account]
  const ownProfile = profileResult?.profile ?? null
  const profileLoading = !USE_MOCKS && account !== undefined && !profileResult
  const hasTransportRole = Boolean(session?.roles.includes('transporter'))
  const isCarrier = hasTransportRole || Boolean(ownProfile)
  const canManageProfile = isCarrier || Boolean(session?.roles.includes('owner'))
  const hasStudentRole = Boolean(session?.roles.some((role) => role === 'student' || role === 'user'))
  const canRequest = hasStudentRole && !session?.roles.includes('admin')
    && !canManageProfile && !profileLoading && !profileResult?.error
  const canViewActivity = Boolean(canRequest || ownProfile)
  const activeTab = canViewActivity ? selectedTab : 'transporters'
  const showOfferEditor = offerOpen && canManageProfile && activeTab === 'transporters'
  const showRequestForm = canRequest && (moveAction?.kind === 'request' || moveAction?.kind === 'editRequest')
  const showQuoteForm = ownProfile?.active && moveAction?.kind === 'quote'
  const inlineAction = showRequestForm || showQuoteForm ? moveAction : null
  const showCalendar = isCarrier && activeTab === 'transporters' && !showOfferEditor && !inlineAction
  const showTransporterList = !isCarrier && activeTab === 'transporters' && !showOfferEditor && !inlineAction
  const requestsTitle = canRequest ? 'Mes demandes' : 'Demandes d’étudiants'
  const reservationsTitle = canRequest ? 'Mes réservations' : 'Réservations reçues'
  const tabs = [
    { id: 'transporters', title: isCarrier ? 'Calendrier' : 'Transporteurs', icon: isCarrier ? CalendarDays : Truck },
    { id: 'requests', title: requestsTitle, icon: Package },
    { id: 'reservations', title: reservationsTitle, icon: CalendarDays },
  ] as const
  const currentTab = tabs.find(({ id }) => id === activeTab) ?? tabs[0]
  const cityFilter = selectedCity === 'Toutes' ? '' : selectedCity.trim()
  const createProfile = params.get('profil') === 'creer'

  useEffect(() => {
    if (!USE_MOCKS) return
    function syncProfiles(event: StorageEvent) {
      if (event.storageArea === localStorage && (event.key === demoProfilesKey || event.key === null)) {
        setOwnProfiles(readDemoProfiles())
      }
    }
    window.addEventListener('storage', syncProfiles)
    return () => window.removeEventListener('storage', syncProfiles)
  }, [])

  useEffect(() => {
    if (ownProfile && !hasTransportRole) addTransporterRole()
  }, [ownProfile, hasTransportRole, addTransporterRole])

  useEffect(() => {
    setOfferOpen(false)
    setMoveAction(null)
    setReservationToCancel(null)
    setSelectedTab('transporters')
    setOfferError('')
    if (USE_MOCKS || account === undefined) return
    const request = new AbortController()
    getOwnTransportProfile(request.signal)
      .then((profile) => {
        if (!request.signal.aborted) {
          setOwnProfiles((profiles) => ({ ...profiles, [account]: { profile } }))
        }
      })
      .catch(() => {
        if (!request.signal.aborted) {
          setOwnProfiles((profiles) => ({
            ...profiles,
            [account]: { profile: null, error: 'Impossible de vérifier ton compte transporteur.' },
          }))
        }
      })
    return () => request.abort()
  }, [account, profileRetry])

  useEffect(() => {
    if (!createProfile || !canManageProfile || profileLoading || profileResult?.error) return
    setOfferErrors({})
    setOfferForm(profileForm(ownProfile, name))
    setSelectedTab('transporters')
    setOfferOpen(true)
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.delete('profil')
      return next
    }, { replace: true })
  }, [createProfile, canManageProfile, profileLoading, profileResult?.error, ownProfile, name, setParams])

  useEffect(() => {
    if (account === undefined || !canViewActivity || activeTab === 'transporters') return
    const request = new AbortController()
    setActivityLoading(true)
    setActivityError('')
    getTransportActivity({ email: account, name: name ?? '', profile: ownProfile }, request.signal)
      .then((data) => {
        if (!request.signal.aborted) setActivity({ account, data })
      })
      .catch((error: unknown) => {
        if (!request.signal.aborted) {
          setActivityError(error instanceof Error ? error.message : 'Impossible de charger tes déménagements.')
        }
      })
      .finally(() => {
        if (!request.signal.aborted) setActivityLoading(false)
      })
    return () => request.abort()
  }, [account, activeTab, activityRevision, canViewActivity, name, ownProfile])

  useEffect(() => {
    if (USE_MOCKS || !showTransporterList) return
    const request = new AbortController()
    const filters = new URLSearchParams({
      city: cityFilter,
      vehicle: vehicleFilter.trim(),
      helperIncluded: String(onlyWithHelper),
    })
    setListLoading(true)
    setListError('')
    searchTransportProfiles(filters, request.signal)
      .then((profiles) => {
        if (!request.signal.aborted) setTransporters(profiles)
      })
      .catch(() => {
        if (!request.signal.aborted) {
          setTransporters([])
          setListError('Impossible de charger les profils transporteurs.')
        }
      })
      .finally(() => {
        if (!request.signal.aborted) setListLoading(false)
      })
    return () => request.abort()
  }, [cityFilter, vehicleFilter, onlyWithHelper, listRevision, showTransporterList])

  useEffect(() => {
    if (USE_MOCKS || !showTransporterList) return
    const refresh = () => setListRevision((revision) => revision + 1)
    window.addEventListener('focus', refresh)
    return () => window.removeEventListener('focus', refresh)
  }, [showTransporterList])

  useEffect(() => {
    catalogScroll.current?.scrollTo({ top: 0 })
  }, [cityFilter, vehicleFilter, onlyWithHelper])

  const filteredTransporters = useMemo(() => {
    if (!USE_MOCKS) return transporters
    const city = cityFilter.toLowerCase()
    const vehicle = vehicleFilter.trim().toLowerCase()
    return Object.values(ownProfiles).flatMap(({ profile }) => {
      if (!profile?.active) return []
      const matchesLocation = !city || profile.city.toLowerCase() === city || profile.zones.toLowerCase().includes(city)
      const matchesVehicle = profile.vehicle.toLowerCase().includes(vehicle)
      const matchesHelper = !onlyWithHelper || profile.helperIncluded
      return matchesLocation && matchesVehicle && matchesHelper ? [profile] : []
    })
  }, [transporters, cityFilter, onlyWithHelper, vehicleFilter, ownProfiles])

  const currentActivity = activity?.account === account ? activity?.data : undefined
  const filteredRequests = currentActivity?.requests.filter((request) => (
    request.status === 'OPEN' && matchesCity(request, cityFilter)
  )) ?? []
  const filteredReservations = currentActivity?.reservations.filter((reservation) => matchesCity(reservation, cityFilter)) ?? []

  function retryProfile() {
    if (account === undefined) return
    setOwnProfiles((profiles) => {
      const next = { ...profiles }
      delete next[account]
      return next
    })
    setProfileRetry((retry) => retry + 1)
  }

  function openOffer() {
    if (account === undefined || !canManageProfile || profileLoading) return
    setOfferError('')
    setOfferErrors({})
    setOfferForm(profileForm(ownProfile, name))
    setSelectedTab('transporters')
    setOfferOpen(true)
  }

  function closeOffer() {
    setOfferOpen(false)
    setOfferError('')
    requestAnimationFrame(() => offerTrigger.current?.focus())
  }

  function closeInlineAction() {
    if (!inlineAction) return
    let triggerId: string | undefined
    switch (inlineAction.kind) {
      case 'request':
        triggerId = inlineAction.transporter && `transport-quote-trigger-${inlineAction.transporter.id}`
        break
      case 'editRequest':
        triggerId = `transport-edit-request-trigger-${inlineAction.request.id}`
        break
      case 'quote':
        triggerId = `transport-send-quote-trigger-${inlineAction.request.id}`
        break
    }
    const fallbackId = inlineAction.kind === 'request' ? 'transport-new-request' : 'transport-tab-requests'
    setMoveAction(null)
    requestAnimationFrame(() => {
      const trigger = triggerId ? document.getElementById(triggerId) : null
      const focusTarget = trigger ?? document.getElementById(fallbackId)
      focusTarget?.focus()
    })
  }

  const handleSaveOffer = async (requestConfirmation?: () => void) => {
    const form = { ...offerForm, phone: offerForm.phone.replace(/\s/g, ''),
      capacity: offerForm.capacity.trim().replace(',', '.'), baseRate: offerForm.baseRate.trim().replace(',', '.') }
    const errors = validateOffer(form)
    setOfferErrors(errors)
    setOfferError('')
    if (Object.keys(errors).length || offerBusy || account === undefined || !canManageProfile) return
    if (requestConfirmation) {
      requestConfirmation()
      return
    }

    const input = {
      name: form.name.trim(),
      phone: form.phone,
      city: form.city.trim(),
      zones: form.zones.trim(),
      vehicle: form.vehicle.trim(),
      capacity: Number(form.capacity),
      baseRate: Number(form.baseRate),
      availability: form.availability.trim(),
      helperIncluded: offerForm.helperIncluded,
      description: form.description.trim(),
    }

    setOfferBusy(true)
    try {
      const profile = USE_MOCKS
        ? { ...input, id: ownProfile?.id ?? `t-${Date.now()}`, active: true }
        : await saveTransportProfile(input, Boolean(ownProfile))
      if (USE_MOCKS) {
        setOwnProfiles(saveDemoProfile(account, profile))
      } else {
        setOwnProfiles((profiles) => ({ ...profiles, [account]: { profile } }))
      }
      closeOffer()
      toast(
        !ownProfile ? 'Ton profil transporteur a été publié.'
          : ownProfile.active ? 'Ton profil transporteur a été mis à jour.'
          : 'Ton profil transporteur a été réactivé.',
        'success',
      )
    } catch (error) {
      if (error instanceof ApiError) setOfferErrors(error.fields)
      setOfferError(error instanceof Error ? error.message : 'Impossible d’enregistrer ton profil.')
    } finally {
      setOfferBusy(false)
    }
  }

  async function deactivateOffer() {
    if (!ownProfile || offerBusy || account === undefined) return
    setOfferError('')
    setOfferBusy(true)
    try {
      const profile = { ...ownProfile, active: false }
      if (USE_MOCKS) {
        setOwnProfiles(saveDemoProfile(account, profile))
      } else {
        await deactivateTransportProfile()
        setOwnProfiles((profiles) => ({ ...profiles, [account]: { profile } }))
      }
      closeOffer()
      toast('Ton profil transporteur a été désactivé.', 'success')
    } catch (error) {
      setOfferError(error instanceof Error ? error.message : 'Impossible de désactiver ton profil.')
    } finally {
      setOfferBusy(false)
    }
  }

  async function submitMove({ amount, ...details }: MoveForm) {
    if (!moveAction || account === undefined || moveBusy) return
    const demo = { email: account, name: name ?? '', profile: ownProfile }
    setMoveBusy(true)
    try {
      switch (moveAction.kind) {
        case 'request':
          if (!canRequest) return
          await createTransportRequest({
            ...details,
            budget: amount ? Number(amount) : undefined,
            transporterId: moveAction.transporter?.id,
          }, demo, moveAction.transporter)
          setSelectedTab('requests')
          toast('Ta demande de devis a été envoyée.', 'success')
          break
        case 'editRequest':
          if (!canRequest) return
          await updateTransportRequest(moveAction.request, {
            ...details,
            budget: amount ? Number(amount) : undefined,
          }, demo)
          setSelectedTab('requests')
          toast('Ta demande a été enregistrée.', 'success')
          break
        case 'quote':
          if (!ownProfile?.active) return
          await sendTransportQuote(moveAction.request.id, {
            price: Number(amount),
            notes: details.notes,
            requestRevision: moveAction.request.revision ?? 0,
          }, ownProfile)
          toast('Ton devis a été envoyé.', 'success')
          break
        case 'accept':
          if (!canRequest) return
          if (!details.time) throw new Error('Choisis un créneau libre.')
          await acceptTransportQuote(moveAction.quote.id, details.time, demo)
          setSelectedTab('reservations')
          toast('Ton transport a été réservé.', 'success')
          break
      }
      setActivityRevision((revision) => revision + 1)
      setMoveAction(null)
    } catch (error) {
      setActivityRevision((revision) => revision + 1)
      throw error
    } finally {
      setMoveBusy(false)
    }
  }

  async function handleConfirmDelete() {
    if (!requestToDelete || account === undefined || moveBusy) return
    const demo = { email: account, name: name ?? '', profile: ownProfile }
    setMoveBusy(true)
    try {
      await deleteTransportRequest(requestToDelete.id, demo)
      setActivityRevision((revision) => revision + 1)
      toast('Ta demande a été supprimée.', 'success')
      setRequestToDelete(null)
    } catch (error) {
      toast(error instanceof Error ? error.message : 'Impossible de supprimer cette demande.', 'error')
    } finally {
      setMoveBusy(false)
    }
  }

  async function handleConfirmCancellation() {
    if (!reservationToCancel || account === undefined || moveBusy) return
    const { id } = reservationToCancel
    setMoveBusy(true)
    setReservationCancelError('')
    try {
      await cancelTransportReservation(id, { email: account, name: name ?? '', profile: ownProfile })
      setActivity((current) => current?.account === account ? {
        ...current,
        data: {
          ...current.data,
          reservations: current.data.reservations.map((reservation) => (
            reservation.id === id ? { ...reservation, status: 'CANCELLED' } : reservation
          )),
        },
      } : current)
      setActivityRevision((revision) => revision + 1)
      setReservationToCancel(null)
      toast('Réservation annulée.', 'success')
    } catch (error) {
      setReservationCancelError(error instanceof ApiError && error.status === 404
        ? 'Cette réservation est introuvable.'
        : 'Impossible d’annuler la réservation. Réessaie.')
    } finally {
      setMoveBusy(false)
    }
  }

  const cities = ['Toutes', 'Tunis', 'La Marsa', 'Ariana', 'Sousse', 'Monastir', 'Sfax']

  const transporterFilters = activeTab === 'transporters'
  const visibleCount = transporterFilters ? filteredTransporters.length
    : activeTab === 'requests' ? filteredRequests.length : filteredReservations.length
  const resultLabel = transporterFilters ? 'profils' : activeTab === 'requests' ? 'demandes' : 'réservations'
  const activeCount = (cityFilter ? 1 : 0)
    + (transporterFilters && onlyWithHelper ? 1 : 0)
    + (transporterFilters && vehicleFilter.trim() ? 1 : 0)

  return (
    <>
      <section className="shrink-0 border-b border-ink/[0.07] bg-cream max-sm:hidden [@media(max-height:560px)]:hidden">
        <div className="mx-auto w-full max-w-[94rem] px-5 py-3 sm:px-8 sm:py-4">
          <p className="eyebrow mb-2">Transport · déménagement</p>
          <h1 className="display text-[clamp(1.6rem,3vw,2.75rem)]">
            Ton déménagement, <span className="font-serif italic text-clay-deep">au juste prix.</span>
          </h1>
        </div>
      </section>

      <section
        data-fill-public-viewport
        className="mx-auto flex min-h-0 w-full max-w-[94rem] flex-1 flex-col px-5 py-3 sm:px-8 sm:py-4 [@media(max-height:500px)]:py-2"
      >
        <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)] grid-rows-[auto_auto_minmax(0,1fr)] lg:grid-cols-[14rem_minmax(0,1fr)] lg:grid-rows-[auto_minmax(0,1fr)] lg:gap-x-6 lg:gap-y-3">
          <div className={cn(
            'col-start-1 row-start-1 mb-2.5 flex flex-wrap items-center justify-between gap-2.5 lg:mb-0',
            inlineAction ? 'w-full max-w-4xl justify-self-center lg:col-span-2'
              : (showCalendar || (isCarrier && showOfferEditor)) ? 'lg:col-span-2' : 'lg:col-start-2',
          )}>
            <div
              role="group"
              aria-label="Vues du déménagement"
              className={cn(
                'inline-flex max-w-full flex-wrap items-center gap-1 rounded-2xl border border-ink/10 bg-white p-1 shadow-xs sm:rounded-full',
                (showOfferEditor || inlineAction) && 'max-sm:[@media(max-height:500px)]:hidden',
              )}
            >
              {tabs.filter(({ id }) => id === 'transporters' || canViewActivity).map(({ id, title, icon: Icon }) => {
                const selected = id === activeTab && !showOfferEditor && !inlineAction
                return (
                  <button
                    key={id}
                    id={`transport-tab-${id}`}
                    type="button"
                    onClick={() => {
                      setOfferOpen(false)
                      setOfferError('')
                      setMoveAction(null)
                      setSelectedTab(id)
                    }}
                    disabled={offerBusy || moveBusy}
                    aria-pressed={selected}
                    className={cn(
                      'flex items-center gap-1.5 rounded-full px-2 py-1.5 text-[12px] font-semibold transition sm:px-3',
                      selected ? 'bg-ink text-cream shadow-sm' : 'text-ink-soft hover:text-ink',
                    )}
                  >
                    <Icon aria-hidden="true" className="hidden size-3.5 sm:block" />
                    {title}
                  </button>
                )
              })}
            </div>

            <div className="flex flex-wrap items-center gap-2">
              {!showCalendar && !showOfferEditor && !inlineAction && (
                <button
                  type="button"
                  aria-expanded={filtersOpen}
                  aria-controls="transport-filters"
                  onClick={() => setFiltersOpen((open) => !open)}
                  className={cn(
                    'inline-flex items-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-semibold lg:hidden',
                    filtersOpen ? 'border-ink bg-ink text-cream' : 'border-ink/10 bg-white text-ink',
                  )}
                >
                  <SlidersHorizontal className="size-3.5" />
                  Filtres {activeCount > 0 && <span>({activeCount})</span>}
                </button>
              )}
              {canManageProfile && !profileResult?.error && !inlineAction && (
                <button
                  type="button"
                  ref={offerTrigger}
                  onClick={showOfferEditor ? closeOffer : openOffer}
                  disabled={offerBusy || profileLoading}
                  aria-expanded={showOfferEditor}
                  aria-controls={showOfferEditor ? 'transport-profile-editor' : undefined}
                  className={cn(
                    'inline-flex items-center gap-1.5 rounded-xl border px-3.5 py-2 text-[12.5px] font-semibold shadow-sm transition',
                    showOfferEditor
                      ? 'border-ink bg-ink text-cream'
                      : 'border-ink/10 bg-white text-ink hover:border-ink/25 hover:bg-cream',
                  )}
                >
                  <Truck className={cn('size-3.5', !showOfferEditor && 'text-clay-deep')} />
                  <span>{showOfferEditor ? (isCarrier ? 'Retour au calendrier' : 'Retour aux transporteurs')
                    : profileLoading ? 'Chargement du profil…'
                    : ownProfile ? 'Gérer mon profil transporteur' : 'Créer mon compte transporteur'}</span>
                </button>
              )}

              {canRequest && activeTab !== 'reservations' && !inlineAction && (
                <button
                  id="transport-new-request"
                  type="button"
                  onClick={() => setMoveAction({ kind: 'request' })}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-clay px-3.5 py-2 text-[12.5px] font-semibold text-white shadow-sm transition hover:bg-clay-deep"
                >
                  <Plus className="size-3.5" />
                  <span>Publier une demande</span>
                </button>
              )}
            </div>
          </div>

          <aside
            id="transport-filters"
            aria-label="Filtres de déménagement"
            className={cn(
              'col-start-1 row-start-2 min-h-0 overflow-y-auto overscroll-contain',
              !showCalendar && !(isCarrier && showOfferEditor) && !inlineAction && 'lg:block',
              filtersOpen && !showCalendar && !showOfferEditor && !inlineAction
                ? 'mb-2.5 max-h-[min(34dvh,14rem)] lg:mb-0 lg:max-h-none' : 'hidden',
            )}
          >
            <div className="rounded-[1.6rem] border border-ink/[0.06] bg-white p-4 lg:p-5">
              <div className="mb-5 flex items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <p className="text-[13px] font-semibold">Filtres</p>
                  {activeCount > 0 && (
                    <span className="rounded-full bg-clay-soft px-2 py-0.5 text-[10px] font-semibold text-clay-deep">
                      {activeCount}
                    </span>
                  )}
                </div>
                <span className="text-[11.5px] font-medium text-ink-soft">
                  <strong className="text-ink">{visibleCount}</strong> {resultLabel}
                </span>
              </div>

              <div className="space-y-2">
                <label htmlFor="transport-city-filter" className="field-label">
                  Ville / Zone
                </label>
                <input
                  id="transport-city-filter"
                  className="field"
                  value={selectedCity === 'Toutes' ? '' : selectedCity}
                  onChange={(event) => setSelectedCity(event.target.value || 'Toutes')}
                  placeholder="Toutes les villes"
                  list="transport-filter-cities"
                />
                <datalist id="transport-filter-cities">
                  {cities.filter((city) => city !== 'Toutes').map((city) => <option value={city} key={city} />)}
                </datalist>
              </div>

              {transporterFilters && (
                <div className="mt-4 space-y-2 border-t border-ink/[0.06] pt-4">
                  <label htmlFor="transport-vehicle-filter" className="field-label">Véhicule</label>
                  <input
                    id="transport-vehicle-filter"
                    className="field"
                    value={vehicleFilter}
                    onChange={(event) => setVehicleFilter(event.target.value)}
                    placeholder="Ex. Fourgonnette"
                  />
                  <label className="flex cursor-pointer items-center gap-2 pt-1 text-[12.5px] text-ink-soft transition hover:text-ink">
                    <input
                      type="checkbox"
                      checked={onlyWithHelper}
                      onChange={(e) => setOnlyWithHelper(e.target.checked)}
                      className="size-4 rounded border-ink/20 accent-[#d07a3b]"
                    />
                    Aide au portage incluse
                  </label>
                </div>
              )}

              {activeCount > 0 && (
                <button
                  type="button"
                  onClick={() => {
                    setSelectedCity('Toutes')
                    if (transporterFilters) {
                      setOnlyWithHelper(false)
                      setVehicleFilter('')
                    }
                  }}
                  className="mt-6 flex w-full items-center justify-center gap-1.5 rounded-xl border border-ink/10 py-2.5 text-[12px] font-semibold text-ink-soft transition hover:border-ink/25 hover:text-ink"
                >
                  <X className="size-3.5" />
                  Réinitialiser les filtres
                </button>
              )}
            </div>
          </aside>

          <div className={cn(
            'col-start-1 row-start-3 flex min-h-0 min-w-0 flex-col lg:row-start-2',
            inlineAction ? 'w-full max-w-4xl justify-self-center lg:col-span-2'
              : (showCalendar || (isCarrier && showOfferEditor)) ? 'lg:col-span-2' : 'lg:col-start-2',
          )}>
            {inlineAction ? (
              <TransportMoveDialog
                action={inlineAction}
                cities={cities.filter((city) => city !== 'Toutes')}
                onClose={closeInlineAction}
                onSubmit={submitMove}
              />
            ) : showOfferEditor ? (
              <TransportProfileEditor
                form={offerForm}
                errors={offerErrors}
                error={offerError}
                status={ownProfile ? (ownProfile.active ? 'active' : 'inactive') : 'new'}
                busy={offerBusy}
                cities={cities.filter((city) => city !== 'Toutes')}
                onChange={(changes) => setOfferForm((form) => ({ ...form, ...changes }))}
                onSave={handleSaveOffer}
                onCancel={closeOffer}
                onDeactivate={deactivateOffer}
              />
            ) : (
              <TransportPanel
                id="transport-catalog"
                title={currentTab.title}
                icon={currentTab.icon}
                illustration={!showCalendar}
              >
                <TransportPanelBody key={activeTab} label={currentTab.title} bodyRef={catalogScroll}>
                  {showCalendar ? (
                    profileLoading ? <p role="status" className="text-sm text-ink-soft">Chargement du profil…</p>
                      : profileResult?.error ? (
                        <div className="space-y-2">
                          <p role="alert" className="text-sm text-red-700">{profileResult.error}</p>
                          <button type="button" className="btn-ghost btn-sm" onClick={retryProfile}>Réessayer</button>
                        </div>
                      ) : <TransportCalendar profile={ownProfile} revision={activityRevision} onCreateProfile={openOffer} />
                  ) : showTransporterList ? (
                    <>
                      {listLoading && <p role="status" className="text-sm text-ink-soft">Chargement des profils…</p>}
                      {listError && (
                        <div className="space-y-2">
                          <p role="alert" className="text-sm text-red-700">{listError}</p>
                          <button type="button" className="btn-ghost btn-sm" onClick={() => setListRevision((revision) => revision + 1)}>
                            Réessayer
                          </button>
                        </div>
                      )}
                      {profileResult?.error && (
                        <div className="space-y-2">
                          <p role="alert" className="text-sm text-red-700">{profileResult.error}</p>
                          <button type="button" className="btn-ghost btn-sm" onClick={retryProfile}>Réessayer</button>
                        </div>
                      )}
                      {offerError && <p role="alert" className="text-sm text-red-700">{offerError}</p>}
                      {!listLoading && !listError && filteredTransporters.length === 0 && (
                        <div className="rounded-[1.6rem] border border-ink/[0.07] bg-white p-8 text-center">
                          <Truck className="mx-auto size-6 text-clay-deep" />
                          <p className="mt-3 text-sm font-semibold text-ink">
                            {activeCount > 0 ? 'Aucun transporteur ne correspond à la recherche' : 'Aucun transporteur disponible pour le moment'}
                          </p>
                          <p className="mt-1 text-xs text-ink-soft">
                            {activeCount > 0
                              ? 'Essaie d’élargir la ville ou le véhicule.'
                              : 'Les transporteurs inscrits apparaîtront ici dès qu’ils publieront leur profil.'}
                          </p>
                        </div>
                      )}
                      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
                        {filteredTransporters.map((transporter) => (
                          <article
                            key={transporter.id}
                            className="flex flex-col justify-between rounded-[1.6rem] border border-ink/[0.07] bg-white p-5 transition-all duration-300 hover:-translate-y-1 hover:shadow-lift"
                          >
                            <div>
                              {/* Driver info without image: uses clean icon badge */}
                              <div className="flex items-start gap-3.5">
                                <div className="grid size-12 shrink-0 place-items-center rounded-2xl bg-cream-deep text-ink">
                                  <Truck className="size-5 text-clay-deep" />
                                </div>
                                <div className="min-w-0 flex-1">
                                  <h3 className="truncate text-[15px] font-semibold">{transporter.name}</h3>
                                  <p className="mt-0.5 flex items-center gap-1 text-[11px] text-ink-soft">
                                    <MapPin className="size-3 text-clay" />
                                    {transporter.city} · {transporter.zones}
                                  </p>
                                </div>
                              </div>

                              {/* Vehicle specs */}
                              <div className="mt-4 rounded-xl bg-cream/70 p-3 text-[11.5px]">
                                <div className="flex items-center justify-between text-ink-soft">
                                  <span>Véhicule :</span>
                                  <span className="font-semibold text-ink">{transporter.vehicle}</span>
                                </div>
                                <div className="mt-1 flex items-center justify-between text-ink-soft">
                                  <span>Volume utile :</span>
                                  <span className="font-semibold text-ink">{transporter.capacity} m³</span>
                                </div>
                              </div>

                              {transporter.description && <p className="mt-3 line-clamp-2 text-[12px] leading-relaxed text-ink-soft">
                                « {transporter.description} »
                              </p>}

                              {transporter.helperIncluded && (
                                <div className="mt-3 flex items-center gap-1.5 text-[11px] font-medium text-sage">
                                  <Check className="size-3.5 shrink-0" />
                                  <span>Aide au portage et manutention incluse</span>
                                </div>
                              )}
                            </div>

                            {/* Bottom CTA & Price */}
                            <div className="mt-5 border-t border-ink/[0.06] pt-3.5">
                              <div className="mb-3 flex items-baseline justify-between">
                                <span className="text-[11px] text-ink-soft">À partir de</span>
                                <span className="text-[18px] font-semibold text-clay-deep">
                                  {TND(transporter.baseRate)}
                                  <span className="text-[10px] font-normal text-ink-soft"> / trajet</span>
                                </span>
                              </div>

                              {canRequest && (
                                <div className="flex flex-wrap gap-2">
                                  <TransportContactLink kind="transporter" id={transporter.id} name={transporter.name} className="flex-1 rounded-xl" />
                                  <button
                                    id={`transport-quote-trigger-${transporter.id}`}
                                    type="button"
                                    onClick={() => setMoveAction({ kind: 'request', transporter })}
                                    className="btn-ink btn-sm flex-1 rounded-xl"
                                  >
                                    <FileText className="size-3.5" aria-hidden="true" />
                                    Réserver
                                  </button>
                                </div>
                              )}
                            </div>
                          </article>
                        ))}
                      </div>
                    </>
                  ) : (
                    <>
                      {activityLoading && <p role="status" className="text-sm text-ink-soft">Chargement…</p>}
                      {activityError && (
                        <div className="space-y-2">
                          <p role="alert" className="text-sm text-red-700">{activityError}</p>
                          <button type="button" className="btn-ghost btn-sm" onClick={() => setActivityRevision((revision) => revision + 1)}>
                            Réessayer
                          </button>
                        </div>
                      )}
                      {!activityLoading && !activityError && visibleCount === 0 && (
                        <p className="text-sm text-ink-soft">
                          {activeTab === 'requests'
                            ? cityFilter ? 'Aucune demande pour cette recherche.' : 'Aucune demande pour le moment.'
                            : 'Aucune réservation pour cette recherche.'}
                        </p>
                      )}
                      {activeTab === 'requests' ? (
                        <TransportRequestCards
                          requests={filteredRequests}
                          quotes={currentActivity?.quotes ?? []}
                          canSendQuote={ownProfile?.active === true}
                          canReserve={canRequest}
                          canContactStudent={Boolean(ownProfile)}
                          onQuote={(request) => setMoveAction({ kind: 'quote', request })}
                          onReserve={(quote, request) => setMoveAction({ kind: 'accept', quote, request })}
                          onEdit={(request) => setMoveAction({
                            kind: 'editRequest',
                            request,
                            hasPendingQuotes: currentActivity?.quotes.some((quote) => quote.requestId === request.id && quote.status === 'PENDING'),
                          })}
                          onDelete={(request) => setRequestToDelete(request)}
                        />
                      ) : (
                        <TransportReservationCards
                          reservations={filteredReservations}
                          onCancel={(reservation) => {
                            setReservationCancelError('')
                            setReservationToCancel(reservation)
                          }}
                        />
                      )}
                    </>
                  )}
                </TransportPanelBody>
              </TransportPanel>
            )}
          </div>
        </div>
      </section>

      {moveAction?.kind === 'accept' && (
        <TransportMoveDialog action={moveAction} onClose={() => setMoveAction(null)} onSubmit={submitMove} />
      )}

      <TransportDeleteDialog
        request={requestToDelete}
        busy={moveBusy}
        onClose={() => setRequestToDelete(null)}
        onConfirm={handleConfirmDelete}
      />
      <TransportCancelReservationDialog
        reservation={reservationToCancel}
        busy={moveBusy}
        error={reservationCancelError}
        onClose={() => setReservationToCancel(null)}
        onConfirm={handleConfirmCancellation}
      />
    </>
  )
}
