import { useState } from 'react'
import { Check, Inbox, Loader2, Send, X } from 'lucide-react'
import { EmptyState, Pill } from '@/components/ui'
import {
  STATUT_DEMANDE_META,
  updateStatutDemandeColoc,
  type AnnonceColoc,
  type DemandeColoc,
} from '@/lib/colocation'
import { TND } from '@/lib/data'
import { useToast } from '@/lib/toast'

const DONE = { ACCEPTEE: 'Demande acceptée', REFUSEE: 'Demande refusée', ANNULEE: 'Demande annulée' } as const

/** Demandes reçues (à accepter ou refuser) et envoyées (annulables). */
export function ColocationRequests({
  demandes,
  annonces,
  userId,
  onChanged,
}: {
  demandes: DemandeColoc[]
  annonces: Record<string, AnnonceColoc>
  userId: string
  onChanged: () => void
}) {
  const { toast } = useToast()
  const [busyId, setBusyId] = useState<string | null>(null)

  const change = async (demande: DemandeColoc, statut: keyof typeof DONE) => {
    setBusyId(demande.id)
    try {
      await updateStatutDemandeColoc(demande.id, statut)
      toast(DONE[statut], statut === 'ACCEPTEE' ? 'success' : 'info')
    } catch (error) {
      toast(error instanceof Error ? error.message : 'Impossible de modifier la demande', 'error')
    } finally {
      setBusyId(null)
      onChanged()
    }
  }

  const row = (demande: DemandeColoc, received: boolean) => {
    const annonce = annonces[demande.annonceId]
    const meta = STATUT_DEMANDE_META[demande.statut]
    const busy = busyId === demande.id
    return (
      <li key={demande.id} className="flex flex-col gap-4 p-5 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0">
          <Pill tone={meta.tone}>{meta.label}</Pill>
          <p className="mt-2 break-words text-[14px] font-semibold">{annonce?.titre ?? 'Annonce de colocation'}</p>
          {annonce && (
            <p className="text-[12px] text-ink-soft">
              {annonce.ville}, {TND(annonce.loyer)} / mois
            </p>
          )}
          {received && (
            <p className="mt-2 text-[12.5px] font-semibold">De {demande.demandeurNom ?? 'Étudiant TSH'}</p>
          )}
          <p className="mt-2 whitespace-pre-line break-words text-[13px] leading-relaxed text-ink-soft">
            {demande.message}
          </p>
        </div>
        {demande.statut === 'EN_ATTENTE' && (
          <div className="flex shrink-0 gap-2">
            {received ? (
              <>
                <button type="button" disabled={busy} onClick={() => change(demande, 'REFUSEE')} className="btn-ghost btn-sm">
                  <X className="size-3.5" /> Refuser
                </button>
                <button type="button" disabled={busy} onClick={() => change(demande, 'ACCEPTEE')} className="btn-ink btn-sm">
                  {busy ? <Loader2 className="size-3.5 animate-spin" /> : <Check className="size-3.5" />} Accepter
                </button>
              </>
            ) : (
              <button type="button" disabled={busy} onClick={() => change(demande, 'ANNULEE')} className="btn-ghost btn-sm">
                {busy ? <Loader2 className="size-3.5 animate-spin" /> : <X className="size-3.5" />} Annuler ma demande
              </button>
            )}
          </div>
        )}
      </li>
    )
  }

  const received = demandes.filter((demande) => demande.cibleId === userId)
  const sent = demandes.filter((demande) => demande.demandeurId === userId)

  if (demandes.length === 0) {
    return (
      <EmptyState
        icon={<Inbox className="size-6" />}
        title="Aucune demande pour l'instant"
        description="Tes demandes envoyées et celles que tu reçois sur tes annonces s'affichent ici."
      />
    )
  }

  return (
    <div className="space-y-8">
      {([
        ['Reçues', received, true, Inbox],
        ['Envoyées', sent, false, Send],
      ] as const).map(([title, items, isReceived, Icon]) => (
        <section key={title}>
          <h2 className="mb-3 flex items-center gap-2 text-[16px] font-semibold">
            <Icon className="size-4 text-ink-soft" /> {title}
            <span className="text-[13px] font-normal text-ink-soft">{items.length}</span>
          </h2>
          {items.length === 0 ? (
            <p className="text-[13px] text-ink-soft">
              {isReceived ? "Personne n'a encore répondu à tes annonces." : "Tu n'as pas encore envoyé de demande."}
            </p>
          ) : (
            <ul className="divide-y divide-ink/[0.06] rounded-[1.5rem] border border-ink/[0.08] bg-white">
              {items.map((demande) => row(demande, isReceived))}
            </ul>
          )}
        </section>
      ))}
    </div>
  )
}
