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
  if (response.status === 204) return undefined as T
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

export async function getOwnTransportProfile(signal?: AbortSignal) {
  const profile = await apiFetch<TransportProfile | null | undefined>('/transports/mon-profil', { signal })
  return profile ?? null
}

export function saveTransportProfile(input: TransportProfileInput, existing: boolean) {
  return apiFetch<TransportProfile>(existing ? '/transports/mon-profil' : '/transports/profils', {
    method: existing ? 'PUT' : 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  })
}

export async function deactivateTransportProfile() {
  await apiFetch<void>('/transports/mon-profil', { method: 'DELETE' })
  return null
}

export function getProfile() {
  return apiFetch<Profile>('/utilisateurs/me')
}

export function listAccounts(signal: AbortSignal) {
  return apiFetch<Profile[]>('/utilisateurs', { signal })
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

/**
 * Crée le compte Keycloak, enregistre le rôle choisi et stocke la photo de profil sur MinIO.
 */
export function registerAccount(params: ProfileUpdate & { password: string; file: File; role?: AccountRole }) {
  const body = new FormData()
  body.append('nom', params.nom)
  body.append('email', params.email)
  if (params.telephone) body.append('telephone', params.telephone)
  body.append('password', params.password)
  body.append('file', params.file)
  if (params.role && params.role !== 'student') body.append('role', params.role)

  return apiFetch<Profile>('/utilisateurs/register', { method: 'POST', body }, false)
}

/** Enregistre le profil après une inscription effectuée dans Keycloak. */
export function registerProfile(nom: string, email: string, telephone: string | null) {
  return updateProfile({ nom, email, telephone })
}

// ─── Marketplace (Meubles) ────────────────────────────────────────────────────

export type CategorieMeuble =
  | 'SALON'
  | 'CHAMBRE'
  | 'BUREAU'
  | 'CUISINE'
  | 'RANGEMENT'
  | 'ELECTROMENAGER'
  | 'DECO'

export type TypeOffre = 'VENTE' | 'DON' | 'ECHANGE'
export type EtatMeuble = 'NEUF' | 'TRES_BON_ETAT' | 'BON_ETAT'
export type StatutMeuble = 'ACTIVE' | 'RESERVEE' | 'VENDUE' | 'RETIREE'

export interface AnnonceMeuble {
  id: string
  vendeurId: string
  vendeurNom: string
  titre: string
  description: string | null
  categorie: CategorieMeuble
  typeOffre: TypeOffre
  echangeContre: string | null
  etat: EtatMeuble
  prix: number
  ville: string
  photoUrl: string | null
  statut: StatutMeuble
  datePublication: string
}

export interface AnnonceMeublePayload {
  titre: string
  description: string | null
  categorie: CategorieMeuble
  typeOffre: TypeOffre
  echangeContre: string | null
  etat: EtatMeuble
  prix: number
  ville: string
}

export function listAnnoncesMeubles() {
  return apiFetch<AnnonceMeuble[]>('/meubles/annonces')
}

export function listMesAnnoncesMeubles() {
  return apiFetch<AnnonceMeuble[]>('/meubles/annonces/me')
}

export function getAnnonceMeuble(id: string) {
  return apiFetch<AnnonceMeuble>(`/meubles/annonces/${id}`)
}

export function createAnnonceMeuble(body: AnnonceMeublePayload) {
  return apiFetch<AnnonceMeuble>('/meubles/annonces', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function createAnnonceMeubleWithPhoto(body: AnnonceMeublePayload, file: File) {
  const form = new FormData()
  form.append('titre', body.titre)
  if (body.description) form.append('description', body.description)
  form.append('categorie', body.categorie)
  form.append('typeOffre', body.typeOffre)
  if (body.echangeContre) form.append('echangeContre', body.echangeContre)
  form.append('etat', body.etat)
  form.append('prix', String(body.prix))
  form.append('ville', body.ville)
  form.append('file', file)
  return apiFetch<AnnonceMeuble>('/meubles/annonces/avec-photo', {
    method: 'POST',
    body: form,
  })
}

export function updateAnnonceMeuble(id: string, body: AnnonceMeublePayload) {
  return apiFetch<AnnonceMeuble>(`/meubles/annonces/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function deleteAnnonceMeuble(id: string) {
  return apiFetch<void>(`/meubles/annonces/${id}`, {
    method: 'DELETE',
  })
}

export function uploadAnnonceMeublePhoto(id: string, file: File) {
  const body = new FormData()
  body.append('file', file)
  return apiFetch<AnnonceMeuble>(`/meubles/annonces/${id}/photo`, {
    method: 'POST',
    body,
  })
}
