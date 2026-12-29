import { useMemo } from 'react'
import {
  ArrowDownUp,
  CalendarDays,
  Check,
  MapPin,
  RotateCcw,
  SlidersHorizontal,
  Sparkles,
  Wallet,
  X,
} from 'lucide-react'
import {
  addTransportDays,
  currentTransportDate,
  formatTransportDate,
  formatTransportPrice,
} from '@/lib/transportRequests'
import { countActiveTransportFilters, type TransportFilterState, type TransportFilterTab, type TransportSort } from '@/lib/transportFilters'
import { cn } from '@/lib/utils'

interface TransportFiltersProps {
  tab: TransportFilterTab
  value: TransportFilterState
  onChange: (changes: Partial<TransportFilterState>) => void
  onReset: () => void
  resultCount: number
  resultLabel: string
  cities: string[]
  vehicles: string[]
  slotCheckLoading?: boolean
  slotsAvailableCount?: number | null
}

const budgetPresets = [50, 100, 200, 300]
const capacityPresets = [5, 10, 15]
const sortOptions: { id: TransportSort; label: string }[] = [
  { id: 'recommended', label: 'Pertinence' },
  { id: 'price-asc', label: 'Prix croissant' },
  { id: 'price-desc', label: 'Prix décroissant' },
  { id: 'date-asc', label: 'Date proche' },
  { id: 'capacity-desc', label: 'Grande capacité' },
]

function chipClass(active: boolean) {
  return cn(
    'rounded-full border px-2.5 py-1 text-[11px] font-semibold transition',
    active ? 'border-ink bg-ink text-cream shadow-xs' : 'border-ink/10 bg-cream/50 text-ink-soft hover:border-ink/25 hover:text-ink',
  )
}

export function TransportFilters({
  tab,
  value,
  onChange,
  onReset,
  resultCount,
  resultLabel,
  cities,
  vehicles,
  slotCheckLoading = false,
  slotsAvailableCount = null,
}: TransportFiltersProps) {
  const isCarrierCatalog = tab === 'transporters'
  const activeCount = countActiveTransportFilters(value, tab)
  const today = currentTransportDate()
  const datePresets = useMemo(() => [
    { label: "Aujourd'hui", date: today },
    { label: 'Demain', date: addTransportDays(today, 1) },
    { label: 'Sous 7 jours', date: addTransportDays(today, 7) },
  ], [today])
  const budgetLabel = isCarrierCatalog ? 'Tarif max / trajet' : tab === 'requests' ? 'Budget maximum' : 'Montant maximum'
  const suggestedCities = cities.filter((city) => city && city !== 'Toutes' && city !== value.city).slice(0, 6)
  const suggestedVehicles = vehicles.filter((vehicle) => vehicle && vehicle !== value.vehicle).slice(0, 5)

  const activeChips: { key: string; label: string; clear: () => void }[] = []
  if (value.city.trim() && value.city.trim().toLowerCase() !== 'toutes') {
    activeChips.push({ key: 'city', label: `Ville : ${value.city}`, clear: () => onChange({ city: '' }) })
  }
  if (value.date) activeChips.push({ key: 'date', label: formatTransportDate(value.date), clear: () => onChange({ date: '' }) })
  if (value.maxBudget > 0) {
    activeChips.push({ key: 'budget', label: `≤ ${formatTransportPrice(value.maxBudget)}`, clear: () => onChange({ maxBudget: 0 }) })
  }
  if (isCarrierCatalog) {
    if (value.minCapacity > 0) {
      activeChips.push({ key: 'capacity', label: `≥ ${value.minCapacity} m³`, clear: () => onChange({ minCapacity: 0 }) })
    }
    if (value.vehicle.trim()) {
      activeChips.push({ key: 'vehicle', label: value.vehicle, clear: () => onChange({ vehicle: '' }) })
    }
    if (value.onlyWithHelper) {
      activeChips.push({ key: 'helper', label: 'Aide incluse', clear: () => onChange({ onlyWithHelper: false }) })
    }
    if (value.date && value.onlyAvailableOnDate) {
      activeChips.push({ key: 'available', label: 'Disponibles à cette date', clear: () => onChange({ onlyAvailableOnDate: false }) })
    }
  }

  return (
    <div className="rounded-[1.6rem] border border-ink/[0.06] bg-white p-4 lg:p-5">
      <div className="mb-4 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <SlidersHorizontal className="size-4 text-clay-deep" aria-hidden="true" />
          <p className="text-[13px] font-semibold">Filtres</p>
          {activeCount > 0 && (
            <span className="rounded-full bg-clay-soft px-2 py-0.5 text-[10px] font-semibold text-clay-deep">
              {activeCount}
            </span>
          )}
        </div>
        <span className="text-[11.5px] font-medium text-ink-soft">
          <strong className="text-ink">{resultCount}</strong> {resultLabel}
        </span>
      </div>

      {activeChips.length > 0 && (
        <div className="mb-4 flex flex-wrap gap-1.5 border-b border-ink/[0.06] pb-3.5" aria-label="Filtres actifs">
          {activeChips.map((chip) => (
            <button
              key={chip.key}
              type="button"
              onClick={chip.clear}
              className="inline-flex items-center gap-1 rounded-full bg-clay-soft px-2.5 py-1 text-[11px] font-semibold text-clay-deep transition hover:bg-clay/20"
              aria-label={`Retirer le filtre ${chip.label}`}
            >
              {chip.label}
              <X className="size-3" aria-hidden="true" />
            </button>
          ))}
          <button
            type="button"
            onClick={onReset}
            className="inline-flex items-center gap-1 rounded-full px-2 py-1 text-[11px] font-semibold text-ink-soft transition hover:text-ink"
          >
            <RotateCcw className="size-3" aria-hidden="true" />
            Tout effacer
          </button>
        </div>
      )}

      <div className="space-y-4">
        <div className="space-y-2">
          <label htmlFor="transport-city-filter" className="field-label flex items-center gap-1.5">
            <MapPin className="size-3.5 text-clay-deep" aria-hidden="true" />
            Ville / Zone
          </label>
          <input
            id="transport-city-filter"
            className="field"
            value={value.city}
            onChange={(event) => onChange({ city: event.target.value })}
            placeholder="Toutes les villes"
            list="transport-filter-cities"
          />
          <datalist id="transport-filter-cities">
            {cities.filter((city) => city !== 'Toutes').map((city) => <option value={city} key={city} />)}
          </datalist>
          {suggestedCities.length > 0 && (
            <div className="flex flex-wrap gap-1.5 pt-0.5">
              {suggestedCities.map((city) => (
                <button key={city} type="button" onClick={() => onChange({ city: value.city === city ? '' : city })} className={chipClass(value.city === city)}>
                  {city}
                </button>
              ))}
            </div>
          )}
        </div>

        <div className="space-y-2 border-t border-ink/[0.06] pt-4">
          <label htmlFor="transport-date-filter" className="field-label flex items-center gap-1.5">
            <CalendarDays className="size-3.5 text-clay-deep" aria-hidden="true" />
            Date du déménagement
          </label>
          <input
            id="transport-date-filter"
            type="date"
            className="field"
            min={today}
            value={value.date}
            onChange={(event) => onChange({ date: event.target.value })}
          />
          <div className="flex flex-wrap gap-1.5">
            {datePresets.map((preset) => (
              <button
                key={preset.label}
                type="button"
                onClick={() => onChange({ date: value.date === preset.date ? '' : preset.date })}
                className={chipClass(value.date === preset.date)}
              >
                {preset.label}
              </button>
            ))}
            {value.date && (
              <button type="button" onClick={() => onChange({ date: '' })} className={chipClass(false)}>
                Toutes les dates
              </button>
            )}
          </div>
          {isCarrierCatalog && value.date && (
            <div className="space-y-2">
              <p className={cn('text-[11px] font-medium', slotCheckLoading ? 'text-ink-soft' : slotsAvailableCount === 0 ? 'text-red-700' : 'text-sage')}>
                {slotCheckLoading
                  ? 'Vérification des créneaux libres…'
                  : slotsAvailableCount === 0
                    ? 'Aucun créneau libre à cette date.'
                    : `${slotsAvailableCount} transporteur${slotsAvailableCount && slotsAvailableCount > 1 ? 's' : ''} disponible${slotsAvailableCount && slotsAvailableCount > 1 ? 's' : ''} à cette date`}
              </p>
              <button
                type="button"
                role="switch"
                aria-checked={value.onlyAvailableOnDate}
                onClick={() => onChange({ onlyAvailableOnDate: !value.onlyAvailableOnDate })}
                className={cn(
                  'flex w-full items-center justify-between gap-2 rounded-xl border px-3 py-2 text-left text-[12px] font-semibold transition',
                  value.onlyAvailableOnDate
                    ? 'border-ink bg-ink text-cream'
                    : 'border-ink/10 bg-cream/50 text-ink-soft hover:border-ink/25 hover:text-ink',
                )}
              >
                <span>Afficher uniquement les disponibles</span>
                <span className={cn(
                  'grid size-5 place-items-center rounded-full border text-[10px]',
                  value.onlyAvailableOnDate ? 'border-cream/60 bg-cream text-ink' : 'border-ink/20 bg-white text-transparent',
                )}>
                  ✓
                </span>
              </button>
            </div>
          )}
        </div>

        <div className="space-y-2 border-t border-ink/[0.06] pt-4">
          <div className="flex items-center justify-between gap-2">
            <label htmlFor="transport-budget-filter" className="field-label flex items-center gap-1.5">
              <Wallet className="size-3.5 text-clay-deep" aria-hidden="true" />
              {budgetLabel}
            </label>
            <span className="text-[11.5px] font-semibold text-clay-deep">
              {value.maxBudget > 0 ? `≤ ${formatTransportPrice(value.maxBudget)}` : 'Illimité'}
            </span>
          </div>
          <input
            id="transport-budget-filter"
            type="range"
            min={0}
            max={500}
            step={10}
            value={Math.min(value.maxBudget, 500)}
            onChange={(event) => onChange({ maxBudget: Number(event.target.value) })}
            className="w-full accent-[#d07a3b]"
            aria-label={budgetLabel}
          />
          <div className="flex flex-wrap gap-1.5">
            {budgetPresets.map((amount) => (
              <button
                key={amount}
                type="button"
                onClick={() => onChange({ maxBudget: value.maxBudget === amount ? 0 : amount })}
                className={chipClass(value.maxBudget === amount)}
              >
                ≤ {amount} DT
              </button>
            ))}
            {value.maxBudget > 0 && (
              <button type="button" onClick={() => onChange({ maxBudget: 0 })} className={chipClass(false)}>
                Sans limite
              </button>
            )}
          </div>
        </div>

        {isCarrierCatalog && (
          <div className="space-y-3 border-t border-ink/[0.06] pt-4">
            <div className="space-y-2">
              <span className="field-label flex items-center gap-1.5">
                <Sparkles className="size-3.5 text-clay-deep" aria-hidden="true" />
                Capacité minimale
              </span>
              <div className="flex flex-wrap gap-1.5">
                {capacityPresets.map((capacity) => (
                  <button
                    key={capacity}
                    type="button"
                    onClick={() => onChange({ minCapacity: value.minCapacity === capacity ? 0 : capacity })}
                    className={chipClass(value.minCapacity === capacity)}
                  >
                    ≥ {capacity} m³
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-2">
              <label htmlFor="transport-vehicle-filter" className="field-label">Véhicule</label>
              <input
                id="transport-vehicle-filter"
                className="field"
                value={value.vehicle}
                onChange={(event) => onChange({ vehicle: event.target.value })}
                placeholder="Ex. Fourgonnette"
              />
              {suggestedVehicles.length > 0 && (
                <div className="flex flex-wrap gap-1.5">
                  {suggestedVehicles.map((vehicle) => (
                    <button key={vehicle} type="button" onClick={() => onChange({ vehicle })} className={chipClass(false)}>
                      {vehicle}
                    </button>
                  ))}
                </div>
              )}
            </div>

            <button
              type="button"
              role="switch"
              aria-checked={value.onlyWithHelper}
              onClick={() => onChange({ onlyWithHelper: !value.onlyWithHelper })}
              className={cn(
                'flex w-full items-center justify-between gap-2 rounded-xl border px-3 py-2.5 text-left text-[12.5px] font-semibold transition',
                value.onlyWithHelper
                  ? 'border-ink bg-ink text-cream'
                  : 'border-ink/10 bg-cream/50 text-ink-soft hover:border-ink/25 hover:text-ink',
              )}
            >
              <span className="flex items-center gap-2">
                <Check className={cn('size-3.5', value.onlyWithHelper ? 'text-cream' : 'text-sage')} aria-hidden="true" />
                Aide au portage incluse
              </span>
              <span className={cn(
                'grid size-5 place-items-center rounded-full border text-[10px]',
                value.onlyWithHelper ? 'border-cream/60 bg-cream text-ink' : 'border-ink/20 bg-white text-transparent',
              )}>
                ✓
              </span>
            </button>
          </div>
        )}

        <div className="space-y-2 border-t border-ink/[0.06] pt-4">
          <label htmlFor="transport-sort-filter" className="field-label flex items-center gap-1.5">
            <ArrowDownUp className="size-3.5 text-clay-deep" aria-hidden="true" />
            Trier par
          </label>
          <select
            id="transport-sort-filter"
            className="field"
            value={value.sort}
            onChange={(event) => onChange({ sort: event.target.value as TransportSort })}
          >
            {sortOptions
              .filter((option) => isCarrierCatalog || (option.id !== 'capacity-desc'))
              .map((option) => <option key={option.id} value={option.id}>{option.label}</option>)}
          </select>
        </div>
      </div>
    </div>
  )
}
