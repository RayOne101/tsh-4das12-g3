import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ArrowUpRight,
  BadgeCheck,
  CreditCard,
  Heart,
  Inbox,
  Loader2,
  LogIn,
  MapPin,
  MessageCircle,
  Package,
  Pencil,
  Plus,
  Search,
  Send,
  Sofa,
  Trash2,
  User,
} from 'lucide-react'
import { Modal } from '@/components/Modal'
import { EmptyState } from '@/components/ui'
import { Photo } from '@/components/Photo'
import { MyListingsInline } from '@/components/MyListingsInline'
import { MarketplaceFormModal } from '@/components/MarketplaceFormModal'
import { MarketplaceCheckoutModal } from '@/components/MarketplaceCheckoutModal'
import { MarketplaceChatBox } from '@/components/MarketplaceChatBox'
import { MyMarketplaceListings, type MarketplaceSpaceTab } from '@/components/MyMarketplaceListings'
import {
  USE_MOCKS,
  createDemandeMeuble,
  deleteAnnonceMeuble,
  getAnnonceMeuble,
  listAnnoncesMeubles,
  listDemandesEnvoyees,
  listDemandesRecues,
  listMesAchatsMeubles,
  listMesAnnoncesMeubles,
  listMesDiscussionsMeubles,
  listMesVentesMeubles,
  type AnnonceMeuble,
  type DemandeMeuble,
  type DiscussionSummary,
  type PaiementResponse,
} from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { useFavorites } from '@/lib/favorites'
import { furniture, TND, avatar } from '@/lib/data'
import { GOUVERNORATS_TUNISIE, fromAnnonceMeuble, type MarketplaceItem } from '@/lib/marketplace'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

const categories = ['Tout', 'Salon', 'Chambre', 'Bureau', 'Cuisine', 'Rangement', 'Électroménager', 'Déco']
const DEFAULT_MAX_PRICE = 2000

const mockItems: MarketplaceItem[] = furniture.map((item) => ({
  id: item.id,
  title: item.title,
  description: `Objet en ${item.condition.toLowerCase()}, disponible immédiatement à ${item.city} ou livraison via le service Transport.`,
  price: item.price,
  condition: item.condition,
  category: item.category,
  offerType: 'Vente',
  echangeContre: null,
  city: item.city,
  image: item.image,
  seller: item.seller,
  sellerVerified: true,
  posted: item.posted,
}))

export function Marketplace() {
  const { toast } = useToast()
  const { isAuthenticated, userId, session } = useAuth()
  const { favorites, toggleFavorite } = useFavorites()
  const [onlyFavorites, setOnlyFavorites] = useState(false)
  const [activeView, setActiveView] = useState<'catalog' | MarketplaceSpaceTab>('catalog')
  const [category, setCategory] = useState('Tout')
  const [query, setQuery] = useState('')
  const [condition, setCondition] = useState('Toutes')
  const [cityFilter, setCityFilter] = useState('Tous')
  const [maxPrice, setMaxPrice] = useState<number | null>(null)
  const [sort, setSort] = useState('Pertinence')
  const [cols, setCols] = useState<2 | 3 | 4>(3)
  const [selected, setSelected] = useState<MarketplaceItem | null>(null)

  const realMode = !USE_MOCKS
  const [realAnnonces, setRealAnnonces] = useState<AnnonceMeuble[]>([])
  const [myAnnonces, setMyAnnonces] = useState<AnnonceMeuble[]>([])
  const [demandesRecues, setDemandesRecues] = useState<DemandeMeuble[]>([])
  const [demandesEnvoyees, setDemandesEnvoyees] = useState<DemandeMeuble[]>([])
  const [discussions, setDiscussions] = useState<DiscussionSummary[]>([])
  const [achats, setAchats] = useState<PaiementResponse[]>([])
  const [ventes, setVentes] = useState<PaiementResponse[]>([])
  const [loadingCatalog, setLoadingCatalog] = useState(false)
  const [loadingMine, setLoadingMine] = useState(false)
  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState<AnnonceMeuble | null>(null)
  const [checkoutAnnonce, setCheckoutAnnonce] = useState<AnnonceMeuble | null>(null)
  const [showChatInDetail, setShowChatInDetail] = useState(false)
  const [showOfferInDetail, setShowOfferInDetail] = useState(false)
  const [demandeMessage, setDemandeMessage] = useState('')
  const [demandePrix, setDemandePrix] = useState('')
  const [sendingDemande, setSendingDemande] = useState(false)

  const currentUserSub = userId ?? session?.subject ?? null

  const loadRealData = useCallback(async () => {
    if (!realMode || !isAuthenticated) {
      setRealAnnonces([])
      setMyAnnonces([])
      setDemandesRecues([])
      setDemandesEnvoyees([])
      setDiscussions([])
      setAchats([])
      setVentes([])
      setSelected(null)
      setActiveView('catalog')
      return
    }
    setLoadingCatalog(true)
    setLoadingMine(true)
    try {
      const results = await Promise.allSettled([
        listAnnoncesMeubles(),
        listMesAnnoncesMeubles(),
        listDemandesRecues(),
        listDemandesEnvoyees(),
        listMesDiscussionsMeubles(),
        listMesAchatsMeubles(),
        listMesVentesMeubles(),
      ])
      const [allRes, mineRes, recuesRes, envoyeesRes, discRes, achRes, venRes] = results
      if (allRes.status === 'fulfilled') setRealAnnonces(allRes.value)
      if (mineRes.status === 'fulfilled') setMyAnnonces(mineRes.value)
      if (recuesRes.status === 'fulfilled') setDemandesRecues(recuesRes.value)
      if (envoyeesRes.status === 'fulfilled') setDemandesEnvoyees(envoyeesRes.value)
      if (discRes.status === 'fulfilled') setDiscussions(discRes.value)
      if (achRes.status === 'fulfilled') setAchats(achRes.value)
      if (venRes.status === 'fulfilled') setVentes(venRes.value)

      const firstFailed = results.find((r): r is PromiseRejectedResult => r.status === 'rejected')
      if (firstFailed) {
        const reason = firstFailed.reason
        toast(
          reason instanceof Error ? reason.message : 'Impossible de charger les annonces Marketplace',
          'error',
        )
      }
    } catch (err) {
      toast(
        err instanceof Error ? err.message : 'Impossible de charger les annonces Marketplace',
        'error',
      )
    } finally {
      setLoadingCatalog(false)
      setLoadingMine(false)
    }
  }, [realMode, isAuthenticated, toast])

  useEffect(() => {
    loadRealData()
  }, [loadRealData])

  const sourceItems = useMemo(() => {
    if (!realMode) return mockItems
    return realAnnonces
      .filter((a) => !currentUserSub || a.vendeurId !== currentUserSub)
      .map(fromAnnonceMeuble)
  }, [realMode, realAnnonces, currentUserSub])

  const sliderMax = useMemo(() => {
    const highest = sourceItems.reduce((acc, item) => Math.max(acc, item.price), 0)
    return Math.max(DEFAULT_MAX_PRICE, Math.ceil(highest / 50) * 50)
  }, [sourceItems])

  const effectiveMaxPrice = maxPrice ?? sliderMax

  const items = useMemo(() => {
    let list = sourceItems.filter((item) => {
      if (onlyFavorites && !favorites.includes(item.id)) return false
      if (category !== 'Tout' && item.category !== category) return false
      if (condition !== 'Toutes' && item.condition !== condition) return false
      if (cityFilter !== 'Tous' && item.city !== cityFilter) return false
      if (maxPrice !== null && item.price > maxPrice) return false
      if (query && !`${item.title} ${item.city} ${item.echangeContre ?? ''}`.toLowerCase().includes(query.toLowerCase())) return false
      return true
    })

    if (sort === 'Prix croissant') list = [...list].sort((a, b) => a.price - b.price)
    if (sort === 'Prix décroissant') list = [...list].sort((a, b) => b.price - a.price)
    return list
  }, [sourceItems, category, condition, cityFilter, maxPrice, query, sort, onlyFavorites, favorites])

  const activeCount =
    (onlyFavorites ? 1 : 0) +
    (category !== 'Tout' ? 1 : 0) +
    (condition !== 'Toutes' ? 1 : 0) +
    (cityFilter !== 'Tous' ? 1 : 0) +
    (maxPrice !== null && maxPrice < sliderMax ? 1 : 0) +
    (query ? 1 : 0)

  const openDetail = async (item: MarketplaceItem) => {
    setDemandeMessage('')
    setDemandePrix(item.offerType === 'Vente' ? String(item.price) : '')
    setShowChatInDetail(false)
    setShowOfferInDetail(false)
    setSelected(item)
    if (realMode) {
      try {
        const fresh = await getAnnonceMeuble(item.id)
        setSelected(fromAnnonceMeuble(fresh))
      } catch {
        // Keep snapshot if refresh fails
      }
    }
  }

  const handleSaved = () => {
    loadRealData()
  }

  const handleDeleteFromDetail = async (item: MarketplaceItem) => {
    if (!window.confirm(`Retirer l'annonce "${item.title}" ?`)) return
    try {
      await deleteAnnonceMeuble(item.id)
      toast('Annonce retirée', 'info')
      setSelected(null)
      loadRealData()
    } catch (err) {
      toast(
        err instanceof Error ? err.message : "Impossible de supprimer l'annonce",
        'error',
      )
    }
  }

  const handleSendDemande = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!selected) return
    if (!demandeMessage.trim()) {
      toast('Écrivez un message pour le vendeur.', 'error')
      return
    }
    const prixVal = demandePrix.trim() ? Number(demandePrix.replace(',', '.')) : null
    if (prixVal !== null && (Number.isNaN(prixVal) || prixVal < 0)) {
      toast('Le prix proposé doit être positif ou nul.', 'error')
      return
    }
    setSendingDemande(true)
    try {
      await createDemandeMeuble(selected.id, {
        prixPropose: prixVal,
        message: demandeMessage.trim(),
      })
      toast('Demande envoyée au vendeur !', 'success')
      setShowOfferInDetail(false)
      setDemandeMessage('')
      loadRealData()
    } catch (err) {
      toast(
        err instanceof Error ? err.message : "Impossible d'envoyer la demande",
        'error',
      )
    } finally {
      setSendingDemande(false)
    }
  }

  const canModifySelected =
    Boolean(selected?.raw) &&
    Boolean(currentUserSub) &&
    selected?.vendeurId === currentUserSub

  const canDeleteSelected = canModifySelected

  return (
    <>
      <section className="border-b border-ink/[0.07] bg-cream">
        <div className="mx-auto flex w-full max-w-[88rem] flex-wrap items-end justify-between gap-4 px-5 py-8 sm:px-8 lg:px-12">
          <div>
            <p className="eyebrow mb-2">Marketplace · meubles d’occasion</p>
            <h1 className="display text-[clamp(2.2rem,4.6vw,3.8rem)]">
              Meuble ton studio, <span className="font-serif italic text-clay-deep">pas ton budget.</span>
            </h1>
          </div>
          {realMode && (
            isAuthenticated ? (
              <button
                type="button"
                onClick={() => {
                  setEditing(null)
                  setFormOpen(true)
                }}
                className="btn-primary"
              >
                <Plus className="size-4" />
                Publier un meuble
              </button>
            ) : (
              <Link to="/connexion?returnTo=/meubles" className="btn-primary">
                <LogIn className="size-4" />
                Se connecter pour publier
              </Link>
            )
          )}
        </div>
      </section>

      <section className="mx-auto w-full max-w-[88rem] px-5 py-8 sm:px-8 lg:px-12">
        {realMode && !isAuthenticated ? (
          <div className="mx-auto max-w-xl rounded-[1.75rem] border border-ink/[0.08] bg-white p-8 text-center shadow-sm">
            <div className="mx-auto grid size-12 place-items-center rounded-2xl bg-clay-soft text-clay-deep">
              <LogIn className="size-5" />
            </div>
            <h2 className="mt-4 text-[20px] font-semibold tracking-[-0.02em]">
              Connecte-toi pour accéder au Marketplace
            </h2>
            <p className="mt-2 text-[13px] leading-relaxed text-ink-soft">
              Une fois connecté, tu verras les meubles publiés par la communauté et tu pourras acheter,
              discuter ou publier.
            </p>
            <Link to="/connexion?returnTo=/meubles" className="btn-primary mt-5 inline-flex">
              <LogIn className="size-4" />
              Se connecter
            </Link>
          </div>
        ) : (
        <div className="grid gap-8 lg:grid-cols-[17rem_1fr]">
          <aside className="hidden lg:block">
            <div className="sticky top-24 rounded-[1.6rem] border border-ink/[0.06] bg-white p-5">
              <div className="mb-5 flex items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <p className="text-[13px] font-semibold">Filtres</p>
                  {activeCount > 0 && (
                    <span className="rounded-full bg-clay-soft px-2 py-0.5 text-[10px] font-semibold text-clay-deep">
                      {activeCount}
                    </span>
                  )}
                </div>
                <span className="text-[11.5px] font-medium text-ink-soft">
                  <strong className="text-ink">{items.length}</strong> disponibles
                </span>
              </div>

              <div className="mb-5">
                <label className="flex cursor-pointer items-center justify-between rounded-2xl border border-ink/[0.08] bg-cream/60 px-3.5 py-2.5 transition hover:border-rust/30 hover:bg-cream">
                  <span className="flex items-center gap-2 text-[12.5px] font-semibold text-ink">
                    <Heart className={cn('size-4 transition-colors', onlyFavorites ? 'fill-rust text-rust' : 'text-ink-soft')} />
                    Mes favoris
                  </span>
                  <span className={cn('rounded-full px-2 py-0.5 text-[10.5px] font-bold shadow-xs', onlyFavorites ? 'bg-rust text-white' : 'bg-white text-ink-soft')}>
                    {favorites.filter((id) => sourceItems.find((f) => f.id === id)).length}
                  </span>
                  <input
                    type="checkbox"
                    checked={onlyFavorites}
                    onChange={(e) => setOnlyFavorites(e.target.checked)}
                    className="sr-only"
                  />
                </label>
              </div>

              <label className="field-label">Rechercher</label>
              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                <input
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Canapé, bureau…"
                  className="field pl-9"
                />
              </div>

              <p className="field-label mt-5">Catégorie</p>
              <div className="flex flex-wrap gap-1.5">
                {categories.map((value) => (
                  <button
                    key={value}
                    type="button"
                    onClick={() => setCategory(value)}
                    className={cn('chip', category === value && 'chip-active')}
                  >
                    {value}
                  </button>
                ))}
              </div>

              <p className="field-label mt-5">État</p>
              <select value={condition} onChange={(e) => setCondition(e.target.value)} className="field">
                {['Toutes', 'Neuf', 'Très bon état', 'Bon état'].map((value) => (
                  <option key={value}>{value}</option>
                ))}
              </select>

              <p className="field-label mt-5">Gouvernorat</p>
              <select value={cityFilter} onChange={(e) => setCityFilter(e.target.value)} className="field">
                <option value="Tous">Tous les gouvernorats</option>
                {GOUVERNORATS_TUNISIE.map((gov) => (
                  <option key={gov} value={gov}>
                    {gov}
                  </option>
                ))}
              </select>

              <div className="mt-5 flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-ink-soft">
                  Budget max
                </p>
                <span className="text-[12px] font-semibold text-clay-deep">{TND(effectiveMaxPrice)}</span>
              </div>
              <input
                type="range"
                min={0}
                max={sliderMax}
                step={10}
                value={effectiveMaxPrice}
                onChange={(e) => setMaxPrice(Number(e.target.value))}
                className="mt-2 w-full accent-[#d07a3b]"
              />

              <button
                type="button"
                onClick={() => {
                  setCategory('Tout')
                  setCondition('Toutes')
                  setCityFilter('Tous')
                  setQuery('')
                  setMaxPrice(null)
                  setOnlyFavorites(false)
                }}
                className="mt-5 w-full rounded-xl border border-ink/10 py-2.5 text-[12px] font-semibold text-ink-soft transition hover:border-ink/25 hover:text-ink"
              >
                Réinitialiser les filtres
              </button>
            </div>
          </aside>

          <div>
            <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
              <div className="flex flex-wrap items-center gap-2">
                {isAuthenticated && (
                  <button
                    type="button"
                    onClick={() =>
                      setActiveView((v) => (v === 'catalog' ? 'annonces' : 'catalog'))
                    }
                    className={cn(
                      'inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-[12px] font-semibold transition shadow-sm',
                      activeView === 'catalog'
                        ? 'border border-ink/10 bg-white text-ink hover:border-ink/25 hover:bg-cream'
                        : 'border border-ink/15 bg-cream text-ink hover:bg-white',
                    )}
                  >
                    <User className="size-3.5" />
                    {activeView === 'catalog' ? 'Mon espace Marketplace' : 'Retour aux meubles'}
                  </button>
                )}
                {isAuthenticated && realMode && (
                  <>
                    <button
                      type="button"
                      onClick={() =>
                        setActiveView((v) => (v === 'annonces' ? 'catalog' : 'annonces'))
                      }
                      className={cn(
                        'inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-[12px] font-semibold transition shadow-sm',
                        activeView === 'annonces'
                          ? 'bg-ink text-cream'
                          : 'border border-ink/10 bg-white text-ink-soft hover:border-ink/25 hover:bg-cream hover:text-ink',
                      )}
                    >
                      <Sofa className="size-3.5" />
                      Mes annonces ({myAnnonces.length})
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setActiveView((v) => (v === 'discussions' ? 'catalog' : 'discussions'))
                      }
                      className={cn(
                        'inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-[12px] font-semibold transition shadow-sm',
                        activeView === 'discussions'
                          ? 'bg-ink text-cream'
                          : 'border border-ink/10 bg-white text-ink-soft hover:border-ink/25 hover:bg-cream hover:text-ink',
                      )}
                    >
                      <MessageCircle className="size-3.5" />
                      Discussions ({discussions.length})
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setActiveView((v) => (v === 'demandes' ? 'catalog' : 'demandes'))
                      }
                      className={cn(
                        'inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-[12px] font-semibold transition shadow-sm',
                        activeView === 'demandes'
                          ? 'bg-ink text-cream'
                          : 'border border-ink/10 bg-white text-ink-soft hover:border-ink/25 hover:bg-cream hover:text-ink',
                      )}
                    >
                      <Inbox className="size-3.5" />
                      Demandes ({demandesRecues.length + demandesEnvoyees.length})
                      {demandesRecues.filter((d) => d.statut === 'EN_ATTENTE').length > 0 && (
                        <span className="rounded-full bg-clay px-1.5 py-0.5 text-[10px] font-bold text-white">
                          {demandesRecues.filter((d) => d.statut === 'EN_ATTENTE').length}
                        </span>
                      )}
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setActiveView((v) => (v === 'paiements' ? 'catalog' : 'paiements'))
                      }
                      className={cn(
                        'inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-[12px] font-semibold transition shadow-sm',
                        activeView === 'paiements'
                          ? 'bg-ink text-cream'
                          : 'border border-ink/10 bg-white text-ink-soft hover:border-ink/25 hover:bg-cream hover:text-ink',
                      )}
                    >
                      <CreditCard className="size-3.5" />
                      Paiements ({achats.length + ventes.length})
                    </button>
                  </>
                )}
                {realMode && isAuthenticated && (
                  <button
                    type="button"
                    onClick={() => {
                      setEditing(null)
                      setFormOpen(true)
                    }}
                    className="inline-flex items-center gap-1.5 rounded-full bg-clay px-3.5 py-1.5 text-[12px] font-semibold text-white transition hover:bg-clay-deep lg:hidden"
                  >
                    <Plus className="size-3.5" />
                    Publier
                  </button>
                )}
              </div>

              {activeView === 'catalog' && (
                <div className="flex flex-wrap items-center gap-2.5">
                  <div className="hidden items-center gap-1 rounded-full border border-ink/10 bg-white p-1 sm:flex">
                    <span className="pl-2.5 pr-1 text-[10px] font-semibold uppercase tracking-wider text-ink-soft">
                      Colonnes :
                    </span>
                    {([2, 3, 4] as const).map((n) => (
                      <button
                        key={n}
                        type="button"
                        onClick={() => setCols(n)}
                        className={cn(
                          'flex size-7 items-center justify-center rounded-full text-[11.5px] font-bold transition-colors',
                          cols === n ? 'bg-ink text-cream shadow-sm' : 'text-ink-soft hover:bg-cream hover:text-ink',
                        )}
                        title={`${n} cartes par ligne`}
                      >
                        {n}
                      </button>
                    ))}
                  </div>

                  <label className="flex items-center gap-2 text-[12.5px] text-ink-soft">
                    Trier par
                    <select
                      value={sort}
                      onChange={(e) => setSort(e.target.value)}
                      className="rounded-xl border border-ink/10 bg-white px-2.5 py-1.5 text-[12.5px] font-semibold text-ink focus:border-clay focus:outline-none"
                    >
                      {['Pertinence', 'Prix croissant', 'Prix décroissant'].map((value) => (
                        <option key={value}>{value}</option>
                      ))}
                    </select>
                  </label>
                </div>
              )}
            </div>

            {activeView !== 'catalog' ? (
              realMode ? (
                <MyMarketplaceListings
                  activeTab={activeView}
                  cols={cols}
                  items={myAnnonces}
                  demandesRecues={demandesRecues}
                  demandesEnvoyees={demandesEnvoyees}
                  discussions={discussions}
                  achats={achats}
                  ventes={ventes}
                  currentUserId={currentUserSub}
                  loading={loadingMine}
                  onCreate={() => {
                    setEditing(null)
                    setFormOpen(true)
                  }}
                  onEdit={(annonce) => {
                    setEditing(annonce)
                    setFormOpen(true)
                  }}
                  onInspect={(annonce) => openDetail(fromAnnonceMeuble(annonce))}
                  onChanged={() => loadRealData()}
                />
              ) : (
                <MyListingsInline category="meubles" />
              )
            ) : loadingCatalog ? (
              <div className="flex items-center justify-center gap-2 rounded-[1.5rem] border border-ink/[0.06] bg-white py-20 text-[13px] text-ink-soft">
                <Loader2 className="size-4 animate-spin" />
                Chargement des annonces...
              </div>
            ) : items.length === 0 ? (
              <EmptyState
                icon={<Package className="size-6" />}
                title={
                  sourceItems.length === 0
                    ? 'Aucune annonce publiée pour le moment'
                    : 'Rien dans cette catégorie'
                }
                description={
                  sourceItems.length === 0
                    ? "Aucun autre membre n'a encore publié d'annonce. Consulte « Mes annonces » pour voir et gérer les tiennes."
                    : 'Élargis ton budget ou retire un filtre. De nouveaux objets sont publiés chaque jour.'
                }
                action={
                  sourceItems.length === 0 && realMode && isAuthenticated ? (
                    <button
                      type="button"
                      onClick={() => {
                        setEditing(null)
                        setFormOpen(true)
                      }}
                      className="btn-ink btn-sm"
                    >
                      <Plus className="size-3.5" />
                      Publier une annonce
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() => {
                        setCategory('Tout')
                        setCondition('Toutes')
                        setCityFilter('Tous')
                        setQuery('')
                        setMaxPrice(null)
                        setOnlyFavorites(false)
                      }}
                      className="btn-ink btn-sm"
                    >
                      Réinitialiser
                    </button>
                  )
                }
              />
            ) : (
              <div
                className={cn(
                  'grid gap-4',
                  cols === 2 && 'grid-cols-2',
                  cols === 3 && 'grid-cols-2 lg:grid-cols-3',
                  cols === 4 && 'grid-cols-2 md:grid-cols-3 xl:grid-cols-4',
                )}
              >
                {items.map((item) => (
                  <article
                    key={item.id}
                    className="group overflow-hidden rounded-[1.5rem] border border-ink/[0.06] bg-white transition-all duration-500 hover:-translate-y-1 hover:shadow-lift"
                  >
                    <div className="relative p-2">
                      <button type="button" onClick={() => openDetail(item)} className="block w-full">
                        <Photo
                          src={item.image}
                          alt={item.title}
                          rounded="rounded-[1.15rem]"
                          className="aspect-[4/3.3]"
                          imgClassName="group-hover:scale-[1.04]"
                        />
                      </button>
                      <button
                        type="button"
                        onClick={() => toggleFavorite(item.id)}
                        aria-label="Ajouter aux favoris"
                        className={cn(
                          'absolute right-4 top-4 grid size-8 place-items-center rounded-full border backdrop-blur transition',
                          favorites.includes(item.id)
                            ? 'border-clay bg-clay text-ink'
                            : 'border-white/50 bg-white/85 text-ink hover:bg-white',
                        )}
                      >
                        <Heart className={cn('size-3.5', favorites.includes(item.id) && 'fill-ink')} />
                      </button>
                      <span className="absolute bottom-4 left-4 rounded-full bg-ink/90 px-2 py-1 text-[9.5px] font-semibold uppercase tracking-[0.08em] text-cream">
                        {item.condition}
                      </span>
                    </div>
                    <div className="px-3.5 pb-4 pt-1">
                      <p className="text-[9.5px] font-semibold uppercase tracking-[0.12em] text-ink-soft">
                        {item.category} · {item.offerType} · {item.city}
                      </p>
                      <h3 className="mt-1 line-clamp-2 min-h-[2.5rem] text-[13.5px] font-semibold leading-snug">
                        {item.title}
                      </h3>
                      <div className="mt-2 flex items-baseline">
                        <p className="text-[17px] font-semibold tracking-[-0.03em] text-clay-deep">
                          {item.offerType === 'Don'
                            ? 'Gratuit'
                            : item.offerType === 'Échange'
                              ? 'Échange'
                              : TND(item.price)}
                        </p>
                      </div>
                      {item.echangeContre && (
                        <p className="mt-1 truncate text-[11px] font-medium text-ink-soft">
                          Contre : <span className="text-ink">{item.echangeContre}</span>
                        </p>
                      )}
                      <div className="mt-3 flex items-center justify-between border-t border-ink/[0.07] pt-3">
                        <span className="inline-flex items-center gap-1 text-[10.5px] text-ink-soft">
                          {item.sellerVerified && <BadgeCheck className="size-3 text-sage" />}
                          {item.seller}
                        </span>
                        <button
                          type="button"
                          onClick={() => openDetail(item)}
                          className="inline-flex items-center gap-0.5 text-[10.5px] font-semibold text-ink transition hover:text-clay-deep"
                        >
                          Détail
                          <ArrowUpRight className="size-3" />
                        </button>
                      </div>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </div>
        </div>
        )}
      </section>

      <Modal open={Boolean(selected)} onClose={() => setSelected(null)} title={selected?.title ?? ''} size="lg">
        {selected && (
          <div className="grid gap-5 sm:grid-cols-[0.95fr_1.05fr]">
            <div>
              <Photo src={selected.image} alt={selected.title} className="aspect-[4/3]" rounded="rounded-[1.2rem]" />
              <div className="mt-3 rounded-xl bg-white p-3">
                <div className="flex items-center gap-2.5">
                  <img src={avatar(13)} alt="" className="size-9 rounded-full object-cover" />
                  <div>
                    <p className="text-[12.5px] font-semibold">{selected.seller}</p>
                    <p className="inline-flex items-center gap-1 text-[10.5px] text-sage">
                      {selected.sellerVerified ? (
                        <>
                          <BadgeCheck className="size-3" /> Profil vérifié (User)
                        </>
                      ) : (
                        <span className="text-ink-soft">Compte étudiant TSH</span>
                      )}
                    </p>
                  </div>
                </div>
              </div>
              <div className="mt-3 flex items-center gap-1 text-[11px] text-ink-soft">
                <MapPin className="size-3.5 text-clay" />
                {selected.city} · publié le {new Date(selected.posted).toLocaleDateString('fr-FR')}
              </div>
            </div>

            <div className="space-y-3">
              <span className="rounded-full bg-cream px-2.5 py-1 text-[10px] font-semibold uppercase tracking-[0.1em] text-ink-soft">
                {selected.condition} · {selected.category} · {selected.offerType}
              </span>
              <p className="text-[28px] font-semibold leading-none tracking-[-0.05em] text-clay-deep">
                {selected.offerType === 'Don'
                  ? 'Gratuit (Don)'
                  : selected.offerType === 'Échange'
                    ? selected.price > 0
                      ? `Échange (~${TND(selected.price)})`
                      : 'Échange'
                    : TND(selected.price)}
              </p>
              {selected.echangeContre && (
                <div className="rounded-xl bg-clay-soft/60 px-3.5 py-2 text-[12px] text-ink">
                  <span className="font-semibold text-clay-deep">Souhaité en échange : </span>
                  {selected.echangeContre}
                </div>
              )}
              <p className="text-[12.5px] leading-relaxed text-ink-soft">
                {selected.description ||
                  `Objet en ${selected.condition.toLowerCase()}, disponible immédiatement à ${selected.city}.`}
              </p>

              {realMode && !isAuthenticated ? (
                <div className="rounded-2xl border border-ink/[0.08] bg-white p-4 text-center">
                  <p className="text-[12px] text-ink-soft">
                    {selected.offerType === 'Vente'
                      ? 'Connectez-vous pour acheter ce meuble ou discuter avec le vendeur.'
                      : 'Connectez-vous pour démarrer une discussion avec le vendeur.'}
                  </p>
                  <Link
                    to="/connexion?returnTo=/meubles"
                    className="btn-primary mt-3 inline-flex w-full justify-center"
                  >
                    <LogIn className="size-4" />
                    Se connecter
                  </Link>
                </div>
              ) : canModifySelected || canDeleteSelected ? (
                <div className="flex flex-wrap gap-2 pt-2">
                  {canModifySelected && selected.raw && (
                    <button
                      type="button"
                      onClick={() => {
                        const raw = selected.raw!
                        setSelected(null)
                        setEditing(raw)
                        setFormOpen(true)
                      }}
                      className="btn-primary flex-1"
                    >
                      <Pencil className="size-4" />
                      Modifier
                    </button>
                  )}
                  {canDeleteSelected && (
                    <button
                      type="button"
                      onClick={() => handleDeleteFromDetail(selected)}
                      className="inline-flex flex-1 items-center justify-center gap-2 rounded-xl bg-rust-soft px-4 py-2.5 text-[12.5px] font-semibold text-rust transition hover:bg-rust hover:text-white"
                    >
                      <Trash2 className="size-4" />
                      Supprimer
                    </button>
                  )}
                </div>
              ) : realMode && selected.raw ? (
                <div className="space-y-3 pt-1">
                  <div className="flex flex-wrap gap-2">
                    {selected.raw.typeOffre === 'VENTE' && (
                      <button
                        type="button"
                        onClick={() => {
                          const raw = selected.raw!
                          setSelected(null)
                          setCheckoutAnnonce(raw)
                        }}
                        className="btn-primary flex-1"
                      >
                        <CreditCard className="size-4" />
                        Acheter maintenant ({TND(selected.price)})
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => setShowOfferInDetail((v) => !v)}
                      className={cn(
                        selected.raw.typeOffre === 'VENTE'
                          ? 'inline-flex items-center justify-center gap-1.5 rounded-xl border border-ink/15 bg-white px-4 py-2.5 text-[12.5px] font-semibold text-ink transition hover:border-ink/30'
                          : 'btn-primary w-full',
                        showOfferInDetail &&
                          selected.raw.typeOffre === 'VENTE' &&
                          'border-clay bg-clay-soft/50 text-clay-deep',
                      )}
                    >
                      <Send className="size-4" />
                      Demander
                    </button>
                  </div>

                  {showOfferInDetail && (
                    <form onSubmit={handleSendDemande} className="space-y-2 rounded-2xl border border-ink/[0.08] bg-white p-3">
                      {selected.raw.typeOffre === 'VENTE' && (
                        <input
                          type="number"
                          min={0}
                          step="any"
                          value={demandePrix}
                          onChange={(e) => setDemandePrix(e.target.value)}
                          placeholder="Prix proposé (DT, optionnel)"
                          className="field"
                        />
                      )}
                      <textarea
                        rows={2}
                        maxLength={1000}
                        required
                        value={demandeMessage}
                        onChange={(e) => setDemandeMessage(e.target.value)}
                        placeholder="Votre message de demande / réservation..."
                        className="field resize-none"
                      />
                      <button
                        type="submit"
                        disabled={sendingDemande}
                        className="btn-ink btn-sm w-full justify-center"
                      >
                        {sendingDemande && <Loader2 className="size-3.5 animate-spin" />}
                        Envoyer la demande
                      </button>
                    </form>
                  )}

                  <button
                    type="button"
                    onClick={() => setShowChatInDetail((v) => !v)}
                    className={cn(
                      'inline-flex w-full items-center justify-center gap-2 rounded-xl border px-3.5 py-2.5 text-[12px] font-semibold transition',
                      showChatInDetail
                        ? 'border-clay bg-clay-soft/40 text-clay-deep'
                        : 'border-ink/15 bg-white text-ink hover:border-ink/30 hover:bg-cream/50',
                    )}
                  >
                    <MessageCircle className="size-4" />
                    Discuter les détails avec {selected.seller}
                  </button>

                  {showChatInDetail && (
                    <MarketplaceChatBox
                      annonceId={selected.id}
                      annonceTitre={selected.title}
                      interlocuteurNom={selected.seller}
                      currentUserId={currentUserSub}
                      placeholder={
                        selected.raw.typeOffre === 'ECHANGE'
                          ? 'Propose ton objet en échange et tes disponibilités...'
                          : selected.raw.typeOffre === 'DON'
                            ? 'Demande quand venir récupérer ce meuble...'
                            : `Poser une question à ${selected.seller}...`
                      }
                      onMessageSent={loadRealData}
                    />
                  )}
                </div>
              ) : (
                <button
                  type="button"
                  onClick={() => {
                    toast('Message envoyé au vendeur', 'success')
                    setSelected(null)
                  }}
                  className="btn-primary w-full"
                >
                  <MessageCircle className="size-4" />
                  Contacter le vendeur
                </button>
              )}

              <p className="text-[10.5px] leading-relaxed text-ink-soft">
                Ne paie jamais avant d’avoir vérifié l’objet. Signale toute demande suspecte hors
                plateforme.
              </p>
            </div>
          </div>
        )}
      </Modal>

      <MarketplaceFormModal
        open={formOpen}
        initial={editing}
        onClose={() => {
          setFormOpen(false)
          setEditing(null)
        }}
        onSaved={handleSaved}
      />

      <MarketplaceCheckoutModal
        open={Boolean(checkoutAnnonce)}
        annonce={checkoutAnnonce}
        onClose={() => setCheckoutAnnonce(null)}
        onPaid={() => loadRealData()}
      />
    </>
  )
}
