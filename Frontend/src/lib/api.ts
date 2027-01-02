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

async function apiResponse(path: string, init: RequestInit = {}, authenticated = true): Promise<Response> {
  const headers = new Headers(init.headers)
  const token = authenticated ? currentAccessToken() : null
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const controller = new AbortController()
  const timeoutMs = 30000
  const timeoutId = window.setTimeout(() => controller.abort(), timeoutMs)
  const onAbort = () => controller.abort()
  if (init.signal) {
    if (init.signal.aborted) controller.abort()
    else init.signal.addEventListener('abort', onAbort, { once: true })
  }

  let response: Response
  try {
    response = await fetch(`${API_URL}${path}`, { ...init, headers, signal: controller.signal })
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw new ApiError("La requête a expiré. Vérifiez votre connexion ou le serveur, puis réessayez.")
    }
    throw err
  } finally {
    window.clearTimeout(timeoutId)
    if (init.signal) init.signal.removeEventListener('abort', onAbort)
  }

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
      const problem = (await response.json()) as {
        title?: string
        detail?: string
        message?: string
        error?: string
        errors?: Record<string, string>
      }
      message = problem.detail || problem.message || problem.title || problem.error || message
      fields = problem.errors ?? {}
    } catch {
      // reponse sans corps JSON
    }
    throw new ApiError(message, fields, response.status)
  }
  return response
}

export async function apiFetch<T>(path: string, init: RequestInit = {}, authenticated = true): Promise<T> {
  const response = await apiResponse(path, init, authenticated)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

/** Pour les endpoints sans corps de réponse (201/204), afin de ne pas tenter de parser du JSON vide. */
async function apiVoid(path: string, init: RequestInit = {}, authenticated = true): Promise<void> {
  await apiResponse(path, init, authenticated)
}

export interface NouveauBail {
  logementId: string
  proprietaireId: string
  loyerMensuel: number
  depotGarantie: number
  dateDebut: string
  dateFin: string
}

export interface Bail extends NouveauBail {
  nomLocataire: string | null
  nomProprietaire: string | null
  id: string
  locataireId: string
  titreLogement: string | null
  adresseLogement: string | null
  typeLogement: string | null
  statut: 'BROUILLON' | 'ACTIF' | 'RESILIE' | 'CLOTURE'
  urlPdfMinio: string | null
}

export interface LogementBail {
  id: string
  proprietaireId: string
  titre: string
  adresse: string
  typeLogement: 'APARTMENT' | 'STUDIO' | 'HOUSE' | 'OTHER'
  loyerMensuel: number
  depotGarantie: number | null
  disponibilite: boolean
}

export interface AnnonceBail {
  id: string
  title: string
  type: LogementBail['typeLogement']
  furnished: boolean
  bedroomCount: number
  city: string
  district: string | null
  rent: number
  photos: { url: string }[]
}

export type StatutAnnonceLogement = 'PENDING' | 'APPROVED' | 'REJECTED' | 'REMOVED'

export interface MonLogement extends AnnonceBail {
  status: StatutAnnonceLogement
  moderationNote: string | null
}

export interface AnnonceAModerer extends MonLogement {
  description: string | null
  address: string
  availableFrom: string
  createdAt: string
}

export interface FiltresLogement {
  ville: string
  type: string
  loyerMin: string
  loyerMax: string
  meuble: boolean
}

export interface NouveauLogement {
  title: string
  description: string
  address: string
  city: string
  district: string
  rent: number
  deposit: number | null
  furnished: boolean
  bedroomCount: number
  availableFrom: string
  type: LogementBail['typeLogement']
}

export interface PhotoLogement {
  id: string
  url: string
  contentType: string
  fileSize: number
  createdAt: string
}

/** Corps de PUT /logements/{id} : mêmes champs qu'à la création, null explicite pour effacer dépôt/description/quartier. */
export interface ModificationLogement {
  title: string
  description: string | null
  address: string
  city: string
  district: string | null
  rent: number
  deposit: number | null
  furnished: boolean
  bedroomCount: number
  availableFrom: string
  type: LogementBail['typeLogement']
}

/** Fiche complète d'un logement (GET /logements/{id}/details), sans note de modération. */
export interface DetailLogement {
  id: string
  title: string
  description: string | null
  address: string
  city: string
  district: string | null
  rent: number
  deposit: number | null
  furnished: boolean
  bedroomCount: number
  availableFrom: string | null
  type: LogementBail['typeLogement']
  ownerId: string
  status: StatutAnnonceLogement
  createdAt: string
  updatedAt: string
  photos: PhotoLogement[]
}

export const logementsApi = {
  annonces: (page: number, signal: AbortSignal) =>
    apiFetch<{ content: AnnonceBail[]; totalPages: number }>(`/logements?page=${page}&size=6`, { signal }, false),
  rechercher: (filtres: FiltresLogement, page: number, signal: AbortSignal) => {
    const query = new URLSearchParams({ page: String(page), size: '12' })
    for (const champ of ['ville', 'type', 'loyerMin', 'loyerMax'] as const) {
      if (filtres[champ]) query.set(champ, filtres[champ])
    }
    if (filtres.meuble) query.set('meuble', 'true')
    return apiFetch<{ content: AnnonceBail[]; totalPages: number; totalElements: number }>(
      `/logements/recherche?${query}`, { signal }, false)
  },
  enAttente: (page: number, signal: AbortSignal) =>
    apiFetch<{ content: AnnonceAModerer[]; totalPages: number; totalElements: number }>(
      `/logements/moderation/en-attente?page=${page}&size=10`, { signal }),
  approuver: (id: string) => apiFetch<MonLogement>(`/logements/moderation/${id}/approve`, { method: 'POST' }),
  refuser: (id: string, note: string) => postJson<MonLogement>(`/logements/moderation/${id}/reject`, { note }),
  mesAnnonces: (page: number, signal: AbortSignal) =>
    apiFetch<{ content: MonLogement[]; totalPages: number }>(`/logements/mes-annonces?page=${page}&size=10`, { signal }),
  creer: (logement: NouveauLogement) => postJson<MonLogement>('/logements', logement),
  /** Modifie l'annonce (propriétaire ou admin côté backend) ; tout changement la repasse en vérification. */
  modifier: (id: string, logement: ModificationLogement) =>
    apiFetch<MonLogement>(`/logements/${encodeURIComponent(id)}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(logement),
    }),
  /** Suppression logique : l'annonce passe au statut REMOVED et disparaît des listes publiques. */
  supprimer: (id: string) =>
    apiFetch<void>(`/logements/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  /** Envoie une image au microservice Housing (stockage MinIO), authentifiée par le JWT. */
  ajouterPhoto: (id: string, file: File) => {
    const body = new FormData()
    body.append('file', file)
    return apiFetch<PhotoLogement>(`/logements/${encodeURIComponent(id)}/photos`, { method: 'POST', body })
  },
  supprimerPhoto: (id: string, photoId: string) =>
    apiFetch<void>(
      `/logements/${encodeURIComponent(id)}/photos/${encodeURIComponent(photoId)}`,
      { method: 'DELETE' },
    ),
  detail: (id: string, signal: AbortSignal) =>
    apiFetch<LogementBail>(`/logements/${encodeURIComponent(id)}`, { signal }, false),
  /**
   * Fiche publique complète avec photos. Le jeton est envoyé s'il existe pour que
   * le propriétaire ou un admin puisse consulter une annonce non approuvée.
   */
  detailComplet: (id: string, signal: AbortSignal) =>
    apiFetch<DetailLogement>(`/logements/${encodeURIComponent(id)}/details`, { signal }),
  /** Favoris du membre connecté : uniquement les annonces encore publiées (APPROVED). */
  favoris: (signal: AbortSignal) =>
    apiFetch<AnnonceBail[]>('/logements/favoris', { signal }),
  /** 201 sans corps ; 409 si déjà favori, 404 si l'annonce n'est pas publiée. */
  ajouterFavori: (id: string) =>
    apiVoid(`/logements/${encodeURIComponent(id)}/favori`, { method: 'POST' }),
  /** 204 sans corps ; 404 si le favori n'existe pas (déjà retiré). */
  retirerFavori: (id: string) =>
    apiVoid(`/logements/${encodeURIComponent(id)}/favori`, { method: 'DELETE' }),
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
  terminer: (id: string, action: 'resilier' | 'cloturer') => apiFetch<Bail>(`/contrats/${id}/${action}`, { method: 'POST' }),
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

export function requestPasswordReset(email: string) {
  return apiFetch<{ message: string }>(
    '/utilisateurs/forgot-password',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email }),
    },
    false,
  )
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
  vendeurVerifie?: boolean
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

export function updateAnnonceMeubleStatut(
  id: string,
  statut: Exclude<StatutMeuble, 'RETIREE'>,
) {
  return apiFetch<AnnonceMeuble>(`/meubles/annonces/${id}/statut`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ statut }),
  })
}

export type StatutDemande = 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE' | 'ANNULEE'

export interface DemandeMeuble {
  id: string
  annonceId: string
  annonceTitre: string
  annoncePhotoUrl: string | null
  vendeurId: string
  vendeurNom: string
  demandeurId: string
  demandeurNom: string
  prixPropose: number | null
  message: string
  statut: StatutDemande
  dateCreation: string
}

export interface DemandeMeublePayload {
  prixPropose: number | null
  message: string
}

export function createDemandeMeuble(annonceId: string, body: DemandeMeublePayload) {
  return apiFetch<DemandeMeuble>(`/meubles/annonces/${annonceId}/demandes`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function listDemandesEnvoyees() {
  return apiFetch<DemandeMeuble[]>('/meubles/demandes/envoyees')
}

export function listDemandesRecues() {
  return apiFetch<DemandeMeuble[]>('/meubles/demandes/recues')
}

export function accepterDemandeMeuble(demandeId: string) {
  return apiFetch<DemandeMeuble>(`/meubles/demandes/${demandeId}/accepter`, {
    method: 'PATCH',
  })
}

export function refuserDemandeMeuble(demandeId: string) {
  return apiFetch<DemandeMeuble>(`/meubles/demandes/${demandeId}/refuser`, {
    method: 'PATCH',
  })
}

export function annulerDemandeMeuble(demandeId: string) {
  return apiFetch<DemandeMeuble>(`/meubles/demandes/${demandeId}/annuler`, {
    method: 'PATCH',
  })
}

export type MethodePaiement =
  | 'CARTE_BANCAIRE'
  | 'D17'
  | 'FLOUCI'
  | 'PAIEMENT_A_LA_LIVRAISON'

export type StatutPaiement = 'PAYE' | 'EN_ATTENTE_LIVRAISON' | 'ECHOU' | 'ANNULE'

export interface PaiementRequest {
  methode: MethodePaiement
  titulaireCarte?: string | null
  numeroCarte?: string | null
  expirationCarte?: string | null
  cvv?: string | null
  adresseLivraison?: string | null
}

export interface PaiementResponse {
  id: string
  annonceId: string
  annonceTitre: string
  annoncePhotoUrl: string | null
  vendeurId: string
  vendeurNom: string
  acheteurId: string
  acheteurNom: string
  montant: number
  methode: MethodePaiement
  referenceTransaction: string
  carteMasquee: string | null
  adresseLivraison: string | null
  statut: StatutPaiement
  datePaiement: string
}

export function payerAnnonceMeuble(annonceId: string, body: PaiementRequest) {
  return apiFetch<PaiementResponse>(`/meubles/annonces/${annonceId}/payer`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function listMesAchatsMeubles() {
  return apiFetch<PaiementResponse[]>('/meubles/paiements/achats')
}

export function listMesVentesMeubles() {
  return apiFetch<PaiementResponse[]>('/meubles/paiements/ventes')
}

export interface MessageMeuble {
  id: string
  annonceId: string
  annonceTitre: string
  expediteurId: string
  expediteurNom: string
  destinataireId: string
  destinataireNom: string
  contenu: string
  dateEnvoi: string
}

export interface DiscussionSummary {
  annonceId: string
  annonceTitre: string
  annoncePhotoUrl: string | null
  typeOffre: TypeOffre
  interlocuteurId: string
  interlocuteurNom: string
  dernierMessage: string
  dateDernierMessage: string
  jeSuisVendeur: boolean
}

export function envoyerMessageMeuble(
  annonceId: string,
  body: { destinataireId?: string; destinataireNom?: string; contenu: string },
) {
  return apiFetch<MessageMeuble>(`/meubles/annonces/${annonceId}/messages`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function listConversationMeuble(annonceId: string, interlocuteurId?: string) {
  const qs = interlocuteurId
    ? `?interlocuteurId=${encodeURIComponent(interlocuteurId)}`
    : ''
  return apiFetch<MessageMeuble[]>(`/meubles/annonces/${annonceId}/messages${qs}`)
}

export function listMesDiscussionsMeubles() {
  return apiFetch<DiscussionSummary[]>('/meubles/discussions')
}
