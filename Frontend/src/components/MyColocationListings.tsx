import { useState } from 'react'
import { Loader2, Pause, Pencil, Play, Plus, Trash2, Users, X } from 'lucide-react'
import { EmptyState, Pill } from '@/components/ui'
import {
  deleteAnnonceColoc,
  STATUT_ANNONCE_META,
  TYPE_ANNONCE_LABELS,
  updateStatutAnnonceColoc,
  type AnnonceColoc,
  type StatutAnnonce,
} from '@/lib/colocation'
import { TND } from '@/lib/data'
import { useToast } from '@/lib/toast'

const DONE: Record<StatutAnnonce, string> = {
  ACTIVE: 'Annonce remise en ligne',
  SUSPENDUE: 'Annonce mise en pause',
  CLOTUREE: 'Annonce clôturée',
}

/** Annonces de l'utilisateur : modification, pause, clôture et suppression. */
export function MyColocationListings({
  annonces,
  onCreate,
  onEdit,
  onChanged,
}: {
  annonces: AnnonceColoc[]
  onCreate: () => void
  onEdit: (annonce: AnnonceColoc) => void
  onChanged: () => void
}) {
  const { toast } = useToast()
  const [busyId, setBusyId] = useState<string | null>(null)

  const change = async (annonce: AnnonceColoc, statut: StatutAnnonce) => {
    if (statut === 'CLOTUREE' && !window.confirm(`Clôturer « ${annonce.titre} » ? Tu ne pourras plus la remettre en ligne.`)) {
      return
    }
    setBusyId(annonce.id)
    try {
      await updateStatutAnnonceColoc(annonce.id, statut)
      toast(DONE[statut], 'info')
    } catch (error) {
      toast(error instanceof Error ? error.message : "Impossible de modifier l'annonce", 'error')
    } finally {
      setBusyId(null)
      onChanged()
    }
  }

  const remove = async (annonce: AnnonceColoc) => {
    if (!window.confirm(`Supprimer « ${annonce.titre} » définitivement ?`)) return
    setBusyId(annonce.id)
    try {
      await deleteAnnonceColoc(annonce.id)
      toast('Annonce supprimée', 'info')
    } catch (error) {
      toast(error instanceof Error ? error.message : "Impossible de supprimer l'annonce", 'error')
    } finally {
      setBusyId(null)
      onChanged()
    }
  }

  if (annonces.length === 0) {
    return (
      <EmptyState
        icon={<Users className="size-6" />}
        title="Tu n'as pas encore d'annonce"
        description="Propose une place dans ton logement, ou dis que tu cherches une colocation."
        action={
          <button type="button" onClick={onCreate} className="btn-ink btn-sm">
            <Plus className="size-3.5" /> Publier une annonce
          </button>
        }
      />
    )
  }

  return (
    <ul className="divide-y divide-ink/[0.06] rounded-[1.5rem] border border-ink/[0.08] bg-white">
      {annonces.map((annonce) => {
        const meta = STATUT_ANNONCE_META[annonce.statut]
        const busy = busyId === annonce.id
        return (
          <li key={annonce.id} className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
            <div className="min-w-0">
              <Pill tone={meta.tone}>{meta.label}</Pill>
              <p className="mt-2 break-words text-[15px] font-semibold">{annonce.titre}</p>
              <p className="text-[12.5px] text-ink-soft">
                {TYPE_ANNONCE_LABELS[annonce.typeAnnonce]}, {annonce.ville}, {TND(annonce.loyer)} / mois
              </p>
            </div>
            <div className="flex flex-wrap gap-2 sm:justify-end">
              {annonce.statut !== 'CLOTUREE' && (
                <>
                  <button type="button" disabled={busy} onClick={() => onEdit(annonce)} className="btn-ghost btn-sm">
                    <Pencil className="size-3.5" /> Modifier
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => change(annonce, annonce.statut === 'ACTIVE' ? 'SUSPENDUE' : 'ACTIVE')}
                    className="btn-ghost btn-sm"
                  >
                    {busy ? (
                      <Loader2 className="size-3.5 animate-spin" />
                    ) : annonce.statut === 'ACTIVE' ? (
                      <Pause className="size-3.5" />
                    ) : (
                      <Play className="size-3.5" />
                    )}
                    {annonce.statut === 'ACTIVE' ? 'Mettre en pause' : 'Remettre en ligne'}
                  </button>
                  <button type="button" disabled={busy} onClick={() => change(annonce, 'CLOTUREE')} className="btn-ghost btn-sm">
                    <X className="size-3.5" /> Clôturer
                  </button>
                </>
              )}
              <button type="button" disabled={busy} onClick={() => remove(annonce)} className="btn-ghost btn-sm">
                <Trash2 className="size-3.5" /> Supprimer
              </button>
            </div>
          </li>
        )
      })}
    </ul>
  )
}
