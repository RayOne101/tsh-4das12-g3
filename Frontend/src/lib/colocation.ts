import { useEffect, useState } from 'react'
import { apiFetch, USE_MOCKS } from './api'
import { colocProfiles, type ColocProfile } from './data'

export type RoommateProfile = Omit<ColocProfile, 'avatar' | 'match'> & {
  avatar: string | null
  preferences?: number[]
  verified?: boolean
  match?: number
}

export function useRoommateProfiles() {
  const [profiles, setProfiles] = useState<RoommateProfile[]>(
    USE_MOCKS ? colocProfiles.map((profile) => ({ ...profile, verified: true })) : [],
  )
  const [loading, setLoading] = useState(!USE_MOCKS)
  const [error, setError] = useState(false)

  useEffect(() => {
    if (USE_MOCKS) return

    const controller = new AbortController()
    void apiFetch<RoommateProfile[]>('/colocations/profils', { signal: controller.signal }, false)
      .then((items) => {
        if (!controller.signal.aborted) setProfiles(items)
      })
      .catch(() => {
        if (!controller.signal.aborted) setError(true)
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })

    return () => controller.abort()
  }, [])

  return { profiles, loading, error }
}

export function roommateScore(profile: RoommateProfile, answers: number[]) {
  if (!profile.preferences) return profile.match ?? 0

  const budgetBracket = profile.budget <= 450 ? 0 : profile.budget <= 700 ? 1 : 2
  const preferences = [...profile.preferences, budgetBracket]
  const difference = preferences.reduce((total, value, index) => total + Math.abs(value - answers[index]), 0)
  return Math.round((1 - difference / (2 * preferences.length)) * 100)
}
