import { Check, MapPin, MessageCircle, Sofa } from 'lucide-react'
import { Pill } from '@/components/ui'
import { CRITERE_LABELS, TYPE_ANNONCE_LABELS, type AnnonceColoc } from '@/lib/colocation'
import { TND } from '@/lib/data'

export type ContactState = 'mine' | 'pending' | 'accepted' | 'available'

/** Annonce de colocation, avec son score de compatibilité quand elle vient du matching. */
export function ColocationCard({
  annonce,
  score,
  criteres = [],
  contact,
  onContact,
}: {
  annonce: AnnonceColoc
  score?: number
  criteres?: string[]
  contact: ContactState
  onContact: () => void
}) {
  return (
    <article className="flex flex-col rounded-[1.75rem] border border-ink/[0.06] bg-white p-5 transition-all duration-300 hover:-translate-y-1 hover:shadow-lift">
      <div className="flex items-start justify-between gap-3">
        <Pill tone={annonce.typeAnnonce === 'PROPOSE_LOGEMENT' ? 'sage' : 'sky'}>
          {TYPE_ANNONCE_LABELS[annonce.typeAnnonce]}
        </Pill>
        {score !== undefined && (
          <div className="shrink-0 text-right">
            <p className="text-[24px] font-semibold leading-none tracking-[-0.04em] text-sage">{score}%</p>
            <p className="mt-1 text-[10px] text-ink-soft">compatible</p>
          </div>
        )}
      </div>

      <h3 className="mt-4 break-words text-[17px] font-semibold leading-snug tracking-[-0.02em]">
        {annonce.titre}
      </h3>
      <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-[12.5px] text-ink-soft">
        <span className="inline-flex items-center gap-1.5">
          <MapPin className="size-3.5 text-clay" /> {annonce.ville}
        </span>
        {annonce.meuble && (
          <span className="inline-flex items-center gap-1.5">
            <Sofa className="size-3.5" /> Meublé
          </span>
        )}
      </div>

      {criteres.length > 0 && (
        <ul className="mt-4 flex flex-wrap gap-1.5" aria-label="Critères compatibles">
          {criteres.map((critere) => (
            <li
              key={critere}
              className="inline-flex items-center gap-1 rounded-full bg-sage-soft px-2.5 py-1 text-[11px] font-semibold text-sage"
            >
              <Check className="size-3" /> {CRITERE_LABELS[critere] ?? critere}
            </li>
          ))}
        </ul>
      )}

      <div className="mt-auto pt-5">
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-ink/[0.07] pt-4">
          <p className="text-[19px] font-semibold tracking-[-0.03em]">
            {TND(annonce.loyer)}
            <span className="ml-1 text-[12px] font-normal text-ink-soft">
              {annonce.typeAnnonce === 'PROPOSE_LOGEMENT' ? '/ mois' : 'de budget'}
            </span>
          </p>
          {contact === 'available' ? (
            <button type="button" onClick={onContact} className="btn-ink btn-sm">
              <MessageCircle className="size-3.5" />
              Envoyer une demande
            </button>
          ) : (
            <Pill tone={contact === 'accepted' ? 'sage' : 'neutral'}>
              {contact === 'mine' && 'Ton annonce'}
              {contact === 'pending' && 'Demande envoyée'}
              {contact === 'accepted' && 'Demande acceptée'}
            </Pill>
          )}
        </div>
      </div>
    </article>
  )
}
