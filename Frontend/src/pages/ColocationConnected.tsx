import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { LogIn, Plus, RefreshCw, SearchX, SlidersHorizontal, Sparkles, TriangleAlert } from 'lucide-react'
import { ColocationCard, type ContactState } from '@/components/ColocationCard'
import { ColocationListingModal } from '@/components/ColocationListingModal'
import { ColocationProfileModal } from '@/components/ColocationProfileModal'
import { ColocationRequestModal } from '@/components/ColocationRequestModal'
import { ColocationRequests } from '@/components/ColocationRequests'
import { MyColocationListings } from '@/components/MyColocationListings'
import { EmptyState, Skeleton } from '@/components/ui'
import { useAuth } from '@/lib/auth'
import {
  getAnnonceColoc,
  getProfilColoc,
  listAnnoncesColoc,
  listDemandesColoc,
  listMesAnnoncesColoc,
  listSuggestionsColoc,
  type AnnonceColoc,
  type DemandeColoc,
  type ProfilColoc,
  type SuggestionColoc,
  type TypeAnnonce,
} from '@/lib/colocation'
import { TND } from '@/lib/data'
import { loadTokens } from '@/lib/oidc'
import { cn } from '@/lib/utils'

type Tab = 'suggestions' | 'annonces' | 'demandes' | 'mes-annonces'

interface Data {
  profil: ProfilColoc | null
  suggestions: SuggestionColoc[]
  annonces: AnnonceColoc[]
  mesAnnonces: AnnonceColoc[]
  demandes: DemandeColoc[]
  /** Annonces citées par les demandes, y compris celles qui ne sont plus en ligne. */
  annoncesParId: Record<string, AnnonceColoc>
}

/** Le backend recalcule les suggestions en arrière-plan : on les relit après ce délai. */
const DELAI_SUGGESTIONS_MS = 2000

const NO_FILTERS = { ville: '', type: '' as TypeAnnonce | '', budget: '', meuble: false }

async function loadData(): Promise<Data> {
  const [profil, annonces, mesAnnonces, demandes] = await Promise.all([
    getProfilColoc(),
    listAnnoncesColoc(),
    listMesAnnoncesColoc(),
    listDemandesColoc(),
  ])
  const suggestions = profil ? await listSuggestionsColoc() : []
  const annoncesParId = Object.fromEntries([...annonces, ...mesAnnonces].map((a) => [a.id, a]))
  const missing = [...new Set(demandes.map((d) => d.annonceId))].filter((id) => !annoncesParId[id])
  for (const result of await Promise.allSettled(missing.map(getAnnonceColoc))) {
    if (result.status === 'fulfilled') annoncesParId[result.value.id] = result.value
  }
  return { profil, suggestions, annonces, mesAnnonces, demandes, annoncesParId }
}

/** Page colocation reliée au microservice (VITE_USE_MOCKS=false). */
export function ColocationConnected() {
  const { isAuthenticated } = useAuth()
  const userId = isAuthenticated ? (loadTokens()?.claims.sub ?? '') : ''
  const [data, setData] = useState<Data | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [refreshing, setRefreshing] = useState(false)
  const [tab, setTab] = useState<Tab>('suggestions')
  const [filters, setFilters] = useState(NO_FILTERS)
  const [profileOpen, setProfileOpen] = useState(false)
  const [listingOpen, setListingOpen] = useState(false)
  const [editing, setEditing] = useState<AnnonceColoc | null>(null)
  const [target, setTarget] = useState<AnnonceColoc | null>(null)
  const requestId = useRef(0)
  const timer = useRef<number>()

  const reload = useCallback(async () => {
    const id = ++requestId.current
    setRefreshing(true)
    try {
      const next = await loadData()
      if (id !== requestId.current) return
      setData(next)
      setError(null)
    } catch (err) {
      if (id !== requestId.current) return
      setError(err instanceof Error ? err.message : 'Le service Colocation ne répond pas.')
    } finally {
      if (id === requestId.current) setRefreshing(false)
    }
  }, [])

  /** Recharge tout de suite, puis après le recalcul des suggestions. */
  const reloadAfterChange = useCallback(() => {
    void reload()
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => void reload(), DELAI_SUGGESTIONS_MS)
  }, [reload])

  useEffect(() => {
    setData(null)
    setError(null)
    if (userId) void reload()
    return () => {
      requestId.current++
      window.clearTimeout(timer.current)
    }
  }, [userId, reload])

  const contactState = useCallback(
    (annonce: AnnonceColoc): ContactState => {
      if (annonce.utilisateurId === userId) return 'mine'
      const sent = data?.demandes.filter((d) => d.demandeurId === userId && d.annonceId === annonce.id) ?? []
      if (sent.some((d) => d.statut === 'ACCEPTEE')) return 'accepted'
      return sent.some((d) => d.statut === 'EN_ATTENTE') ? 'pending' : 'available'
    },
    [data, userId],
  )

  const cities = useMemo(
    () => [...new Set(data?.annonces.map((a) => a.ville) ?? [])].sort((a, b) => a.localeCompare(b, 'fr')),
    [data],
  )
  const filtered = useMemo(
    () =>
      (data?.annonces ?? []).filter(
        (a) =>
          (!filters.ville || a.ville === filters.ville) &&
          (!filters.type || a.typeAnnonce === filters.type) &&
          (!filters.budget || a.loyer <= Number(filters.budget)) &&
          (!filters.meuble || a.meuble),
      ),
    [data, filters],
  )
  const pending = data?.demandes.filter((d) => d.cibleId === userId && d.statut === 'EN_ATTENTE').length ?? 0

  const tabs: { id: Tab; label: string; count?: number }[] = [
    { id: 'suggestions', label: 'Pour toi' },
    { id: 'annonces', label: 'Toutes les annonces' },
    { id: 'demandes', label: 'Demandes', count: pending },
    { id: 'mes-annonces', label: 'Mes annonces' },
  ]

  return (
    <>
      <section className="border-b border-ink/[0.07] bg-cream">
        <div className="mx-auto flex w-full max-w-[88rem] flex-wrap items-end justify-between gap-4 px-5 py-8 sm:px-8 lg:px-12">
          <div>
            <p className="eyebrow mb-2">Colocation</p>
            <h1 className="display text-[clamp(2.2rem,4.6vw,3.8rem)]">
              Trouve ta colocation <span className="font-serif italic text-clay-deep">idéale.</span>
            </h1>
          </div>
          {isAuthenticated && (
            <div className="flex flex-wrap gap-2">
              <button type="button" onClick={() => setProfileOpen(true)} disabled={!data} className="btn-ghost">
                <SlidersHorizontal className="size-4" /> Mes critères
              </button>
              <button type="button" onClick={() => setListingOpen(true)} disabled={!data} className="btn-primary">
                <Plus className="size-4" /> Publier une annonce
              </button>
            </div>
          )}
        </div>
      </section>

      <section className="mx-auto w-full max-w-[88rem] px-5 py-8 sm:px-8 lg:px-12">
        {!isAuthenticated ? (
          <EmptyState
            icon={<LogIn className="size-6" />}
            title="Connecte-toi pour voir les colocations"
            description="Tu pourras consulter les annonces, voir ta compatibilité et envoyer des demandes."
            action={
              <Link to="/connexion?returnTo=/colocation" className="btn-primary">
                Se connecter
              </Link>
            }
          />
        ) : (
          <>
            <div className="mb-6 flex items-center justify-between gap-3">
              <div className="no-scrollbar flex min-w-0 gap-1.5 overflow-x-auto" role="group" aria-label="Rubriques">
                {tabs.map(({ id, label, count }) => (
                  <button
                    key={id}
                    type="button"
                    aria-pressed={tab === id}
                    onClick={() => setTab(id)}
                    className={cn('chip shrink-0', tab === id && 'chip-active')}
                  >
                    {label}
                    {Boolean(count) && (
                      <span className="ml-1.5 rounded-full bg-clay px-1.5 text-[11px] font-semibold text-white">
                        {count}
                      </span>
                    )}
                  </button>
                ))}
              </div>
              <button
                type="button"
                onClick={() => void reload()}
                disabled={refreshing}
                aria-label="Actualiser"
                title="Actualiser"
                className="grid size-9 shrink-0 place-items-center rounded-full border border-ink/10 bg-white text-ink-soft transition hover:text-ink"
              >
                <RefreshCw className={cn('size-4', refreshing && 'animate-spin')} />
              </button>
            </div>

            {error && (
              <div role="alert" className="mb-6 flex items-center gap-3 rounded-2xl bg-rust-soft px-4 py-3 text-[13px] text-rust">
                <TriangleAlert className="size-4 shrink-0" />
                <p className="flex-1">Chargement impossible : {error}</p>
                <button type="button" onClick={() => void reload()} className="font-semibold underline">
                  Réessayer
                </button>
              </div>
            )}

            {!data ? (
              !error && (
                <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                  {[0, 1, 2].map((i) => (
                    <Skeleton key={i} className="h-60" />
                  ))}
                </div>
              )
            ) : (
              <>
                {tab === 'suggestions' && (
                  <Suggestions data={data} contactState={contactState} onContact={setTarget} onEditProfile={() => setProfileOpen(true)} />
                )}

                {tab === 'annonces' && (
                  <>
                    <div className="mb-6 flex flex-wrap items-end gap-3">
                      <label>
                        <span className="field-label">Ville</span>
                        <select value={filters.ville} onChange={(e) => setFilters({ ...filters, ville: e.target.value })} className="field">
                          <option value="">Toutes</option>
                          {cities.map((ville) => (
                            <option key={ville}>{ville}</option>
                          ))}
                        </select>
                      </label>
                      <label>
                        <span className="field-label">Type</span>
                        <select
                          value={filters.type}
                          onChange={(e) => setFilters({ ...filters, type: e.target.value as TypeAnnonce | '' })}
                          className="field"
                        >
                          <option value="">Tous</option>
                          <option value="PROPOSE_LOGEMENT">Propose un logement</option>
                          <option value="CHERCHE_LOGEMENT">Cherche un logement</option>
                        </select>
                      </label>
                      <label>
                        <span className="field-label">Montant maximum (DT)</span>
                        <input
                          type="number"
                          min="0"
                          value={filters.budget}
                          onChange={(e) => setFilters({ ...filters, budget: e.target.value })}
                          className="field"
                        />
                      </label>
                      <label className="flex cursor-pointer items-center gap-2 py-3 text-[13px]">
                        <input
                          type="checkbox"
                          checked={filters.meuble}
                          onChange={(e) => setFilters({ ...filters, meuble: e.target.checked })}
                          className="size-4 accent-ink"
                        />
                        Meublé
                      </label>
                    </div>
                    {filtered.length === 0 ? (
                      <EmptyState
                        icon={<SearchX className="size-6" />}
                        title="Aucune annonce trouvée"
                        description="Change les filtres, ou publie la première annonce."
                        action={
                          <button type="button" onClick={() => setFilters(NO_FILTERS)} className="btn-ink btn-sm">
                            Effacer les filtres
                          </button>
                        }
                      />
                    ) : (
                      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                        {filtered.map((annonce) => (
                          <ColocationCard
                            key={annonce.id}
                            annonce={annonce}
                            contact={contactState(annonce)}
                            onContact={() => setTarget(annonce)}
                          />
                        ))}
                      </div>
                    )}
                  </>
                )}

                {tab === 'demandes' && (
                  <ColocationRequests
                    demandes={data.demandes}
                    annonces={data.annoncesParId}
                    userId={userId}
                    onChanged={reloadAfterChange}
                  />
                )}

                {tab === 'mes-annonces' && (
                  <MyColocationListings
                    annonces={data.mesAnnonces}
                    onCreate={() => setListingOpen(true)}
                    onEdit={setEditing}
                    onChanged={reloadAfterChange}
                  />
                )}
              </>
            )}
          </>
        )}
      </section>

      <ColocationProfileModal
        open={profileOpen}
        profil={data?.profil ?? null}
        onClose={() => setProfileOpen(false)}
        onSaved={() => {
          setProfileOpen(false)
          setTab('suggestions')
          reloadAfterChange()
        }}
      />
      <ColocationListingModal
        open={listingOpen || Boolean(editing)}
        annonce={editing}
        onClose={() => {
          setListingOpen(false)
          setEditing(null)
        }}
        onSaved={() => {
          setListingOpen(false)
          setEditing(null)
          setTab('mes-annonces')
          reloadAfterChange()
        }}
      />
      <ColocationRequestModal
        annonce={target}
        onClose={() => setTarget(null)}
        onSent={() => {
          setTarget(null)
          setTab('demandes')
          reloadAfterChange()
        }}
      />
    </>
  )
}

function Suggestions({
  data,
  contactState,
  onContact,
  onEditProfile,
}: {
  data: Data
  contactState: (annonce: AnnonceColoc) => ContactState
  onContact: (annonce: AnnonceColoc) => void
  onEditProfile: () => void
}) {
  if (!data.profil) {
    return (
      <EmptyState
        icon={<Sparkles className="size-6" />}
        title="Dis-nous ce que tu cherches"
        description="Indique ta ville, ton budget et tes habitudes : on te montre les annonces les plus compatibles."
        action={
          <button type="button" onClick={onEditProfile} className="btn-primary">
            Remplir mes critères
          </button>
        }
      />
    )
  }
  if (data.suggestions.length === 0) {
    return (
      <EmptyState
        icon={<SearchX className="size-6" />}
        title="Aucune annonce compatible pour l'instant"
        description={`On cherche à ${data.profil.ville}, jusqu'à ${TND(data.profil.budgetMax)} par mois. Les nouvelles annonces apparaîtront ici.`}
        action={
          <button type="button" onClick={onEditProfile} className="btn-ink btn-sm">
            Modifier mes critères
          </button>
        }
      />
    )
  }
  return (
    <>
      <p className="mb-4 text-[13px] text-ink-soft">
        Annonces compatibles avec tes critères : {data.profil.ville}, jusqu'à {TND(data.profil.budgetMax)} par mois.
      </p>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {data.suggestions.map(({ annonce, score, criteresCompatibles }) => (
          <ColocationCard
            key={annonce.id}
            annonce={annonce}
            score={score}
            criteres={criteresCompatibles}
            contact={contactState(annonce)}
            onContact={() => onContact(annonce)}
          />
        ))}
      </div>
    </>
  )
}
