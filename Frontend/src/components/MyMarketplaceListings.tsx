import { useState } from 'react'
import {
  ArrowUpRight,
  Loader2,
  Package,
  Pencil,
  Plus,
  Sofa,
  Trash2,
} from 'lucide-react'
import { deleteAnnonceMeuble, type AnnonceMeuble } from '@/lib/api'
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
  loading: boolean
  onCreate: () => void
  onEdit: (annonce: AnnonceMeuble) => void
  onInspect: (annonce: AnnonceMeuble) => void
  onDeleted: (id: string) => void
}

export function MyMarketplaceListings({
  items,
  loading,
  onCreate,
  onEdit,
  onInspect,
  onDeleted,
}: MyMarketplaceListingsProps) {
  const { toast } = useToast()
  const [deletingId, setDeletingId] = useState<string | null>(null)

  const handleDelete = async (annonce: AnnonceMeuble) => {
    if (!window.confirm(`Retirer l'annonce "${annonce.titre}" ?`)) return
    setDeletingId(annonce.id)
    try {
      await deleteAnnonceMeuble(annonce.id)
      toast('Annonce retirée', 'info')
      onDeleted(annonce.id)
    } catch (err) {
      toast(
        err instanceof Error ? err.message : "Impossible de supprimer l'annonce",
        'error',
      )
    } finally {
      setDeletingId(null)
    }
  }

  return (
    <div className="rounded-[1.5rem] border border-ink/[0.08] bg-white">
      <div className="flex items-center justify-between gap-3 border-b border-ink/[0.06] px-5 py-3.5">
        <div className="flex items-center gap-2">
          <Sofa className="size-4 text-ink-soft" />
          <p className="text-[13px] font-semibold">Mes annonces meubles</p>
          <span className="rounded-full bg-cream px-2 py-0.5 text-[10px] font-semibold text-ink-soft">
            {items.length}
          </span>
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
          Chargement de vos annonces...
        </div>
      ) : items.length === 0 ? (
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
            const busy = deletingId === item.id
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

                <div className="flex shrink-0 items-center gap-1">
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
      )}
    </div>
  )
}
