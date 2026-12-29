import type { TransportProfile } from './api'
import type { TransportRequest, TransportReservation } from './transportRequests'

export type TransportSort = 'recommended' | 'price-asc' | 'price-desc' | 'date-asc' | 'capacity-desc'

export interface TransportFilterState {
  city: string
  date: string
  maxBudget: number
  minCapacity: number
  vehicle: string
  onlyWithHelper: boolean
  onlyAvailableOnDate: boolean
  sort: TransportSort
}

export const defaultTransportFilters: TransportFilterState = {
  city: '',
  date: '',
  maxBudget: 0,
  minCapacity: 0,
  vehicle: '',
  onlyWithHelper: false,
  onlyAvailableOnDate: false,
  sort: 'recommended',
}

export type TransportFilterTab = 'transporters' | 'requests' | 'reservations'

export function countActiveTransportFilters(filters: TransportFilterState, tab: TransportFilterTab) {
  let count = 0
  if (normalizeCity(filters.city)) count += 1
  if (filters.date) count += 1
  if (filters.maxBudget > 0) count += 1
  if (tab === 'transporters') {
    if (filters.minCapacity > 0) count += 1
    if (filters.vehicle.trim()) count += 1
    if (filters.onlyWithHelper) count += 1
    if (filters.date && filters.onlyAvailableOnDate) count += 1
  }
  return count
}

function normalizeCity(search: string) {
  const city = search.trim().toLowerCase()
  return city === 'toutes' ? '' : city
}

function matchesCity(value: string, search: string) {
  const city = normalizeCity(search)
  return !city || value.toLowerCase().includes(city)
}

export function filterTransportProfiles(
  profiles: TransportProfile[],
  filters: TransportFilterState,
  availableOnDate: Set<string> | null,
  sort: TransportSort = filters.sort,
) {
  const city = normalizeCity(filters.city)
  const vehicle = filters.vehicle.trim().toLowerCase()
  const result = profiles.filter((profile) => {
    const matchesLocation = !city || profile.city.toLowerCase() === city || profile.zones.toLowerCase().includes(city)
    return matchesLocation
      && matchesCity(profile.vehicle, vehicle)
      && (!filters.onlyWithHelper || profile.helperIncluded)
      && (filters.maxBudget <= 0 || Number(profile.baseRate) <= filters.maxBudget)
      && (filters.minCapacity <= 0 || Number(profile.capacity) >= filters.minCapacity)
      && (!availableOnDate || availableOnDate.has(profile.id))
  })
  return sortProfiles(result, sort)
}

export function sortProfiles(profiles: TransportProfile[], sort: TransportSort) {
  const sorted = [...profiles]
  if (sort === 'price-asc') sorted.sort((a, b) => Number(a.baseRate) - Number(b.baseRate) || a.name.localeCompare(b.name))
  if (sort === 'price-desc') sorted.sort((a, b) => Number(b.baseRate) - Number(a.baseRate) || a.name.localeCompare(b.name))
  if (sort === 'capacity-desc') sorted.sort((a, b) => Number(b.capacity) - Number(a.capacity) || a.name.localeCompare(b.name))
  return sorted
}

export function filterTransportRequests(requests: TransportRequest[], filters: TransportFilterState) {
  const result = requests.filter((request) => (
    (!filters.city.trim() || matchesCity(request.fromCity, filters.city) || matchesCity(request.toCity, filters.city))
    && (!filters.date || request.date === filters.date)
    && (filters.maxBudget <= 0 || (request.budget !== null && request.budget <= filters.maxBudget))
  ))
  if (filters.sort === 'price-asc') result.sort((a, b) => (a.budget ?? Infinity) - (b.budget ?? Infinity))
  if (filters.sort === 'price-desc') result.sort((a, b) => (b.budget ?? -1) - (a.budget ?? -1))
  if (filters.sort === 'date-asc') result.sort((a, b) => a.date.localeCompare(b.date) || (a.time ?? '').localeCompare(b.time ?? ''))
  return result
}

export function filterTransportReservations(reservations: TransportReservation[], filters: TransportFilterState) {
  const result = reservations.filter((reservation) => (
    (!filters.city.trim() || matchesCity(reservation.fromCity, filters.city) || matchesCity(reservation.toCity, filters.city))
    && (!filters.date || reservation.date === filters.date)
    && (filters.maxBudget <= 0 || (reservation.amount != null && reservation.amount <= filters.maxBudget))
  ))
  if (filters.sort === 'price-asc') result.sort((a, b) => (a.amount ?? Infinity) - (b.amount ?? Infinity))
  if (filters.sort === 'price-desc') result.sort((a, b) => (b.amount ?? -1) - (a.amount ?? -1))
  if (filters.sort === 'date-asc') result.sort((a, b) => a.date.localeCompare(b.date) || (a.time ?? '').localeCompare(b.time ?? ''))
  return result
}
