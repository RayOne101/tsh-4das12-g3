import {
  ApiError,
  type AnnonceMeuble,
  type CategorieMeuble,
  type EtatMeuble,
  type StatutMeuble,
  type TypeOffre,
} from './api'
import { photo } from './data'

export const CATEGORIE_OPTIONS: { value: CategorieMeuble; label: string }[] = [
  { value: 'SALON', label: 'Salon' },
  { value: 'CHAMBRE', label: 'Chambre' },
  { value: 'BUREAU', label: 'Bureau' },
  { value: 'CUISINE', label: 'Cuisine' },
  { value: 'RANGEMENT', label: 'Rangement' },
  { value: 'ELECTROMENAGER', label: 'Électroménager' },
  { value: 'DECO', label: 'Déco' },
]

export const TYPE_OFFRE_OPTIONS: { value: TypeOffre; label: string }[] = [
  { value: 'VENTE', label: 'Vente' },
  { value: 'DON', label: 'Don (gratuit)' },
  { value: 'ECHANGE', label: 'Échange' },
]

export const ETAT_OPTIONS: { value: EtatMeuble; label: string }[] = [
  { value: 'NEUF', label: 'Neuf' },
  { value: 'TRES_BON_ETAT', label: 'Très bon état' },
  { value: 'BON_ETAT', label: 'Bon état' },
]

export const GOUVERNORATS_TUNISIE: string[] = [
  'Ariana',
  'Béja',
  'Ben Arous',
  'Bizerte',
  'Gabès',
  'Gafsa',
  'Jendouba',
  'Kairouan',
  'Kasserine',
  'Kébili',
  'Le Kef',
  'Mahdia',
  'La Manouba',
  'Médenine',
  'Monastir',
  'Nabeul',
  'Sfax',
  'Sidi Bouzid',
  'Siliana',
  'Sousse',
  'Tataouine',
  'Tozeur',
  'Tunis',
  'Zaghouan',
]

export const STATUT_META: Record<StatutMeuble, { label: string; className: string }> = {
  ACTIVE: { label: 'Active', className: 'bg-sage-soft text-sage' },
  RESERVEE: { label: 'Réservée', className: 'bg-clay-soft text-clay-deep' },
  VENDUE: { label: 'Vendue', className: 'bg-ink/10 text-ink-soft' },
  RETIREE: { label: 'Retirée', className: 'bg-rust-soft text-rust' },
}

export function labelCategorie(value: CategorieMeuble): string {
  return CATEGORIE_OPTIONS.find((c) => c.value === value)?.label ?? value
}

export function labelEtat(value: EtatMeuble): string {
  return ETAT_OPTIONS.find((e) => e.value === value)?.label ?? value
}

export function labelTypeOffre(value: TypeOffre): string {
  if (value === 'DON') return 'Don'
  return TYPE_OFFRE_OPTIONS.find((t) => t.value === value)?.label ?? value
}

const CATEGORY_PHOTOS: Record<CategorieMeuble, string> = {
  SALON: photo('1555041469-a586c61ea9bc'),
  CHAMBRE: photo('1522771739844-6a9f6d5f14af'),
  BUREAU: photo('1532372320572-cda25653a26d'),
  CUISINE: photo('1577140913823-9a7f39e2f4f0'),
  RANGEMENT: photo('1594026112284-02bb6f3352fe'),
  ELECTROMENAGER: photo('1571175443880-49e1d25b2bc5'),
  DECO: photo('1507473885765-e6ed057f782c'),
}

export function categoryImage(categorie: CategorieMeuble): string {
  return CATEGORY_PHOTOS[categorie] ?? CATEGORY_PHOTOS.SALON
}

export interface MarketplaceItem {
  id: string
  vendeurId?: string
  title: string
  description: string
  price: number
  condition: string
  category: string
  offerType: string
  echangeContre: string | null
  city: string
  image: string
  seller: string
  sellerVerified: boolean
  posted: string
  raw?: AnnonceMeuble
}

const RAW_HTTP_MESSAGES = new Set([
  'bad request',
  'unauthorized',
  'forbidden',
  'not found',
  'method not allowed',
  'conflict',
  'payload too large',
  'unsupported media type',
  'unprocessable entity',
  'internal server error',
  'bad gateway',
  'service unavailable',
  'gateway timeout',
])

export function normalizePhotoUrl(
  url: string | null | undefined,
  categorie?: CategorieMeuble,
): string {
  const trimmed = url?.trim() ?? ''
  if (trimmed) {
    if (trimmed.startsWith('/tsh-marketplace/')) {
      return `http://localhost:9000${trimmed}`
    }
    if (trimmed.startsWith('http://minio:9000/')) {
      return trimmed.replace('http://minio:9000/', 'http://localhost:9000/')
    }
    if (trimmed.startsWith('https://minio:9000/')) {
      return trimmed.replace('https://minio:9000/', 'http://localhost:9000/')
    }
    return trimmed
  }
  return categorie ? categoryImage(categorie) : ''
}

export function marketplaceErrorMessage(err: unknown, fallback: string): string {
  if (err instanceof ApiError) {
    const fieldMessages = Object.values(err.fields)
      .map((v) => v?.trim())
      .filter(Boolean)
      .join(' · ')
    if (fieldMessages) return fieldMessages

    const msg = (err.message ?? '').trim()
    const isRawHttp =
      !msg ||
      /^API\s*\d{3}$/i.test(msg) ||
      RAW_HTTP_MESSAGES.has(msg.toLowerCase()) ||
      /whitelabel error|no static resource/i.test(msg)

    if (!isRawHttp && err.status !== undefined && err.status < 500) {
      return msg
    }
    switch (err.status) {
      case 400:
        return fallback || 'Vérifiez les informations saisies et réessayez.'
      case 401:
        return 'Votre session a expiré. Veuillez vous reconnecter.'
      case 403:
        return "Vous n'avez pas l'autorisation d'effectuer cette action."
      case 404:
        return 'Ressource ou service Marketplace introuvable. Vérifiez que le microservice Marketplace est bien démarré.'
      case 405:
        return 'Route Marketplace non supportée par le serveur démarré. Vérifiez que IntelliJ lance bien le projet tsh-4das12-g3.'
      case 409:
        return "Cette action n'est plus possible dans l'état actuel de l'annonce."
      case 413:
        return 'La photo est trop volumineuse (2 Mo maximum).'
      case 415:
        return 'Format de fichier non supporté (JPEG, PNG ou WebP).'
      case 500:
      case 502:
      case 503:
      case 504:
        return 'Le serveur Marketplace rencontre une erreur temporaire. Réessayez dans un instant.'
      default:
        return !isRawHttp ? msg : fallback
    }
  }
  if (err instanceof Error) {
    const msg = err.message.trim()
    if (/failed to fetch|networkerror|load failed|network request failed/i.test(msg)) {
      return 'Connexion au serveur Marketplace impossible. Vérifiez que le Gateway (8083) et Marketplace (8768) sont démarrés.'
    }
    if (/^API\s*\d{3}$/i.test(msg) || RAW_HTTP_MESSAGES.has(msg.toLowerCase())) {
      return fallback
    }
    return msg || fallback
  }
  return fallback
}

export function fromAnnonceMeuble(a: AnnonceMeuble): MarketplaceItem {
  return {
    id: a.id,
    vendeurId: a.vendeurId,
    title: a.titre,
    description: a.description?.trim() || '',
    price: Number(a.prix),
    condition: labelEtat(a.etat),
    category: labelCategorie(a.categorie),
    offerType: labelTypeOffre(a.typeOffre),
    echangeContre: a.echangeContre?.trim() || null,
    city: a.ville,
    image: normalizePhotoUrl(a.photoUrl, a.categorie),
    seller: a.vendeurNom,
    sellerVerified: Boolean(a.vendeurVerifie),
    posted: a.datePublication,
    raw: a,
  }
}
