import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import {
  BarChart3,
  CalendarDays,
  Check,
  FileText,
  MapPin,
  Package,
  Plus,
  SlidersHorizontal,
  Truck,
} from 'lucide-react'
import { TransportContactLink, TransportRequestCards, TransportReservationCards } from '@/components/TransportActivityCards'
import { TransportCalendar } from '@/components/TransportCalendar'
import { TransportDashboard } from '@/components/TransportDashboard'
import { TransportCancelReservationDialog } from '@/components/TransportCancelReservationDialog'
import { TransportDeleteDialog } from '@/components/TransportDeleteDialog'
import { TransportFilters } from '@/components/TransportFilters'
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
import { useToast } from '@/lib/toast'
import {
  countActiveTransportFilters,
  defaultTransportFilters,
  filterTransportProfiles,
  filterTransportRequests,
  filterTransportReservations,
  sortProfiles,
  type TransportFilterTab,
  type TransportFilterState,
} from '@/lib/transportFilters'
import { TRANSPORT_PAYMENT_PATH, type TransportPaymentDraft } from '@/lib/transportPayments'
import {
  cancelTransportReservation,
  createTransportRequest,
  deleteTransportRequest,
  demoProfilesKey,
  formatTransportDate,
  formatTransportPrice,
  getAvailableTransportSlots,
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
    city: '',
    zones: '',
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

type CatalogTab = 'transporters' | 'calendar' | 'dashboard' | 'requests' | 'reservations'

export function Transport() {
  const { session, addTransporterRole, authEnabled } = useAuth()
  const { toast } = useToast()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()

  const [transporters, setTransporters] = useState<TransportProfile[]>([])
  const [activity, setActivity] = useState<{ account: string; data: TransportActivity } | null>(null)
  const [activityRevision, setActivityRevision] = useState(0)
  const [activityError, setActivityError] = useState('')
  const [activityLoading, setActivityLoading] = useState(false)
  const [filters, setFilters] = useState<TransportFilterState>(defaultTransportFilters)
  const [availableOnDate, setAvailableOnDate] = useState<Set<string> | null>(null)
  const [slotCheckLoading, setSlotCheckLoading] = useState(false)
  const [filtersOpen, setFiltersOpen] = useState(false)
  const updateFilters = (changes: Partial<TransportFilterState>) => setFilters((current) => ({ ...current, ...changes }))
  const resetFilters = () => setFilters(defaultTransportFilters)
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
  const ownProfileId = ownProfile?.id
  const profileLoading = !USE_MOCKS && account !== undefined && !profileResult
  const hasTransportRole = Boolean(session?.roles.includes('transporter'))
  const isCarrier = hasTransportRole || Boolean(ownProfile)
  const canManageProfile = isCarrier || Boolean(session?.roles.includes('owner'))
  const hasStudentRole = Boolean(session?.roles.some((role) => role === 'student' || role === 'user'))
  const canRequest = hasStudentRole && !session?.roles.includes('admin')
    && !canManageProfile && !profileLoading && !profileResult?.error
  const canBook = account !== undefined
  const canContact = !USE_MOCKS && authEnabled && !profileLoading
  const requestedTab = params.get('tab')
  const linkedRequest = requestedTab === 'requests' ? params.get('request') : null
  const linkedReservation = requestedTab === 'reservations' ? params.get('reservation') : null
  const linkedTarget = linkedRequest ?? linkedReservation
  const canViewRequests = Boolean(canRequest || ownProfile || (canBook && linkedRequest))
  const profileTab = isCarrier ? 'calendar' : 'transporters'
  const activeTab = canBook ? (
    requestedTab === 'transporters' || requestedTab === 'reservations' || ((requestedTab === 'calendar' || requestedTab === 'dashboard') && isCarrier)
    || (requestedTab === 'requests' && canViewRequests) ? requestedTab : profileTab
  ) : 'transporters'
  const showOfferEditor = offerOpen && canManageProfile && activeTab === profileTab
  const showRequestForm = canRequest && (moveAction?.kind === 'request' || moveAction?.kind === 'editRequest')
  const showQuoteForm = ownProfile?.active && moveAction?.kind === 'quote'
  const showBookingForm = canBook && moveAction?.kind === 'book'
  const inlineAction = showRequestForm || showQuoteForm || showBookingForm ? moveAction : null
  const showCalendar = activeTab === 'calendar' && !showOfferEditor && !inlineAction
  const showDashboard = activeTab === 'dashboard' && !showOfferEditor && !inlineAction
  const isWideView = showCalendar || showDashboard
  const showTransporterList = activeTab === 'transporters' && !showOfferEditor && !inlineAction
  const catalogLoading = listLoading || profileLoading
  const catalogProfileError = canManageProfile ? profileResult?.error : undefined
  const requestsTitle = canRequest || !ownProfile ? 'Mes demandes' : 'Demandes d’étudiants'
  const tabs = [
    { id: 'calendar', title: 'Calendrier', icon: CalendarDays },
    { id: 'dashboard', title: 'Statistiques', icon: BarChart3 },
    { id: 'transporters', title: 'Transporteurs', icon: Truck },
    { id: 'requests', title: requestsTitle, icon: Package },
    { id: 'reservations', title: isCarrier ? 'Réservations' : 'Mes réservations', icon: CalendarDays },
  ] as const
  const visibleTabs = tabs.filter(({ id }) => id === 'transporters'
    || ((id === 'calendar' || id === 'dashboard') && isCarrier) || (id === 'requests' && canViewRequests) || (id === 'reservations' && canBook))
  const currentTab = tabs.find(({ id }) => id === activeTab) ?? tabs[1]
  const cityFilter = filters.city.trim() === 'Toutes' ? '' : filters.city.trim()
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
    setOfferOpen(true)
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.delete('profil')
      next.delete('request')
      next.delete('reservation')
      next.set('tab', profileTab)
      return next
    }, { replace: true })
  }, [createProfile, canManageProfile, profileLoading, profileResult?.error, ownProfile, name, profileTab, setParams])

  useEffect(() => {
    if (account === undefined || (activeTab !== 'requests' && activeTab !== 'reservations' && activeTab !== 'dashboard')) return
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
  }, [account, activeTab, activityRevision, linkedTarget, name, ownProfile])

  useEffect(() => {
    if (!linkedTarget) return
    setMoveAction(null)
    setOfferOpen(false)
  }, [linkedTarget])

  useEffect(() => {
    if (USE_MOCKS || !showTransporterList) return
    const request = new AbortController()
    const query = new URLSearchParams({
      city: cityFilter,
      vehicle: filters.vehicle.trim(),
      helperIncluded: String(filters.onlyWithHelper),
      maxRate: String(filters.maxBudget),
      minCapacity: String(filters.minCapacity),
    })
    setListLoading(true)
    setListError('')
    searchTransportProfiles(query, request.signal)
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
  }, [cityFilter, filters.vehicle, filters.onlyWithHelper, filters.maxBudget, filters.minCapacity, listRevision, showTransporterList])

  useEffect(() => {
    if (USE_MOCKS || !showTransporterList) return
    const refresh = () => setListRevision((revision) => revision + 1)
    window.addEventListener('focus', refresh)
    return () => window.removeEventListener('focus', refresh)
  }, [showTransporterList])

  useEffect(() => {
    catalogScroll.current?.scrollTo({ top: 0 })
  }, [filters.city, filters.date, filters.maxBudget, filters.minCapacity, filters.vehicle, filters.onlyWithHelper])

  const candidateTransporters = useMemo(() => {
    if (profileLoading || catalogProfileError) return []
    const source = USE_MOCKS
      ? Object.values(ownProfiles).flatMap(({ profile }) => profile?.active ? [profile] : [])
      : transporters
    return filterTransportProfiles(source.filter(({ id }) => id !== ownProfileId), filters, null, 'recommended')
  }, [transporters, filters, ownProfiles, ownProfileId, profileLoading, catalogProfileError])

  const candidateIdsKey = candidateTransporters.map(({ id }) => id).join(',')
  useEffect(() => {
    setAvailableOnDate(null)
    if (!filters.date || !showTransporterList || !candidateIdsKey) {
      setSlotCheckLoading(false)
      return
    }
    const ids = candidateIdsKey.split(',')
    const controller = new AbortController()
    let cancelled = false
    setSlotCheckLoading(true)
    Promise.all(ids.map(async (id) => {
      try {
        const slots = await getAvailableTransportSlots(id, filters.date, filters.date, controller.signal)
        return slots.length > 0 ? id : null
      } catch {
        return null
      }
    })).then((results) => {
      if (!cancelled) setAvailableOnDate(new Set(results.filter((id): id is string => id !== null)))
    }).finally(() => {
      if (!cancelled) setSlotCheckLoading(false)
    })
    return () => {
      cancelled = true
      controller.abort()
    }
  }, [filters.date, showTransporterList, candidateIdsKey, listRevision])

  const filteredTransporters = useMemo(() => {
    const sorted = sortProfiles(candidateTransporters, filters.sort)
    if (filters.date && filters.onlyAvailableOnDate && availableOnDate && !slotCheckLoading) {
      return sorted.filter(({ id }) => availableOnDate.has(id))
    }
    if (!filters.date || !availableOnDate || slotCheckLoading) return sorted
    return [...sorted.filter(({ id }) => availableOnDate.has(id)), ...sorted.filter(({ id }) => !availableOnDate.has(id))]
  }, [candidateTransporters, filters.date, filters.onlyAvailableOnDate, filters.sort, availableOnDate, slotCheckLoading])

  const currentActivity = activity?.account === account ? activity?.data : undefined
  const filteredRequests = useMemo(() => {
    const list = currentActivity?.requests ?? []
    const filtered = filterTransportRequests(list.filter((request) => request.status === 'OPEN'), filters)
    return linkedRequest ? [...filtered, ...list.filter((request) => request.id === linkedRequest)] : filtered
  }, [currentActivity, filters, linkedRequest])
  const filteredReservations = useMemo(() => {
    const list = currentActivity?.reservations ?? []
    const filtered = filterTransportReservations(list, filters)
    return linkedReservation ? [...filtered, ...list.filter((reservation) => reservation.id === linkedReservation)] : filtered
  }, [currentActivity, filters, linkedReservation])
  const linkedCardId = linkedRequest && filteredRequests.some(({ id }) => id === linkedRequest)
    ? `transport-request-${linkedRequest}`
    : linkedReservation && filteredReservations.some(({ id }) => id === linkedReservation)
      ? `transport-reservation-${linkedReservation}` : null

  useEffect(() => {
    if (!linkedCardId) return
    const frame = requestAnimationFrame(() => {
      const card = document.getElementById(linkedCardId)
      card?.focus({ preventScroll: true })
      card?.scrollIntoView({ block: 'nearest' })
    })
    return () => cancelAnimationFrame(frame)
  }, [linkedCardId])

  function selectCatalogTab(tab: CatalogTab, target?: { reservationId?: string }) {
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.set('tab', tab)
      next.delete('request')
      if (target?.reservationId) next.set('reservation', target.reservationId)
      else next.delete('reservation')
      return next
    }, { replace: true })
  }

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
    selectCatalogTab(profileTab)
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
      case 'book':
        triggerId = `transport-book-trigger-${inlineAction.transporter.id}`
        break
      case 'editRequest':
        triggerId = `transport-edit-request-trigger-${inlineAction.request.id}`
        break
      case 'quote':
        triggerId = `transport-send-quote-trigger-${inlineAction.request.id}`
        break
    }
    const fallbackId = inlineAction.kind === 'request' ? 'transport-new-request'
      : inlineAction.kind === 'book' ? 'transport-tab-transporters' : 'transport-tab-requests'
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

  function openPayment(draft: TransportPaymentDraft) {
    setMoveAction(null)
    navigate(TRANSPORT_PAYMENT_PATH, { state: { draft } })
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
          selectCatalogTab('requests')
          toast('Ta demande de devis a été envoyée.', 'success')
          break
        case 'book':
          if (!canBook) return
          if (!details.time) throw new Error('Choisis un créneau libre.')
          openPayment({
            booking: { ...details, transporterId: moveAction.transporter.id, time: details.time },
            transporterName: moveAction.transporter.name,
            amount: moveAction.transporter.baseRate,
          })
          return
        case 'editRequest':
          if (!canRequest) return
          await updateTransportRequest(moveAction.request, {
            ...details,
            budget: amount ? Number(amount) : undefined,
          }, demo)
          selectCatalogTab('requests')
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
          openPayment({
            booking: {
              offerId: moveAction.quote.id,
              fromCity: moveAction.request.fromCity,
              toCity: moveAction.request.toCity,
              date: moveAction.request.date,
              time: details.time,
              googleMapsUrl: details.googleMapsUrl,
              furniturePhotos: details.furniturePhotos,
            },
            transporterName: moveAction.quote.transporterName,
            amount: moveAction.quote.price,
          })
          return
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
      setReservationCancelError(error instanceof Error ? error.message : 'Impossible d’annuler la réservation. Réessaie.')
    } finally {
      setMoveBusy(false)
    }
  }

  const cities = useMemo(() => [
    'Toutes',
    ...new Set(['Tunis', 'La Marsa', 'Ariana', 'Sousse', 'Monastir', 'Sfax', ...transporters.map(({ city }) => city)]),
  ], [transporters])
  const vehicles = useMemo(() => [...new Set(transporters.map(({ vehicle }) => vehicle))], [transporters])

  const transporterFilters = activeTab === 'transporters'
  const filterTab: TransportFilterTab = transporterFilters ? 'transporters'
    : activeTab === 'requests' ? 'requests' : 'reservations'
  const visibleCount = transporterFilters ? filteredTransporters.length
    : activeTab === 'requests' ? filteredRequests.length : filteredReservations.length
  const resultLabel = transporterFilters ? 'profils' : activeTab === 'requests' ? 'demandes' : 'réservations'
  const activeCount = countActiveTransportFilters(filters, filterTab)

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
        className="mx-auto flex min-h-0 w-full max-w-[94rem] flex-1 flex-col px-5 py-3 sm:px-8 sm:py-4 [@media(max-height:500px)]:py-2"
      >
        <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)] grid-rows-[auto_auto_minmax(0,1fr)] lg:grid-cols-[18rem_minmax(0,1fr)] lg:grid-rows-[auto_minmax(0,1fr)] lg:gap-x-6 lg:gap-y-3">
          <div className={cn(
            'col-start-1 row-start-1 mb-2.5 flex flex-wrap items-center justify-between gap-2.5 lg:mb-0',
            inlineAction ? 'w-full max-w-4xl justify-self-center lg:col-span-2'
              : (isWideView || (isCarrier && showOfferEditor)) ? 'lg:col-span-2' : 'lg:col-start-2',
          )}>
            <div
              role="group"
              aria-label="Vues du déménagement"
              className={cn(
                'inline-flex max-w-full flex-wrap items-center gap-1 rounded-2xl border border-ink/10 bg-white p-1 shadow-xs sm:rounded-full',
                (showOfferEditor || inlineAction) && 'max-sm:[@media(max-height:500px)]:hidden',
              )}
            >
              {visibleTabs.map(({ id, title, icon: Icon }) => {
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
                      selectCatalogTab(id)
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
              {!isWideView && !showOfferEditor && !inlineAction && (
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
              '[scrollbar-width:thin] [scrollbar-color:rgba(34,33,31,0.25)_transparent]',
              'sticky top-[5.5rem] z-30 max-h-[min(60dvh,26rem)]',
              'lg:top-[6rem] lg:self-start lg:max-h-[calc(100dvh-7rem)]',
              !isWideView && !(isCarrier && showOfferEditor) && !inlineAction && 'lg:block',
              filtersOpen && !isWideView && !showOfferEditor && !inlineAction
                ? 'mb-2.5 max-h-[min(60dvh,26rem)] lg:mb-0' : 'hidden',
            )}
          >
            <TransportFilters
              tab={filterTab}
              value={filters}
              onChange={updateFilters}
              onReset={resetFilters}
              resultCount={visibleCount}
              resultLabel={resultLabel}
              cities={cities}
              vehicles={vehicles}
              slotCheckLoading={slotCheckLoading}
              slotsAvailableCount={filters.date && transporterFilters ? availableOnDate?.size ?? 0 : null}
            />
          </aside>

          <div className={cn(
            'col-start-1 row-start-3 flex min-h-0 min-w-0 flex-col lg:row-start-2',
            inlineAction ? 'w-full max-w-4xl justify-self-center lg:col-span-2'
              : (isWideView || (isCarrier && showOfferEditor)) ? 'lg:col-span-2' : 'lg:col-start-2',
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
                description={showDashboard ? 'Vue d’ensemble de tes réservations, revenus et devis.' : undefined}
                illustration={!isWideView}
              >
                <TransportPanelBody key={activeTab} label={currentTab.title} bodyRef={catalogScroll} compact={isWideView}>
                  {showDashboard ? (
                    profileLoading ? <p role="status" className="text-sm text-ink-soft">Chargement du profil…</p>
                      : profileResult?.error ? (
                        <div className="space-y-2">
                          <p role="alert" className="text-sm text-red-700">{profileResult.error}</p>
                          <button type="button" className="btn-ghost btn-sm" onClick={retryProfile}>Réessayer</button>
                        </div>
                      ) : (
                        <TransportDashboard
                          profile={ownProfile}
                          activity={currentActivity}
                          loading={activityLoading}
                          error={activityError}
                          revision={activityRevision}
                          onRetry={() => setActivityRevision((revision) => revision + 1)}
                          onCreateProfile={openOffer}
                          onOpenTab={(tab, target) => selectCatalogTab(tab, target)}
                        />
                      )
                  ) : showCalendar ? (
                    profileLoading ? <p role="status" className="text-sm text-ink-soft">Chargement du profil…</p>
                      : profileResult?.error ? (
                        <div className="space-y-2">
                          <p role="alert" className="text-sm text-red-700">{profileResult.error}</p>
                          <button type="button" className="btn-ghost btn-sm" onClick={retryProfile}>Réessayer</button>
                        </div>
                      ) : <TransportCalendar profile={ownProfile} revision={activityRevision} onCreateProfile={openOffer} />
                  ) : showTransporterList ? (
                    <>
                      {catalogLoading && <p role="status" className="text-sm text-ink-soft">Chargement des profils…</p>}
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
                      {!catalogLoading && !listError && !catalogProfileError && filteredTransporters.length === 0 && (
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

                              {filters.date && availableOnDate && !slotCheckLoading && (
                                <p className={cn(
                                  'mt-2.5 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10.5px] font-semibold',
                                  availableOnDate.has(transporter.id)
                                    ? 'bg-sage/15 text-sage'
                                    : 'bg-ink/[0.05] text-ink-soft',
                                )}>
                                  {availableOnDate.has(transporter.id)
                                    ? `Disponible le ${formatTransportDate(filters.date)}`
                                    : `Aucun créneau le ${formatTransportDate(filters.date)}`}
                                </p>
                              )}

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
                                <span className="text-[11px] text-ink-soft">Tarif de réservation</span>
                                <span className="text-[18px] font-semibold text-clay-deep">
                                  {formatTransportPrice(transporter.baseRate)}
                                  <span className="text-[10px] font-normal text-ink-soft"> / trajet</span>
                                </span>
                              </div>

                              {(canBook || canContact) && (
                                <div className="flex flex-wrap gap-2">
                                  {canBook && (
                                    <button
                                      id={`transport-book-trigger-${transporter.id}`}
                                      type="button"
                                      onClick={() => setMoveAction({ kind: 'book', transporter })}
                                      className="btn-ink btn-sm grow rounded-xl"
                                    >
                                      <CalendarDays className="size-3.5" aria-hidden="true" />
                                      Réserver
                                    </button>
                                  )}
                                  {canContact && (
                                    <TransportContactLink kind="transporter" id={transporter.id} name={transporter.name} className="grow rounded-xl" />
                                  )}
                                  {canRequest && (
                                    <button
                                      id={`transport-quote-trigger-${transporter.id}`}
                                      type="button"
                                      onClick={() => setMoveAction({ kind: 'request', transporter })}
                                      className="btn-ghost btn-sm grow rounded-xl"
                                    >
                                      <FileText className="size-3.5" aria-hidden="true" />
                                      Demander un devis
                                    </button>
                                  )}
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
                      {linkedTarget && currentActivity && !linkedCardId && !activityLoading && !activityError && (
                        <p role="status" className="mb-3 text-sm text-ink-soft">
                          {linkedRequest ? 'Cette demande n’est plus disponible.' : 'Cette réservation n’est plus disponible.'}
                        </p>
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
                          highlightedId={linkedRequest}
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
                          highlightedId={linkedReservation}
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
