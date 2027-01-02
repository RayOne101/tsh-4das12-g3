import { useState } from 'react'
import {
  ArrowUpRight,
  Check,
  CreditCard,
  Inbox,
  Loader2,
  MessageCircle,
  Package,
  Pencil,
  Plus,
  Send,
  Sofa,
  Trash2,
  X,
} from 'lucide-react'
import { MarketplaceChatBox } from '@/components/MarketplaceChatBox'
import { Photo } from '@/components/Photo'
import {
  accepterDemandeMeuble,
  annulerDemandeMeuble,
  deleteAnnonceMeuble,
  refuserDemandeMeuble,
  updateAnnonceMeubleStatut,
  type AnnonceMeuble,
  type DemandeMeuble,
  type DiscussionSummary,
  type PaiementResponse,
  type StatutDemande,
  type StatutMeuble,
  type StatutPaiement,
} from '@/lib/api'
import { TND } from '@/lib/data'
import {
  STATUT_META,
  labelCategorie,
  labelEtat,
  labelTypeOffre,
  marketplaceErrorMessage,
  normalizePhotoUrl,
} from '@/lib/marketplace'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

export type MarketplaceSpaceTab = 'annonces' | 'discussions' | 'demandes' | 'paiements'

interface MyMarketplaceListingsProps {
  activeTab: MarketplaceSpaceTab
  cols?: 2 | 3 | 4
  items: AnnonceMeuble[]
  demandesRecues: DemandeMeuble[]
  demandesEnvoyees: DemandeMeuble[]
  discussions: DiscussionSummary[]
  achats: PaiementResponse[]
  ventes: PaiementResponse[]
  currentUserId: string | null
  loading: boolean
  onCreate: () => void
  onEdit: (annonce: AnnonceMeuble) => void
  onInspect: (annonce: AnnonceMeuble) => void
  onChanged: () => void
}

const DEMANDE_META: Record<StatutDemande, { label: string; className: string }> = {
  EN_ATTENTE: { label: 'En attente', className: 'bg-clay-soft text-clay-deep' },
  ACCEPTEE: { label: 'Acceptée', className: 'bg-sage-soft text-sage' },
  REFUSEE: { label: 'Refusée', className: 'bg-rust-soft text-rust' },
  ANNULEE: { label: 'Annulée', className: 'bg-ink/10 text-ink-soft' },
}

const PAIEMENT_META: Record<StatutPaiement, { label: string; className: string }> = {
  PAYE: { label: 'Payé', className: 'bg-sage-soft text-sage' },
  EN_ATTENTE_LIVRAISON: { label: 'À la livraison', className: 'bg-clay-soft text-clay-deep' },
  ECHOU: { label: 'Échoué', className: 'bg-rust-soft text-rust' },
  ANNULE: { label: 'Annulé', className: 'bg-ink/10 text-ink-soft' },
}

const TAB_HEADER: Record<MarketplaceSpaceTab, { title: string; icon: React.ElementType }> = {
  annonces: { title: 'Mes annonces meubles', icon: Sofa },
  discussions: { title: 'Mes discussions', icon: MessageCircle },
  demandes: { title: 'Demandes & offres', icon: Inbox },
  paiements: { title: 'Historique des paiements', icon: CreditCard },
}

export function MyMarketplaceListings({
  activeTab,
  cols = 3,
  items,
  demandesRecues,
  demandesEnvoyees,
  discussions,
  achats,
  ventes,
  currentUserId,
  loading,
  onCreate,
  onEdit,
  onInspect,
  onChanged,
}: MyMarketplaceListingsProps) {
  const { toast } = useToast()
  const [busyId, setBusyId] = useState<string | null>(null)
  const [activeThread, setActiveThread] = useState<DiscussionSummary | null>(null)

  const achatsPayes = achats.filter((p) => p.statut === 'PAYE')
  const ventesPayees = ventes.filter((p) => p.statut === 'PAYE')
  const totalPaye = achatsPayes.reduce((sum, p) => sum + Number(p.montant), 0)
  const totalVentes = ventesPayees.reduce((sum, p) => sum + Number(p.montant), 0)
  const HeaderIcon = TAB_HEADER[activeTab].icon

  const handleStatusChange = async (
    annonce: AnnonceMeuble,
    statut: Exclude<StatutMeuble, 'RETIREE'>,
  ) => {
    setBusyId(annonce.id)
    try {
      await updateAnnonceMeubleStatut(annonce.id, statut)
      toast(`Statut mis à jour : ${STATUT_META[statut].label}`, 'success')
      onChanged()
    } catch (err) {
      toast(
        marketplaceErrorMessage(err, 'Impossible de changer le statut.'),
        'error',
      )
    } finally {
      setBusyId(null)
    }
  }

  const handleDelete = async (annonce: AnnonceMeuble) => {
    if (!window.confirm(`Retirer l'annonce "${annonce.titre}" ?`)) return
    setBusyId(annonce.id)
    try {
      await deleteAnnonceMeuble(annonce.id)
      toast('Annonce retirée', 'info')
      onChanged()
    } catch (err) {
      toast(
        marketplaceErrorMessage(err, "Impossible de supprimer l'annonce."),
        'error',
      )
    } finally {
      setBusyId(null)
    }
  }

  const handleDemandeAction = async (
    id: string,
    action: 'accepter' | 'refuser' | 'annuler',
  ) => {
    setBusyId(id)
    try {
      if (action === 'accepter') {
        await accepterDemandeMeuble(id)
        toast('Demande acceptée — annonce marquée Réservée', 'success')
      } else if (action === 'refuser') {
        await refuserDemandeMeuble(id)
        toast('Demande refusée', 'info')
      } else {
        await annulerDemandeMeuble(id)
        toast('Demande annulée', 'info')
      }
      onChanged()
    } catch (err) {
      toast(
        marketplaceErrorMessage(err, 'Action impossible sur la demande.'),
        'error',
      )
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="rounded-[1.5rem] border border-ink/[0.08] bg-white">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-ink/[0.06] px-5 py-3.5">
        <div className="flex items-center gap-2">
          <HeaderIcon className="size-4 text-ink-soft" />
          <p className="text-[13.5px] font-semibold text-ink">{TAB_HEADER[activeTab].title}</p>
        </div>

        <button
          type="button"
          onClick={onCreate}
          className="inline-flex items-center gap-1.5 rounded-xl bg-clay px-3 py-1.5 text-[11.5px] font-semibold text-white transition hover:bg-clay-deep"
        >
          <Plus className="size-3.5" />
          Nouvelle annonce
        </button>
      </div>

      {loading ? (
        <div className="flex items-center justify-center gap-2 px-6 py-12 text-[13px] text-ink-soft">
          <Loader2 className="size-4 animate-spin" />
          Chargement...
        </div>
      ) : activeTab === 'annonces' ? (
        items.length === 0 ? (
          <div className="flex flex-col items-center gap-3 px-6 py-10 text-center">
            <Package className="size-8 text-ink-soft/40" />
            <p className="text-[13px] font-semibold text-ink">
              Vous n'avez encore publié aucune annonce
            </p>
            <p className="text-[11.5px] text-ink-soft">
              Publiez votre premier meuble en quelques secondes (enregistré en base PostgreSQL).
            </p>
            <button type="button" onClick={onCreate} className="btn-ink btn-sm mt-1">
              <Plus className="size-3.5" />
              Publier un meuble
            </button>
          </div>
        ) : (
          <div
            className={cn(
              'grid gap-4 p-4',
              cols === 2 && 'grid-cols-1 sm:grid-cols-2',
              cols === 3 && 'grid-cols-1 sm:grid-cols-2 lg:grid-cols-3',
              cols === 4 && 'grid-cols-1 sm:grid-cols-2 md:grid-cols-3 xl:grid-cols-4',
            )}
          >
            {items.map((item) => {
              const status = STATUT_META[item.statut]
              const busy = busyId === item.id
              return (
                <article
                  key={item.id}
                  className="group overflow-hidden rounded-[1.5rem] border border-ink/[0.06] bg-white transition-all duration-500 hover:-translate-y-1 hover:shadow-lift"
                >
                  <div className="relative p-2">
                    <button
                      type="button"
                      onClick={() => onInspect(item)}
                      className="block w-full"
                    >
                      <Photo
                        src={normalizePhotoUrl(item.photoUrl, item.categorie)}
                        alt={item.titre}
                        rounded="rounded-[1.15rem]"
                        className="aspect-[4/3.3]"
                        imgClassName="group-hover:scale-[1.04]"
                      />
                    </button>
                    <span
                      className={cn(
                        'absolute right-4 top-4 rounded-full px-2.5 py-1 text-[9.5px] font-semibold uppercase tracking-[0.06em] shadow-xs',
                        status.className,
                      )}
                    >
                      {status.label}
                    </span>
                    <span className="absolute bottom-4 left-4 rounded-full bg-ink/90 px-2 py-1 text-[9.5px] font-semibold uppercase tracking-[0.08em] text-cream">
                      {labelEtat(item.etat)}
                    </span>
                  </div>

                  <div className="px-3.5 pb-4 pt-1">
                    <p className="text-[9.5px] font-semibold uppercase tracking-[0.12em] text-ink-soft">
                      {labelCategorie(item.categorie)} · {labelTypeOffre(item.typeOffre)} ·{' '}
                      {item.ville}
                    </p>
                    <h3 className="mt-1 line-clamp-2 min-h-[2.5rem] text-[13.5px] font-semibold leading-snug">
                      {item.titre}
                    </h3>
                    <div className="mt-2 flex items-baseline">
                      <p className="text-[17px] font-semibold tracking-[-0.03em] text-clay-deep">
                        {item.typeOffre === 'DON'
                          ? 'Gratuit'
                          : item.typeOffre === 'ECHANGE'
                            ? 'Échange'
                            : TND(Number(item.prix))}
                      </p>
                    </div>
                    {item.echangeContre && (
                      <p className="mt-1 truncate text-[11px] font-medium text-ink-soft">
                        Contre : <span className="text-ink">{item.echangeContre}</span>
                      </p>
                    )}

                    <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-ink/[0.07] pt-3">
                      <select
                        aria-label={`Statut de ${item.titre}`}
                        disabled={busy}
                        value={item.statut}
                        onChange={(e) =>
                          handleStatusChange(
                            item,
                            e.target.value as Exclude<StatutMeuble, 'RETIREE'>,
                          )
                        }
                        className="rounded-xl border border-ink/10 bg-cream/60 px-2.5 py-1 text-[11px] font-semibold text-ink focus:border-clay focus:outline-none disabled:opacity-50"
                      >
                        <option value="ACTIVE">Active</option>
                        <option value="RESERVEE">Réservée</option>
                        <option value="VENDUE">Vendue</option>
                      </select>

                      <div className="flex items-center gap-0.5">
                        <button
                          type="button"
                          title="Détail"
                          onClick={() => onInspect(item)}
                          className="grid size-7 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
                        >
                          <ArrowUpRight className="size-3.5" />
                        </button>
                        <button
                          type="button"
                          title="Modifier"
                          onClick={() => onEdit(item)}
                          className="grid size-7 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
                        >
                          <Pencil className="size-3.5" />
                        </button>
                        <button
                          type="button"
                          title="Supprimer"
                          disabled={busy}
                          onClick={() => handleDelete(item)}
                          className="grid size-7 place-items-center rounded-full text-rust/60 transition hover:bg-rust-soft hover:text-rust disabled:opacity-40"
                        >
                          {busy ? (
                            <Loader2 className="size-3.5 animate-spin" />
                          ) : (
                            <Trash2 className="size-3.5" />
                          )}
                        </button>
                      </div>
                    </div>
                  </div>
                </article>
              )
            })}
          </div>
        )
      ) : activeTab === 'discussions' ? (
        discussions.length === 0 ? (
          <div className="flex flex-col items-center gap-2 px-6 py-10 text-center">
            <MessageCircle className="size-8 text-ink-soft/40" />
            <p className="text-[13px] font-semibold text-ink">Aucune discussion pour le moment</p>
            <p className="text-[11.5px] text-ink-soft">
              Les échanges de messages (dons, échanges ou questions) apparaîtront ici.
            </p>
          </div>
        ) : (
          <div className="grid gap-4 p-4 lg:grid-cols-[0.95fr_1.05fr]">
            <div className="divide-y divide-ink/[0.06] rounded-2xl border border-ink/[0.08]">
              {discussions.map((thread) => {
                const selectedThread =
                  activeThread?.annonceId === thread.annonceId &&
                  activeThread?.interlocuteurId === thread.interlocuteurId
                return (
                  <button
                    key={`${thread.annonceId}-${thread.interlocuteurId}`}
                    type="button"
                    onClick={() => setActiveThread(thread)}
                    className={cn(
                      'flex w-full items-start gap-3 p-3.5 text-left transition hover:bg-cream/50',
                      selectedThread && 'bg-clay-soft/40',
                    )}
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="truncate text-[12.5px] font-semibold text-ink">
                          {thread.interlocuteurNom}
                        </span>
                        <span className="rounded-full bg-cream px-2 py-0.5 text-[9.5px] font-semibold text-ink-soft">
                          {thread.jeSuisVendeur ? 'Vendeur' : 'Acheteur'} ·{' '}
                          {labelTypeOffre(thread.typeOffre)}
                        </span>
                      </div>
                      <p className="mt-0.5 truncate text-[11px] font-medium text-clay-deep">
                        {thread.annonceTitre}
                      </p>
                      <p className="mt-0.5 truncate text-[11.5px] text-ink-soft">
                        {thread.dernierMessage}
                      </p>
                    </div>
                  </button>
                )
              })}
            </div>

            <div>
              {activeThread ? (
                <MarketplaceChatBox
                  annonceId={activeThread.annonceId}
                  annonceTitre={activeThread.annonceTitre}
                  interlocuteurId={
                    activeThread.jeSuisVendeur ? activeThread.interlocuteurId : undefined
                  }
                  interlocuteurNom={activeThread.interlocuteurNom}
                  currentUserId={currentUserId}
                  onMessageSent={onChanged}
                />
              ) : (
                <div className="flex h-full min-h-[12rem] items-center justify-center rounded-2xl border border-dashed border-ink/15 p-6 text-center text-[12.5px] text-ink-soft">
                  Sélectionne une discussion à gauche pour lire et répondre.
                </div>
              )}
            </div>
          </div>
        )
      ) : activeTab === 'demandes' ? (
        demandesRecues.length === 0 && demandesEnvoyees.length === 0 ? (
          <div className="flex flex-col items-center gap-2 px-6 py-10 text-center">
            <Send className="size-8 text-ink-soft/40" />
            <p className="text-[13px] font-semibold text-ink">Aucune demande</p>
          </div>
        ) : (
          <div className="space-y-4 p-4">
            <div>
              <p className="mb-2 text-[11.5px] font-semibold uppercase tracking-wider text-ink-soft">
                Demandes reçues ({demandesRecues.length})
              </p>
              {demandesRecues.length === 0 ? (
                <p className="text-[12px] text-ink-soft">Aucune demande reçue.</p>
              ) : (
                <div className="divide-y divide-ink/[0.06] rounded-2xl border border-ink/[0.08]">
                  {demandesRecues.map((d) => {
                    const meta = DEMANDE_META[d.statut]
                    const busy = busyId === d.id
                    return (
                      <div
                        key={d.id}
                        className="flex flex-wrap items-center justify-between gap-3 p-3.5 sm:flex-nowrap"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className={cn('rounded-full px-2 py-0.5 text-[9.5px] font-semibold', meta.className)}>
                              {meta.label}
                            </span>
                            <span className="text-[11px] font-semibold text-ink">{d.annonceTitre}</span>
                            {d.prixPropose !== null && (
                              <span className="text-[11px] font-semibold text-clay-deep">
                                · Offre : {TND(Number(d.prixPropose))}
                              </span>
                            )}
                          </div>
                          <p className="mt-1 text-[12px] text-ink">{d.message}</p>
                          <p className="mt-0.5 text-[10.5px] text-ink-soft">
                            De <strong>{d.demandeurNom}</strong> ·{' '}
                            {new Date(d.dateCreation).toLocaleString('fr-FR')}
                          </p>
                        </div>

                        {d.statut === 'EN_ATTENTE' && (
                          <div className="flex shrink-0 items-center gap-1.5">
                            <button
                              type="button"
                              disabled={busy}
                              onClick={() => handleDemandeAction(d.id, 'accepter')}
                              className="inline-flex items-center gap-1 rounded-xl bg-sage-soft px-3 py-1.5 text-[11.5px] font-semibold text-sage transition hover:bg-sage hover:text-white disabled:opacity-50"
                            >
                              <Check className="size-3.5" />
                              Accepter
                            </button>
                            <button
                              type="button"
                              disabled={busy}
                              onClick={() => handleDemandeAction(d.id, 'refuser')}
                              className="inline-flex items-center gap-1 rounded-xl bg-rust-soft px-3 py-1.5 text-[11.5px] font-semibold text-rust transition hover:bg-rust hover:text-white disabled:opacity-50"
                            >
                              <X className="size-3.5" />
                              Refuser
                            </button>
                          </div>
                        )}
                      </div>
                    )
                  })}
                </div>
              )}
            </div>

            <div>
              <p className="mb-2 text-[11.5px] font-semibold uppercase tracking-wider text-ink-soft">
                Mes offres envoyées ({demandesEnvoyees.length})
              </p>
              {demandesEnvoyees.length === 0 ? (
                <p className="text-[12px] text-ink-soft">Aucune offre envoyée.</p>
              ) : (
                <div className="divide-y divide-ink/[0.06] rounded-2xl border border-ink/[0.08]">
                  {demandesEnvoyees.map((d) => {
                    const meta = DEMANDE_META[d.statut]
                    const busy = busyId === d.id
                    return (
                      <div
                        key={d.id}
                        className="flex flex-wrap items-center justify-between gap-3 p-3.5 sm:flex-nowrap"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className={cn('rounded-full px-2 py-0.5 text-[9.5px] font-semibold', meta.className)}>
                              {meta.label}
                            </span>
                            <span className="text-[11px] font-semibold text-ink">{d.annonceTitre}</span>
                            {d.prixPropose !== null && (
                              <span className="text-[11px] font-semibold text-clay-deep">
                                · Offre : {TND(Number(d.prixPropose))}
                              </span>
                            )}
                          </div>
                          <p className="mt-1 text-[12px] text-ink">{d.message}</p>
                          <p className="mt-0.5 text-[10.5px] text-ink-soft">
                            Vendeur : <strong>{d.vendeurNom}</strong> ·{' '}
                            {new Date(d.dateCreation).toLocaleString('fr-FR')}
                          </p>
                        </div>

                        {d.statut === 'EN_ATTENTE' && (
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => handleDemandeAction(d.id, 'annuler')}
                            className="inline-flex shrink-0 items-center gap-1 rounded-xl border border-ink/15 px-3 py-1.5 text-[11.5px] font-semibold text-ink-soft transition hover:border-rust hover:text-rust disabled:opacity-50"
                          >
                            Annuler
                          </button>
                        )}
                      </div>
                    )
                  })}
                </div>
              )}
            </div>
          </div>
        )
      ) : (
        <div className="space-y-4 p-4">
          <div className="grid gap-3 border-b border-ink/[0.06] pb-4">
            <div className="rounded-2xl border border-ink/[0.08] bg-cream/40 p-4">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-ink-soft">
                Total payé (mes achats)
              </p>
              <p className="mt-1 text-[20px] font-bold text-clay-deep">{TND(totalPaye)}</p>
              <p className="text-[11px] text-ink-soft">
                {achatsPayes.length} achat{achatsPayes.length > 1 ? 's' : ''} payé{achatsPayes.length > 1 ? 's' : ''}
              </p>
            </div>
            <div className="rounded-2xl border border-ink/[0.08] bg-cream/40 p-4">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-ink-soft">
                Argent entré (mes ventes)
              </p>
              <p className="mt-1 text-[20px] font-bold text-sage">{TND(totalVentes)}</p>
              <p className="text-[11px] text-ink-soft">
                {ventesPayees.length} vente{ventesPayees.length > 1 ? 's' : ''} encaissée{ventesPayees.length > 1 ? 's' : ''}
              </p>
            </div>
          </div>
          {achats.length === 0 && ventes.length === 0 ? (
            <div className="flex flex-col items-center gap-2 px-6 py-10 text-center">
              <CreditCard className="size-8 text-ink-soft/40" />
              <p className="text-[13px] font-semibold text-ink">Aucun paiement enregistré</p>
              <p className="text-[11.5px] text-ink-soft">
                Vos reçus d'achats et vos ventes apparaîtront ici après paiement.
              </p>
            </div>
          ) : (
            <>
              {achats.length > 0 && (
                <div>
                  <p className="mb-2 text-[11.5px] font-semibold uppercase tracking-wider text-ink-soft">
                    Mes achats ({achats.length})
                  </p>
                  <div className="divide-y divide-ink/[0.06] rounded-2xl border border-ink/[0.08]">
                    {achats.map((p) => (
                      <div key={p.id} className="flex flex-wrap items-center justify-between gap-2 p-3.5">
                        <div>
                          <p className="text-[12.5px] font-semibold text-ink">{p.annonceTitre}</p>
                          <p className="text-[11px] text-ink-soft">
                            Réf. <span className="font-mono font-semibold text-ink">{p.referenceTransaction}</span> ·{' '}
                            {p.methode}
                            {p.carteMasquee ? ` (${p.carteMasquee})` : ''} · Vendeur : {p.vendeurNom}
                          </p>
                        </div>
                        <div className="text-right">
                          <p className="text-[13.5px] font-bold text-clay-deep">{TND(Number(p.montant))}</p>
                          <span className={cn('rounded-full px-2 py-0.5 text-[9.5px] font-semibold', PAIEMENT_META[p.statut].className)}>
                            {PAIEMENT_META[p.statut].label}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
              {ventes.length > 0 && (
                <div>
                  <p className="mb-2 text-[11.5px] font-semibold uppercase tracking-wider text-ink-soft">
                    Mes ventes ({ventes.length})
                  </p>
                  <div className="divide-y divide-ink/[0.06] rounded-2xl border border-ink/[0.08]">
                    {ventes.map((p) => (
                      <div key={p.id} className="flex flex-wrap items-center justify-between gap-2 p-3.5">
                        <div>
                          <p className="text-[12.5px] font-semibold text-ink">{p.annonceTitre}</p>
                          <p className="text-[11px] text-ink-soft">
                            Réf. <span className="font-mono font-semibold text-ink">{p.referenceTransaction}</span> ·{' '}
                            Acheteur : {p.acheteurNom} · {p.methode}
                          </p>
                        </div>
                        <div className="text-right">
                          <p className="text-[13.5px] font-bold text-sage">{TND(Number(p.montant))}</p>
                          <span className={cn('rounded-full px-2 py-0.5 text-[9.5px] font-semibold', PAIEMENT_META[p.statut].className)}>
                            {p.statut === 'PAYE' ? 'Encaissé' : PAIEMENT_META[p.statut].label}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      )}
    </div>
  )
}
