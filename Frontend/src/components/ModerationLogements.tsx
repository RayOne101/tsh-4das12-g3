import { useEffect, useState, type FormEvent } from 'react'
import { Panel } from '@/components/AppBits'
import { montant, types } from '@/components/LogementsBail'
import { Modal } from '@/components/Modal'
import { ApiError, logementsApi, type AnnonceAModerer } from '@/lib/api'
import { useToast } from '@/lib/toast'

const jour = (date: string) => new Date(date).toLocaleDateString('fr-TN')

/** LOG-06 : approuver ou refuser les annonces en attente. */
export function ModerationLogements() {
  const { toast } = useToast()
  const [page, setPage] = useState(0)
  const [file, setFile] = useState<Awaited<ReturnType<typeof logementsApi.enAttente>>>()
  const [erreur, setErreur] = useState(false)
  const [revision, setRevision] = useState(0)
  const [envoi, setEnvoi] = useState(false)
  const [refus, setRefus] = useState<AnnonceAModerer | null>(null)
  const [erreurRefus, setErreurRefus] = useState('')

  useEffect(() => {
    const ctrl = new AbortController()
    setFile(undefined)
    setErreur(false)
    logementsApi.enAttente(page, ctrl.signal)
      .then(data => {
        if (ctrl.signal.aborted) return
        // La dernière annonce d'une page vient d'être traitée : revenir en arrière.
        if (!data.content.length && page > 0) setPage(page - 1)
        else setFile(data)
      })
      .catch(() => { if (!ctrl.signal.aborted) setErreur(true) })
    return () => ctrl.abort()
  }, [page, revision])

  async function decider(action: () => Promise<unknown>, succes: string) {
    setEnvoi(true)
    try {
      await action()
      toast(succes, 'success')
      setRefus(null)
      setRevision(value => value + 1)
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Action impossible.'
      // 404 ou 409 : l'annonce a déjà été traitée ou retirée ailleurs, la liste est périmée.
      if (error instanceof ApiError && (error.status === 404 || error.status === 409)) {
        setRefus(null)
        setRevision(value => value + 1)
        toast(message, 'error')
      } else if (refus) setErreurRefus(message)
      else toast(message, 'error')
    } finally {
      setEnvoi(false)
    }
  }

  function refuser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!refus || envoi) return
    const motif = String(new FormData(event.currentTarget).get('motif') ?? '').trim()
    if (!motif) {
      setErreurRefus('Indique un motif de refus.')
      return
    }
    setErreurRefus('')
    void decider(() => logementsApi.refuser(refus.id, motif), 'Annonce refusée.')
  }

  return <Panel title="Logements à vérifier" className="mt-4">
    {erreur ? <p role="alert" className="text-sm">Impossible de charger les annonces.{' '}
      <button type="button" className="link-underline" onClick={() => setRevision(revision + 1)}>Réessayer</button>
    </p> : !file ? <p role="status" className="text-sm">Chargement des annonces…</p> : <>
      {!file.content.length && <p className="text-sm">Aucune annonce en attente de vérification.</p>}
      <ul className="divide-y divide-ink/10">
        {file.content.map(item => (
          <li key={item.id} className="flex flex-col gap-4 py-4 first:pt-0 last:pb-0 sm:flex-row sm:items-start">
            <div className="min-w-0 flex-1 space-y-1 text-sm">
              <h3 className="break-words text-base font-semibold">{item.title}</h3>
              <p className="break-words text-ink-soft">{[item.address, item.district, item.city].filter(Boolean).join(', ')}</p>
              <p>{types[item.type]} · {montant(item.rent)} / mois · {item.bedroomCount} chambre{item.bedroomCount > 1 ? 's' : ''}{item.furnished && ' · Meublé'}</p>
              <p className="text-ink-soft">Disponible le {jour(item.availableFrom)} · Déposée le {jour(item.createdAt)}</p>
              {item.description && <p className="whitespace-pre-line break-words">{item.description}</p>}
              {item.photos?.length > 0
                ? <div className="flex flex-wrap gap-2 pt-1">
                  {item.photos.map((photo, i) => (
                    <a key={photo.url} href={photo.url} target="_blank" rel="noreferrer">
                      <img src={photo.url} alt={`Photo ${i + 1} de ${item.title}`} className="size-20 rounded-xl object-cover" />
                    </a>
                  ))}
                </div>
                : <p className="text-ink-soft">Aucune photo</p>}
            </div>
            <div className="flex shrink-0 gap-2">
              <button type="button" className="btn-primary btn-sm" disabled={envoi} aria-label={`Approuver ${item.title}`}
                onClick={() => decider(() => logementsApi.approuver(item.id), 'Annonce approuvée et publiée.')}>Approuver</button>
              <button type="button" className="btn-ghost btn-sm" disabled={envoi} aria-label={`Refuser ${item.title}`}
                onClick={() => { setErreurRefus(''); setRefus(item) }}>Refuser</button>
            </div>
          </li>
        ))}
      </ul>
      {file.totalPages > 1 && <div className="mt-4 flex justify-between">
        <button type="button" className="btn-ghost btn-sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Précédent</button>
        <button type="button" className="btn-ghost btn-sm" disabled={page + 1 >= file.totalPages} onClick={() => setPage(page + 1)}>Suivant</button>
      </div>}
    </>}
    <Modal open={!!refus} onClose={() => setRefus(null)} title="Refuser l’annonce" closeDisabled={envoi}>
      <form onSubmit={refuser} className="space-y-4">
        <p className="break-words text-sm">{refus?.title}</p>
        <label className="block"><span className="field-label">Motif, visible par le propriétaire</span>
          <textarea name="motif" className="field" rows={4} required maxLength={1000} disabled={envoi} />
        </label>
        {erreurRefus && <p role="alert" className="text-sm text-rust">{erreurRefus}</p>}
        <button className="btn-primary" disabled={envoi}>{envoi ? 'Envoi…' : 'Refuser l’annonce'}</button>
      </form>
    </Modal>
  </Panel>
}
