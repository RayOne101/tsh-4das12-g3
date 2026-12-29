import { useEffect, useState } from 'react'
import { apiFetch, USE_MOCKS } from './api'
import { useAuth } from './auth'
import { listings as mockListings, type Listing } from './data'

const emptyListings: Listing[] = []

export function useHousingListings() {
  const [listings, setListings] = useState<Listing[]>(USE_MOCKS ? mockListings : [])
  const [loading, setLoading] = useState(!USE_MOCKS)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (USE_MOCKS) return

    const controller = new AbortController()
    void apiFetch<Listing[]>('/logements/annonces', { signal: controller.signal }, false)
      .then((items) => {
        if (!controller.signal.aborted) setListings(items)
      })
      .catch(() => {
        if (!controller.signal.aborted) setError('Impossible de charger les annonces de logement.')
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })

    return () => controller.abort()
  }, [])

  return { listings, loading, error }
}

export function useOwnHousingListings() {
  const { session } = useAuth()
  const account = session?.email
  const [result, setResult] = useState<{ account: string; listings: Listing[]; error: string | null } | null>(null)

  useEffect(() => {
    if (USE_MOCKS || !account) return

    const controller = new AbortController()
    void apiFetch<Listing[]>('/logements/annonces/me', { signal: controller.signal })
      .then((listings) => {
        if (!controller.signal.aborted) setResult({ account, listings, error: null })
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setResult({ account, listings: [], error: 'Impossible de charger tes annonces de logement.' })
        }
      })
    return () => controller.abort()
  }, [account])

  const current = result?.account === account ? result : null
  return {
    listings: current?.listings ?? emptyListings,
    loading: !USE_MOCKS && Boolean(account) && !current,
    error: current?.error ?? null,
  }
}
