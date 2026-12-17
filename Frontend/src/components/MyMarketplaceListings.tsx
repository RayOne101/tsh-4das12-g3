import { useState } from 'react'
import {
  ArrowUpRight,
  Check,
  Inbox,
  Loader2,
  Package,
  Pencil,
  Plus,
  Send,
  Sofa,
  Trash2,
  X,
} from 'lucide-react'
import {
  accepterDemandeMeuble,
  annulerDemandeMeuble,
  deleteAnnonceMeuble,
  refuserDemandeMeuble,
  updateAnnonceMeubleStatut,
  type AnnonceMeuble,
  type DemandeMeuble,
  type StatutDemande,
  type StatutMeuble,
} from '@/lib/api'
import { TND } from '@/lib/data'
import {
  STATUT_META,
  categoryImage,
  labelCategorie,
  labelEtat,
  labelTypeOffre,
} from '@/lib/marketplace'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

interface MyMarketplaceListingsProps {
  items: AnnonceMeuble[]
  demandesRecues: DemandeMeuble[]
  demandesEnvoyees: DemandeMeuble[]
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

type PanelTab = 'annonces' | 'recues' | 'envoyees'

export function MyMarketplaceListings({
  items,
  demandesRecues,
  demandesEnvoyees,
  loading,
  onCreate,
  onEdit,
  onInspect,
  onChanged,
}: MyMarketplaceListingsProps) {
  const { toast } = useToast()
  const [tab, setTab] = useState<PanelTab>('annonces')
  const [busyId, setBusyId] = useState<string | null>(null)

  const pendingRecues = demandesRecues.filter((d) => d.statut === 'EN_ATTENTE').length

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
        err instanceof Error ? err.message : 'Impossible de changer le statut',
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
        err instanceof Error ? err.message : "Impossible de supprimer l'annonce",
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
        err instanceof Error ? err.message : 'Action impossible sur la demande',
        'error',
      )
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="rounded-[1.5rem] border border-ink/[0.08] bg-white">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-ink/[0.06] px-5 py-3.5">
        <div className="flex flex-wrap items-center gap-1.5">
          <button
            type="button"
            onClick={() => setTab('annonces')}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-semibold transition',
              tab === 'annonces' ? 'bg-ink text-cream' : 'text-ink-soft hover:bg-cream hover:text-ink',
            )}
          >
            <Sofa className="size-3.5" />
            Mes annonces ({items.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('recues')}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-semibold transition',
              tab === 'recues' ? 'bg-ink text-cream' : 'text-ink-soft hover:bg-cream hover:text-ink',
            )}
          >
            <Inbox className="size-3.5" />
            Demandes reçues ({demandesRecues.length})
            {pendingRecues > 0 && (
              <span className="rounded-full bg-clay px-1.5 py-0.5 text-[10px] font-bold text-white">
                {pendingRecues}
              </span>
            )}
          </button>
          <button
            type="button"
            onClick={() => setTab('envoyees')}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-semibold transition',
              tab === 'envoyees' ? 'bg-ink text-cream' : 'text-ink-soft hover:bg-cream hover:text-ink',
            )}
          >
            <Send className="size-3.5" />
            Mes offres envoyées ({demandesEnvoyees.length})
          </button>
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
      ) : tab === 'annonces' ? (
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
          <div className="divide-y divide-ink/[0.05]">
            {items.map((item) => {
              const status = STATUT_META[item.statut]
              const busy = busyId === item.id
              return (
                <div
                  key={item.id}
                  className="flex flex-wrap items-center gap-3 p-4 transition hover:bg-cream/40 sm:flex-nowrap"
                >
                  <img
                    src={item.photoUrl || categoryImage(item.categorie)}
                    alt={item.titre}
                    className="size-14 shrink-0 rounded-xl object-cover"
                  />

                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span
                        className={cn(
                          'rounded-full px-2 py-0.5 text-[9px] font-semibold',
                          status.className,
                        )}
                      >
                        {status.label}
                      </span>
                      <span className="rounded-full bg-cream px-2 py-0.5 text-[9px] font-semibold text-ink-soft">
                        {labelCategorie(item.categorie)} · {labelTypeOffre(item.typeOffre)} ·{' '}
                        {labelEtat(item.etat)}
                      </span>
                      <span className="text-[9.5px] text-ink-soft">{item.ville}</span>
                    </div>
                    <p className="mt-0.5 truncate text-[13px] font-semibold">{item.titre}</p>
                    <p className="text-[11.5px] font-semibold text-clay-deep">
                      {item.typeOffre === 'DON'
                        ? 'Gratuit (Don)'
                        : item.typeOffre === 'ECHANGE'
                          ? `Échange${item.echangeContre ? ` · contre : ${item.echangeContre}` : ''}`
                          : TND(Number(item.prix))}
                    </p>
                  </div>

                  <div className="flex shrink-0 items-center gap-1.5">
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
                      className="rounded-xl border border-ink/10 bg-white px-2.5 py-1.5 text-[11px] font-semibold text-ink focus:border-clay focus:outline-none disabled:opacity-50"
                    >
                      <option value="ACTIVE">Active</option>
                      <option value="RESERVEE">Réservée</option>
                      <option value="VENDUE">Vendue</option>
                    </select>
                    <button
                      type="button"
                      title="Détail"
                      onClick={() => onInspect(item)}
                      className="grid size-8 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
                    >
                      <ArrowUpRight className="size-3.5" />
                    </button>
                    <button
                      type="button"
                      title="Modifier"
                      onClick={() => onEdit(item)}
                      className="grid size-8 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
                    >
                      <Pencil className="size-3.5" />
                    </button>
                    <button
                      type="button"
                      title="Supprimer"
                      disabled={busy}
                      onClick={() => handleDelete(item)}
                      className="grid size-8 place-items-center rounded-full text-rust/60 transition hover:bg-rust-soft hover:text-rust disabled:opacity-40"
                    >
                      {busy ? (
                        <Loader2 className="size-3.5 animate-spin" />
                      ) : (
                        <Trash2 className="size-3.5" />
                      )}
                    </button>
                  </div>
                </div>
              )
            })}
          </div>
        )
      ) : tab === 'recues' ? (
        demandesRecues.length === 0 ? (
          <div className="flex flex-col items-center gap-2 px-6 py-10 text-center">
            <Inbox className="size-8 text-ink-soft/40" />
            <p className="text-[13px] font-semibold text-ink">Aucune demande reçue</p>
            <p className="text-[11.5px] text-ink-soft">
              Les offres envoyées par d'autres étudiants sur vos meubles apparaîtront ici.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-ink/[0.05]">
            {demandesRecues.map((d) => {
              const meta = DEMANDE_META[d.statut]
              const busy = busyId === d.id
              return (
                <div
                  key={d.id}
                  className="flex flex-wrap items-center justify-between gap-3 p-4 hover:bg-cream/40 sm:flex-nowrap"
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
                    <p className="mt-1 text-[12.5px] text-ink">{d.message}</p>
                    <p className="mt-0.5 text-[11px] text-ink-soft">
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
        )
      ) : demandesEnvoyees.length === 0 ? (
        <div className="flex flex-col items-center gap-2 px-6 py-10 text-center">
          <Send className="size-8 text-ink-soft/40" />
          <p className="text-[13px] font-semibold text-ink">Aucune offre envoyée</p>
          <p className="text-[11.5px] text-ink-soft">
            Ouvrez un meuble dans le catalogue pour envoyer une demande ou une proposition.
          </p>
        </div>
      ) : (
        <div className="divide-y divide-ink/[0.05]">
          {demandesEnvoyees.map((d) => {
            const meta = DEMANDE_META[d.statut]
            const busy = busyId === d.id
            return (
              <div
                key={d.id}
                className="flex flex-wrap items-center justify-between gap-3 p-4 hover:bg-cream/40 sm:flex-nowrap"
              >
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span className={cn('rounded-full px-2 py-0.5 text-[9.5px] font-semibold', meta.className)}>
                      {meta.label}
                    </span>
                    <span className="text-[11px] font-semibold text-ink">{d.annonceTitre}</span>
                    {d.prixPropose !== null && (
                      <span className="text-[11px] font-semibold text-clay-deep">
                        · Votre offre : {TND(Number(d.prixPropose))}
                      </span>
                    )}
                  </div>
                  <p className="mt-1 text-[12.5px] text-ink">{d.message}</p>
                  <p className="mt-0.5 text-[11px] text-ink-soft">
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
  )
}
