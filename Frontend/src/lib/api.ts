/**
 * Client API partagé pour les fonctionnalités connectées à la Gateway.
 */
import type { AccountRole } from './data'
import { loadTokens, storeTokens } from './oidc'

const API_URL = (import.meta.env.VITE_API_URL || '/api').replace(/\/$/, '')

export const USE_MOCKS = import.meta.env.VITE_USE_MOCKS !== 'false'

let accessToken: string | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

/**
 * Le jeton est aussi relu du stockage : au premier rendu, les effets des pages
 * peuvent s'executer avant celui du fournisseur d'authentification.
 */
function currentAccessToken() {
  return accessToken ?? loadTokens()?.accessToken ?? null
}

export interface Profile {
  id: string
  nom: string
  email: string
  telephone: string | null
  role: 'ROLE_USER' | 'ROLE_ADMIN' | 'ROLE_PROPRIETAIRE' | 'ROLE_TRANSPORTEUR'
  verifie: boolean
  photoUrl: string | null
}

export class ApiError extends Error {
  constructor(message: string, readonly fields: Record<string, string> = {}, readonly status?: number) {
    super(message)
  }
}

export async function apiFetch<T>(path: string, init: RequestInit = {}, authenticated = true): Promise<T> {
  const headers = new Headers(init.headers)
  const token = authenticated ? currentAccessToken() : null
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const response = await fetch(`${API_URL}${path}`, { ...init, headers })
  if (!response.ok) {
    if (response.status === 401 && token && token === currentAccessToken()) {
      // Jeton expiré ou non valide : réinitialise la session et redirige vers la page d'expiration
      storeTokens(null)
      setAccessToken(null)
      if (window.location.pathname !== '/session-expiree' && window.location.pathname !== '/connexion') {
        window.location.assign('/session-expiree')
      }
    }

    // Le backend renvoie des ProblemDetail (title/detail) : on les remonte tels quels.
    let message = `API ${response.status}`
    let fields: Record<string, string> = {}
    try {
      const problem = (await response.json()) as { title?: string; detail?: string; errors?: Record<string, string> }
      message = problem.detail ?? problem.title ?? message
      fields = problem.errors ?? {}
    } catch {
      // reponse sans corps JSON
    }
    throw new ApiError(message, fields, response.status)
  }
  if (response.status === 204) return null as T
  return (await response.json()) as T
}

export interface TransportProfileInput {
  name: string
  phone: string
  city: string
  zones: string
  vehicle: string
  capacity: number
  baseRate: number
  availability: string
  helperIncluded: boolean
  description: string
}

export type TransportProfile = Omit<TransportProfileInput, 'phone'> & {
  id: string
  phone?: string
  active: boolean
}

export function searchTransportProfiles(filters: URLSearchParams, signal: AbortSignal) {
  return apiFetch<TransportProfile[]>(`/transports/profils?${filters}`, { signal }, false)
}

export function getOwnTransportProfile(signal?: AbortSignal) {
  return apiFetch<TransportProfile | null>('/transports/mon-profil', { signal })
}

export function saveTransportProfile(input: TransportProfileInput, existing: boolean) {
  return apiFetch<TransportProfile>(existing ? '/transports/mon-profil' : '/transports/profils', {
    method: existing ? 'PUT' : 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  })
}

export function deactivateTransportProfile() {
  return apiFetch<null>('/transports/mon-profil', { method: 'DELETE' })
}

export function getProfile() {
  return apiFetch<Profile>('/utilisateurs/me')
}

export interface ProfileUpdate {
  nom: string
  email: string
  telephone: string | null
}

export function updateProfile(body: ProfileUpdate) {
  return apiFetch<Profile>('/utilisateurs/me', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

/** Envoie la photo de profil au microservice User (stockage MinIO). */
export function uploadAvatar(file: File) {
  const body = new FormData()
  body.append('file', file)
  return apiFetch<Profile>('/utilisateurs/me/photo', { method: 'POST', body })
}

export function registerAccount(input: ProfileUpdate & { password: string; role: AccountRole }) {
  return apiFetch<unknown>('/utilisateurs/inscriptions', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  }, false)
}
