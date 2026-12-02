import { useEffect, useRef, useState, type ReactNode } from 'react'
import {
  CalendarDays,
  CheckCircle2,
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
  cities: string[]
  onChange: (changes: Partial<TransportProfileForm>) => void
  onSave: (requestConfirmation?: () => void) => void
  onCancel: () => void
  onDeactivate: () => void
}

const secondaryButton = 'inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-ink/15 bg-white px-3 text-xs font-semibold text-ink transition hover:bg-cream disabled:opacity-45 sm:min-h-10 sm:px-4'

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
  form, errors, error, status, busy, cities, onChange, onSave, onCancel, onDeactivate,
}: TransportProfileEditorProps) {
  const heading = useRef<HTMLHeadingElement>(null)
  const fields = useRef<HTMLDivElement>(null)
  const confirmation = useRef<HTMLDialogElement>(null)
  const cancelConfirmation = useRef<HTMLButtonElement>(null)
  const [confirmationAttempted, setConfirmationAttempted] = useState(false)
  const isReactivation = status === 'inactive'
  const ConfirmationIcon = isReactivation ? CheckCircle2 : TriangleAlert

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

  function textInput(field: Exclude<keyof TransportProfileForm, 'description' | 'helperIncluded'>, label: string, Icon: LucideIcon, options: {
    placeholder?: string
    type?: 'text' | 'tel'
    inputMode?: 'decimal'
    autoComplete?: string
    list?: string
  } = {}) {
    return (
      <div className="min-w-0">
        <label htmlFor={`offer-${field}`} className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-ink">
          <Icon className="size-3.5 shrink-0 text-ink-soft" aria-hidden="true" />
          {label} <span className="text-red-700" aria-hidden="true">*</span>
        </label>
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
              {textInput('city', 'Ville principale', MapPin, { list: 'transport-profile-cities' })}
              {textInput('zones', 'Zones desservies', MapPin, { placeholder: 'Ex. Grand Tunis' })}
              <datalist id="transport-profile-cities">
                {cities.map((city) => <option key={city} value={city} />)}
              </datalist>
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
