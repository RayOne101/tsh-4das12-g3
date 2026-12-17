import type {
  AnnonceMeuble,
  CategorieMeuble,
  EtatMeuble,
  StatutMeuble,
  TypeOffre,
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
    image: a.photoUrl || categoryImage(a.categorie),
    seller: a.vendeurNom,
    sellerVerified: Boolean(a.vendeurVerifie),
    posted: a.datePublication,
    raw: a,
  }
}
