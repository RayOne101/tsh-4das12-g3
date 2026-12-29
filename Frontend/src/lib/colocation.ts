/** Appels au microservice Colocation (`/api/colocations`) et libellés associés. */
import { ApiError, apiFetch } from './api'

export type StatutAnnonce = 'ACTIVE' | 'SUSPENDUE' | 'CLOTUREE'
export type TypeAnnonce = 'PROPOSE_LOGEMENT' | 'CHERCHE_LOGEMENT'
export type StatutDemandeColoc = 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE' | 'ANNULEE'
export type RythmeVie = 'LEVE_TOT' | 'COUCHE_TARD' | 'FLEXIBLE'
export type Ambiance = 'CALME' | 'SOCIABLE' | 'FLEXIBLE'

export interface AnnonceColoc {
  id: string
  titre: string
  ville: string
  loyer: number
  statut: StatutAnnonce
  meuble: boolean | null
  typeAnnonce: TypeAnnonce
  utilisateurId: string
}

export type AnnonceColocPayload = Pick<AnnonceColoc, 'titre' | 'ville' | 'loyer' | 'meuble' | 'typeAnnonce'>

export interface ProfilColoc {
  ville: string
  budgetMax: number
  etablissement: string | null
  fumeur: boolean | null
  animauxAcceptes: boolean | null
  rythmeVie: RythmeVie | null
  ambiance: Ambiance | null
}

export interface SuggestionColoc {
  annonce: AnnonceColoc
  score: number
  criteresCompatibles: string[]
  dateCalcul: string
}

export interface DemandeColoc {
  id: string
  statut: StatutDemandeColoc
  demandeurId: string
  /** Absent si le service User ne répondait pas à la création. */
  demandeurNom: string | null
  cibleId: string
  annonceId: string
  message: string
}

export const TYPE_ANNONCE_LABELS: Record<TypeAnnonce, string> = {
  PROPOSE_LOGEMENT: 'Propose un logement',
  CHERCHE_LOGEMENT: 'Cherche un logement',
}

export const CRITERE_LABELS: Record<string, string> = {
  BUDGET: 'Budget',
  VILLE: 'Même ville',
  ETABLISSEMENT: 'Même établissement',
  PREFERENCES: 'Habitudes proches',
}

export const STATUT_ANNONCE_META: Record<StatutAnnonce, { label: string; tone: 'sage' | 'clay' | 'neutral' }> = {
  ACTIVE: { label: 'En ligne', tone: 'sage' },
  SUSPENDUE: { label: 'En pause', tone: 'clay' },
  CLOTUREE: { label: 'Clôturée', tone: 'neutral' },
}

export const STATUT_DEMANDE_META: Record<
  StatutDemandeColoc,
  { label: string; tone: 'clay' | 'sage' | 'rust' | 'neutral' }
> = {
  EN_ATTENTE: { label: 'En attente', tone: 'clay' },
  ACCEPTEE: { label: 'Acceptée', tone: 'sage' },
  REFUSEE: { label: 'Refusée', tone: 'rust' },
  ANNULEE: { label: 'Annulée', tone: 'neutral' },
}

function jsonRequest(method: string, body: unknown): RequestInit {
  return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }
}

export function listAnnoncesColoc() {
  return apiFetch<AnnonceColoc[]>('/colocations/annonces')
}

export function listMesAnnoncesColoc() {
  return apiFetch<AnnonceColoc[]>('/colocations/annonces/me')
}

export function getAnnonceColoc(id: string) {
  return apiFetch<AnnonceColoc>(`/colocations/annonces/${id}`)
}

export function createAnnonceColoc(body: AnnonceColocPayload) {
  return apiFetch<AnnonceColoc>('/colocations/annonces', jsonRequest('POST', body))
}

export function updateAnnonceColoc(id: string, body: AnnonceColocPayload) {
  return apiFetch<AnnonceColoc>(`/colocations/annonces/${id}`, jsonRequest('PUT', body))
}

export function deleteAnnonceColoc(id: string) {
  return apiFetch<void>(`/colocations/annonces/${id}`, { method: 'DELETE' })
}

export function updateStatutAnnonceColoc(id: string, statut: StatutAnnonce) {
  return apiFetch<AnnonceColoc>(`/colocations/annonces/${id}/statut`, jsonRequest('PATCH', { statut }))
}

/** `null` tant que l'utilisateur n'a pas enregistré ses critères. */
export async function getProfilColoc(): Promise<ProfilColoc | null> {
  try {
    return await apiFetch<ProfilColoc>('/colocations/profil')
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null
    throw error
  }
}

export function saveProfilColoc(body: ProfilColoc) {
  return apiFetch<ProfilColoc>('/colocations/profil', jsonRequest('PUT', body))
}

export function listSuggestionsColoc() {
  return apiFetch<SuggestionColoc[]>('/colocations/suggestions')
}

export function listDemandesColoc() {
  return apiFetch<DemandeColoc[]>('/colocations/demandes')
}

export function createDemandeColoc(annonce: AnnonceColoc, message: string) {
  return apiFetch<DemandeColoc>(
    '/colocations/demandes',
    jsonRequest('POST', { annonceId: annonce.id, cibleId: annonce.utilisateurId, message }),
  )
}

export function updateStatutDemandeColoc(id: string, statut: Exclude<StatutDemandeColoc, 'EN_ATTENTE'>) {
  return apiFetch<DemandeColoc>(`/colocations/demandes/${id}/statut`, jsonRequest('PATCH', { statut }))
}
