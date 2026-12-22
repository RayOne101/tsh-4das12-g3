import { loadTokens, storeTokens } from './oidc'

const API_URL = (import.meta.env.VITE_API_URL ?? '/api').replace(/\/$/, '')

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
  role: 'ROLE_USER' | 'ROLE_ADMIN'
  verifie: boolean
  photoUrl: string | null
}

async function apiResponse(path: string, init: RequestInit = {}) {
  const headers = new Headers(init.headers)
  const token = currentAccessToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const response = await fetch(`${API_URL}${path}`, { ...init, headers })
  if (!response.ok) {
    if (response.status === 401) {
      // Jeton expiré ou non valide : réinitialise la session et redirige vers la page d'expiration
      storeTokens(null)
      setAccessToken(null)
      if (window.location.pathname !== '/session-expiree' && window.location.pathname !== '/connexion') {
        window.location.assign('/session-expiree')
      }
    }

    // Le backend renvoie des ProblemDetail (title/detail) : on les remonte tels quels.
    let message = `API ${response.status}`
    try {
      const problem = (await response.json()) as { title?: string; detail?: string }
      message = problem.detail ?? problem.title ?? message
    } catch {
      // reponse sans corps JSON
    }
    throw new Error(message)
  }
  return response
}

async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await apiResponse(path, init)
  return response.json()
}

export interface NouveauBail {
  logementId: string
  locataireId: string
  proprietaireId: string
  loyerMensuel: number
  depotGarantie: number
  dateDebut: string
  dateFin: string
}

export interface Bail extends NouveauBail {
  id: string
  statut: 'BROUILLON' | 'ACTIF' | 'RESILIE' | 'CLOTURE'
  urlPdfMinio: string | null
}

export type NaturePaiement = 'DEPOT_GARANTIE' | 'LOYER' | 'CHARGES'

export interface Paiement {
  id: string
  contratId: string
  payeurId: string
  typePaiement: NaturePaiement
  statut: 'EN_ATTENTE' | 'VALIDE' | 'ECHOUE' | 'REMBOURSE'
  datePaiement: string
  referenceTransaction: string
  montant: number
  modePaiement: 'SIMULATION' | 'KONNECT' | 'STRIPE' | null
  simulationACloturer: boolean
  montantStripeEur: number | null
  urlPaiement: string | null
  recu: { numeroRecu: string; dateGeneration: string } | null
}

function postJson<T>(path: string, data: unknown) {
  return apiFetch<T>(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  })
}

export const contratsApi = {
  lister: (signal: AbortSignal) => apiFetch<Bail[]>('/contrats', { signal }),
  creer: (bail: NouveauBail) => postJson<Bail>('/contrats', bail),
  generer: (id: string) => apiFetch<Bail>(`/contrats/${id}/generer-pdf`, { method: 'POST' }),
  historique: (signal: AbortSignal) => apiFetch<Paiement[]>('/paiements', { signal }),
  initier: (contratId: string, typePaiement: NaturePaiement, montant: number) =>
    postJson<Paiement>('/paiements', { contratId, typePaiement, montant }),
  simuler: (id: string, resultat: 'VALIDE' | 'ECHOUE') =>
    apiFetch<Paiement>(`/paiements/${id}/simulation?resultat=${resultat}`, { method: 'POST' }),
  actualiser: (id: string) =>
    apiFetch<Paiement>(`/paiements/${id}/actualiser`, { method: 'POST' }),
  async telecharger(type: 'contrat' | 'recu', id: string) {
    const path = type === 'contrat' ? `/contrats/${id}/document` : `/paiements/${id}/recu`
    const response = await apiResponse(path)
    if (!response.headers.get('Content-Type')?.includes('application/pdf')) {
      throw new Error('Le document PDF est indisponible.')
    }
    const url = URL.createObjectURL(await response.blob())
    const link = document.createElement('a')
    link.href = url
    link.download = `${type}-${id}.pdf`
    link.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 30000)
  },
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

/**
 * Après inscription Keycloak, enregistre le profil dans le microservice User.
 * Appelé une seule fois depuis la page Onboarding.
 */
export function registerProfile(nom: string, email: string, telephone: string | null) {
  return apiFetch<Profile>('/utilisateurs/me', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ nom, email, telephone }),
  })
}
