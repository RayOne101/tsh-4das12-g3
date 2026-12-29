import { useEffect, useRef, useState, type ReactNode } from 'react'
import {
  CalendarDays,
  CheckCircle2,
  ChevronDown,
  Coins,
  FileText,
  MapPin,
  Package,
  Phone,
  Save,
  TriangleAlert,
  Truck,
  User,
  type LucideIcon,
} from 'lucide-react'
import { TransportPanel, TransportPanelBody } from '@/components/TransportPanel'
import type { TransportProfileInput } from '@/lib/api'
import { transportLocations } from '@/lib/transportLocations'
import { cn } from '@/lib/utils'

export type TransportProfileForm = Omit<TransportProfileInput, 'capacity' | 'baseRate'> & {
  capacity: string
  baseRate: string
}

interface TransportProfileEditorProps {
  form: TransportProfileForm
  errors: Record<string, string>
  error: string
  status: 'new' | 'active' | 'inactive'
  busy: boolean
  onChange: (changes: Partial<TransportProfileForm>) => void
  onSave: (requestConfirmation?: () => void) => void
  onCancel: () => void
  onDeactivate: () => void
}

const secondaryButton = 'inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-ink/15 bg-white px-3 text-xs font-semibold text-ink transition hover:bg-cream disabled:opacity-45 sm:min-h-10 sm:px-4'
const transportCities = transportLocations.flatMap(({ cities }) => cities)

function locationSearchKey(value: string) {
  return value.normalize('NFD').replace(/\p{Diacritic}/gu, '').trim().toLocaleLowerCase('fr')
}

function splitZones(value: string) {
  return value.split(',').map((zone) => zone.trim()).filter(Boolean)
}

function ProfileSection({ icon: Icon, title, children }: {
  icon: LucideIcon
  title: string
  children: ReactNode
}) {
  return (
    <fieldset className="min-w-0 rounded-2xl border border-ink/8 bg-cream/40 px-4 pb-4 pt-2 sm:px-5">
      <legend className="px-1">
        <span className="inline-flex items-center gap-2.5 text-sm font-semibold text-ink sm:text-base">
          <span className="grid size-8 place-items-center rounded-xl bg-clay-soft text-clay-deep">
            <Icon className="size-4" aria-hidden="true" />
          </span>
          {title}
        </span>
      </legend>
      {children}
    </fieldset>
  )
}

export function TransportProfileEditor({
  form, errors, error, status, busy, onChange, onSave, onCancel, onDeactivate,
}: TransportProfileEditorProps) {
  const heading = useRef<HTMLHeadingElement>(null)
  const fields = useRef<HTMLDivElement>(null)
  const confirmation = useRef<HTMLDialogElement>(null)
  const cancelConfirmation = useRef<HTMLButtonElement>(null)
  const zonesButton = useRef<HTMLButtonElement>(null)
  const savedLocation = useRef({ city: form.city, zones: form.zones })
  const [confirmationAttempted, setConfirmationAttempted] = useState(false)
  const [zonesOpen, setZonesOpen] = useState(false)
  const [zoneSearch, setZoneSearch] = useState('')
  const isReactivation = status === 'inactive'
  const ConfirmationIcon = isReactivation ? CheckCircle2 : TriangleAlert
  const exactCity = transportCities.find(({ name }) => name === form.city)
  const city = exactCity ?? transportCities.find(({ name }) => locationSearchKey(name) === locationSearchKey(form.city))
  const selectedZones = Array.from(new Set(splitZones(form.zones)))
  const savedZones = savedLocation.current.city === form.city ? splitZones(savedLocation.current.zones) : []
  const zoneOptions = Array.from(new Set([...(city?.zones ?? []), ...savedZones, ...selectedZones]))
  const zoneQuery = locationSearchKey(zoneSearch)
  const visibleZones = zoneOptions.filter((zone) => locationSearchKey(zone).includes(zoneQuery))

  useEffect(() => {
    heading.current?.focus({ preventScroll: true })
  }, [])

  useEffect(() => {
    if (confirmation.current?.open) return
    const invalidField = fields.current?.querySelector<HTMLElement>('[aria-invalid="true"]')
    if (invalidField) {
      invalidField.focus({ preventScroll: true })
      invalidField.parentElement?.scrollIntoView({ block: 'nearest' })
    } else if (error) {
      fields.current?.scrollTo({ top: 0 })
    }
  }, [error, errors])

  function askForConfirmation() {
    setConfirmationAttempted(false)
    confirmation.current?.showModal()
    cancelConfirmation.current?.focus()
  }

  function fieldError(field: keyof TransportProfileForm) {
    return errors[field] && (
      <p id={`offer-error-${field}`} className="mt-1.5 text-xs font-medium text-red-700">{errors[field]}</p>
    )
  }

  function fieldAttributes(field: keyof TransportProfileForm) {
    return {
      id: `offer-${field}`,
      disabled: busy,
      'aria-invalid': Boolean(errors[field]),
      'aria-describedby': errors[field] ? `offer-error-${field}` : undefined,
      className: cn(
        'w-full rounded-lg border border-ink/15 bg-white px-3 py-2 text-sm text-ink outline-none placeholder:text-ink-soft/65 focus:border-clay focus:ring-1 focus:ring-clay',
        errors[field] && 'border-red-600 ring-1 ring-red-600',
      ),
    }
  }

  function requiredLabel(field: keyof TransportProfileForm, label: string, Icon: LucideIcon) {
    return (
      <label htmlFor={`offer-${field}`} className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-ink">
        <Icon className="size-3.5 shrink-0 text-ink-soft" aria-hidden="true" />
        {label} <span className="text-red-700" aria-hidden="true">*</span>
      </label>
    )
  }

  function textInput(field: Exclude<keyof TransportProfileForm, 'city' | 'zones' | 'description' | 'helperIncluded'>, label: string, Icon: LucideIcon, options: {
    placeholder?: string
    type?: 'text' | 'tel'
    inputMode?: 'decimal'
    autoComplete?: string
    list?: string
  } = {}) {
    return (
      <div className="min-w-0">
        {requiredLabel(field, label, Icon)}
        <input
          {...fieldAttributes(field)}
          {...options}
          value={form[field]}
          onChange={(event) => onChange({ [field]: event.target.value })}
          required
        />
        {fieldError(field)}
      </div>
    )
  }

  return (
    <TransportPanel
      id="transport-profile-editor"
      title={status === 'new' ? 'Créer mon compte transporteur' : 'Profil transporteur'}
      icon={Truck}
      description="Propose tes services de transport et de déménagement aux étudiants."
      headingRef={heading}
      illustration
      badge={
        <>
          {status === 'active' && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-100 px-2.5 py-1 text-[11px] font-semibold text-emerald-800">
              <CheckCircle2 className="size-3.5" aria-hidden="true" /> Profil actif
            </span>
          )}
          {status === 'inactive' && (
            <span className="rounded-full bg-clay-soft px-2.5 py-1 text-[11px] font-semibold text-ink-soft">Profil désactivé</span>
          )}
        </>
      }
    >
      <form noValidate onSubmit={(event) => {
        event.preventDefault()
        onSave(isReactivation ? askForConfirmation : undefined)
      }} aria-busy={busy} className="flex min-h-0 flex-1 flex-col">
        <TransportPanelBody bodyRef={fields} label="Champs du profil transporteur">
          {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-red-700">{error}</p>}

          <ProfileSection icon={User} title="Informations générales">
            <div className="grid gap-3.5 sm:grid-cols-2 sm:gap-x-5">
              {textInput('name', 'Nom complet', User, { autoComplete: 'name', placeholder: 'Ex. Mohamed Trabelsi' })}
              {textInput('phone', 'Numéro de téléphone', Phone, { autoComplete: 'tel', type: 'tel', placeholder: '+216 22 123 456' })}
              <div className="min-w-0">
                {requiredLabel('city', 'Ville principale', MapPin)}
                <select
                  {...fieldAttributes('city')}
                  value={form.city}
                  required
                  onChange={(event) => {
                    setZonesOpen(false)
                    setZoneSearch('')
                    onChange({ city: event.target.value, zones: '' })
                  }}
                >
                  <option value="" disabled>Choisir une ville</option>
                  {form.city && !exactCity && <option value={form.city}>{form.city} (ville enregistrée)</option>}
                  {transportLocations.map(({ governorate, cities }) => (
                    <optgroup key={governorate} label={governorate}>
                      {cities.map(({ name }) => <option key={name} value={name}>{name}</option>)}
                    </optgroup>
                  ))}
                </select>
                {fieldError('city')}
              </div>
              <div
                className="min-w-0"
                onKeyDown={(event) => {
                  if (event.key === 'Escape' && zonesOpen) {
                    event.preventDefault()
                    setZonesOpen(false)
                    zonesButton.current?.focus()
                  }
                }}
              >
                {requiredLabel('zones', 'Zones desservies', MapPin)}
                <button
                  {...fieldAttributes('zones')}
                  ref={zonesButton}
                  type="button"
                  disabled={busy || !form.city}
                  aria-expanded={zonesOpen}
                  aria-controls="transport-profile-zones"
                  className={cn(fieldAttributes('zones').className, 'flex items-center justify-between gap-2 text-left disabled:opacity-60')}
                  onClick={() => setZonesOpen(!zonesOpen)}
                >
                  {selectedZones.length > 0
                    ? `${selectedZones.length} ${selectedZones.length === 1 ? 'zone sélectionnée' : 'zones sélectionnées'}`
                    : form.city ? 'Choisir les zones' : 'Choisis d’abord une ville'}
                  <ChevronDown className={cn('size-4 shrink-0 transition-transform', zonesOpen && 'rotate-180')} aria-hidden="true" />
                </button>
                <div id="transport-profile-zones" hidden={!zonesOpen} className="mt-2 rounded-lg border border-ink/15 bg-white p-2">
                  <input
                    type="search"
                    value={zoneSearch}
                    disabled={busy}
                    onChange={(event) => setZoneSearch(event.target.value)}
                    onKeyDown={(event) => {
                      if (event.key === 'Enter') event.preventDefault()
                    }}
                    placeholder="Rechercher une zone"
                    aria-label="Rechercher une zone"
                    className="mb-1.5 w-full rounded-md border border-ink/15 px-2.5 py-1.5 text-sm outline-none focus:border-clay focus:ring-1 focus:ring-clay"
                  />
                  <div className="max-h-40 overflow-y-auto">
                    {visibleZones.map((zone) => (
                      <label key={zone} className="flex cursor-pointer items-center gap-2 rounded-md px-2.5 py-1.5 text-sm hover:bg-cream">
                        <input
                          type="checkbox"
                          checked={selectedZones.includes(zone)}
                          disabled={busy}
                          className="size-4 shrink-0 accent-clay-deep"
                          onChange={(event) => {
                            const zones = event.target.checked
                              ? [...selectedZones, zone]
                              : selectedZones.filter((selected) => selected !== zone)
                            onChange({ zones: zones.join(', ') })
                          }}
                        />
                        {zone}
                      </label>
                    ))}
                    {visibleZones.length === 0 && (
                      <p className="px-2.5 py-1.5 text-sm text-ink-soft">Aucune zone trouvée.</p>
                    )}
                  </div>
                  <a
                    href="https://www.openstreetmap.org/copyright"
                    target="_blank"
                    rel="noreferrer"
                    className="mt-1.5 inline-block px-2.5 text-[11px] text-ink-soft underline"
                  >
                    © OpenStreetMap
                  </a>
                </div>
                {selectedZones.length > 0 && <p className="mt-1.5 text-xs text-ink-soft">{selectedZones.join(', ')}</p>}
                {fieldError('zones')}
              </div>
            </div>
          </ProfileSection>

          <ProfileSection icon={Truck} title="Véhicule et tarifs">
            <div className="grid gap-3.5 sm:grid-cols-3 sm:gap-x-5">
              {textInput('vehicle', 'Type de véhicule', Truck, { list: 'transport-profile-vehicles', placeholder: 'Ex. Fourgonnette' })}
              {textInput('capacity', 'Volume (m³)', Package, { inputMode: 'decimal', placeholder: '10' })}
              {textInput('baseRate', 'Tarif de base (DT)', Coins, { inputMode: 'decimal', placeholder: '50' })}
              <datalist id="transport-profile-vehicles">
                <option value="Fourgonnette utilitaire" />
                <option value="Camionnette" />
                <option value="Camion" />
              </datalist>
            </div>
          </ProfileSection>

          <ProfileSection icon={CalendarDays} title="Disponibilité et services">
            <div className="grid gap-3.5 sm:grid-cols-2 sm:gap-x-5">
              {textInput('availability', 'Disponibilité', CalendarDays, { list: 'transport-profile-availability', placeholder: 'Ex. Soirs et week-ends' })}
              <datalist id="transport-profile-availability">
                <option value="Disponible 7j/7" />
                <option value="Soirs et week-ends" />
                <option value="Sur rendez-vous" />
              </datalist>
              <div className="min-w-0">
                <label htmlFor="offer-description" className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-ink">
                  <FileText className="size-3.5 text-ink-soft" aria-hidden="true" /> Description et options
                </label>
                <textarea
                  {...fieldAttributes('description')}
                  rows={2}
                  value={form.description}
                  onChange={(event) => onChange({ description: event.target.value })}
                  placeholder="Indique le type de meubles transportés ou les services supplémentaires."
                />
                {fieldError('description')}
              </div>
            </div>
            <label className="mt-3 flex cursor-pointer items-center gap-2.5 rounded-lg bg-clay-soft/55 px-3 py-2.5 text-xs font-medium text-ink">
              <input
                type="checkbox"
                disabled={busy}
                checked={form.helperIncluded}
                onChange={(event) => onChange({ helperIncluded: event.target.checked })}
                aria-invalid={Boolean(errors.helperIncluded)}
                aria-describedby={errors.helperIncluded ? 'offer-error-helperIncluded' : undefined}
                className="size-4 shrink-0 accent-clay-deep"
              />
              J’aide personnellement au chargement et au portage
            </label>
            {fieldError('helperIncluded')}
          </ProfileSection>
        </TransportPanelBody>

        <footer className="grid shrink-0 grid-cols-[auto_minmax(0,1fr)] items-center gap-2 border-t border-ink/8 bg-white px-4 py-2 sm:flex sm:flex-wrap sm:justify-end sm:px-6 sm:py-3 [@media(max-height:500px)]:py-2">
          {status === 'active' && (
            <button type="button" disabled={busy} onClick={askForConfirmation} aria-haspopup="dialog" className="col-span-2 min-h-9 justify-self-start rounded-lg px-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-45 sm:mr-auto sm:min-h-10">
              Désactiver mon profil
            </button>
          )}
          <button type="button" disabled={busy} onClick={onCancel} className={secondaryButton}>Annuler</button>
          <button type="submit" disabled={busy} aria-haspopup={isReactivation ? 'dialog' : undefined} className="inline-flex min-h-9 items-center justify-center gap-2 rounded-xl bg-[#b75317] px-3 text-xs font-semibold text-white transition hover:bg-[#983f11] disabled:opacity-45 sm:min-h-10 sm:px-4">
            <Save className="size-4 shrink-0" aria-hidden="true" />
            {status === 'active' ? 'Enregistrer' : status === 'inactive' ? 'Réactiver mon profil' : 'Créer mon compte transporteur'}
          </button>
        </footer>
      </form>
      {status !== 'new' && (
        <dialog
          ref={confirmation}
          aria-labelledby="transport-confirmation-title"
          aria-describedby="transport-confirmation-description"
          aria-busy={busy}
          onCancel={(event) => { if (busy) event.preventDefault() }}
          className={cn(
            'fixed inset-0 m-auto max-h-[calc(100dvh_-_2rem)] w-[calc(100%_-_2rem)] max-w-md overflow-y-auto rounded-[1.4rem] border bg-white p-0 text-ink shadow-lift backdrop:bg-ink/55 backdrop:backdrop-blur-sm',
            isReactivation ? 'border-emerald-200' : 'border-red-200',
          )}
        >
          <div className={cn('border-b px-5 py-4 sm:px-6', isReactivation ? 'border-emerald-100 bg-emerald-50 text-emerald-900' : 'border-red-100 bg-red-50 text-red-900')}>
            <span className={cn('mb-3 grid size-10 place-items-center rounded-xl', isReactivation ? 'bg-emerald-100 text-emerald-700' : 'bg-red-100 text-red-700')}>
              <ConfirmationIcon className="size-5" aria-hidden="true" />
            </span>
            <h2 id="transport-confirmation-title" className="text-lg font-bold">
              {isReactivation ? 'Réactiver ton profil transporteur ?' : 'Désactiver ton profil transporteur ?'}
            </h2>
          </div>
          <div className="space-y-4 px-5 py-4 sm:px-6">
            <p id="transport-confirmation-description" className="text-sm leading-relaxed text-ink-soft">
              {isReactivation
                ? 'Ton profil sera de nouveau visible dans la liste des transporteurs.'
                : 'Ton profil sera retiré de la liste des transporteurs. Tu pourras le réactiver depuis ton espace.'}
            </p>
            {confirmationAttempted && error && (
              <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-red-700">{error}</p>
            )}
            <div className="flex flex-wrap justify-end gap-2">
              <button ref={cancelConfirmation} type="button" disabled={busy} onClick={() => confirmation.current?.close()} className={secondaryButton}>
                Annuler
              </button>
              <button
                type="button"
                disabled={busy}
                onClick={() => {
                  setConfirmationAttempted(true)
                  if (isReactivation) onSave()
                  else onDeactivate()
                }}
                className={cn(
                  'min-h-10 rounded-xl px-4 py-2 text-xs font-semibold text-white transition disabled:opacity-50',
                  isReactivation ? 'bg-emerald-700 hover:bg-emerald-800' : 'bg-red-700 hover:bg-red-800',
                )}
              >
                {isReactivation
                  ? (busy ? 'Réactivation…' : 'Confirmer la réactivation')
                  : (busy ? 'Désactivation…' : 'Confirmer la désactivation')}
              </button>
            </div>
          </div>
        </dialog>
      )}
    </TransportPanel>
  )
}
