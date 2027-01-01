import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Building2, Copy } from 'lucide-react'
import { logementsApi, type LogementBail, type StatutAnnonceLogement } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { useToast } from '@/lib/toast'

export const montant = (n: number) => n.toLocaleString('fr-TN', { minimumFractionDigits: 3, maximumFractionDigits: 3 }) + ' DT'
export const types = { STUDIO: 'Studio', APARTMENT: 'Appartement', HOUSE: 'Maison', OTHER: 'Logement' }
const lien = (id: string) => '/app/contrats?logement=' + encodeURIComponent(id)

export function AnnoncesBail({
  choisir,
  title,
  hideWhenEmpty = false,
}: {
  choisir?: (id: string) => void
  title?: string
  hideWhenEmpty?: boolean
}) {
  const [page, setPage] = useState(0)
  const [data, setData] = useState<Awaited<ReturnType<typeof logementsApi.annonces>>>()
  const [erreur, setErreur] = useState(false)
  const [revision, reload] = useState(0)

  useEffect(() => {
    const ctrl = new AbortController()
    setData(undefined)
    setErreur(false)
    logementsApi.annonces(page, ctrl.signal)
      .then(result => { if (!ctrl.signal.aborted) setData(result) })
      .catch(() => { if (!ctrl.signal.aborted) setErreur(true) })
    return () => ctrl.abort()
  }, [page, revision])

  if (erreur) {
    if (hideWhenEmpty) return null
    return (
      <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-white/80 px-4 py-3 text-sm text-ink-soft">
        <span>Le service de location est en cours de synchronisation.</span>
        <button type="button" className="btn-ghost btn-sm" onClick={() => reload(revision + 1)}>
          Réessayer
        </button>
      </div>
    )
  }
  if (!data) {
    if (hideWhenEmpty) return null
    return <p role="status" className="text-sm text-ink-soft">Chargement des annonces…</p>
  }
  if (hideWhenEmpty && !data.content.length) return null
  return <div className={title ? 'mt-6' : undefined}>
    {title && <h2 className="mb-3 text-lg font-semibold">{title}</h2>}
    {!data.content.length && (
      <p className="rounded-2xl border border-ink/[0.07] bg-white/70 px-4 py-3 text-sm text-ink-soft">
        Aucune annonce publiée pour le moment.
      </p>
    )}
    <div className={choisir ? 'space-y-2' : 'grid gap-3 md:grid-cols-2 xl:grid-cols-3'}>
      {data.content.map(item => {
        const info = <>
          {item.photos?.[0]?.url
            ? <img className="size-16 shrink-0 rounded-xl object-cover" alt="" src={item.photos[0].url} />
            : <Building2 className="size-8 shrink-0 text-sage" />}
          <span className="min-w-0 flex-1">
            <strong className="block truncate">{item.title}</strong>
            <span className="block truncate text-xs text-ink-soft">{[item.district, item.city].filter(Boolean).join(' · ')}</span>
            <span className="text-sm">{montant(item.rent)} / mois</span>
          </span>
          <span className="text-xs font-semibold text-sage">{choisir ? 'Choisir' : 'Voir le bien'} →</span>
        </>
        const style = 'flex w-full items-center gap-3 rounded-2xl border border-ink/10 bg-white p-3 text-left hover:border-sage'
        return choisir
          ? <button key={item.id} className={style} onClick={() => choisir(item.id)}>{info}</button>
          : <Link key={item.id} className={style} to={'/logements/' + item.id}>{info}</Link>
      })}
    </div>
    {(page > 0 || data.totalPages > 1) && <div className="mt-3 flex justify-between">
      <button className="btn-ghost btn-sm" disabled={!page} onClick={() => setPage(page - 1)}>Précédent</button>
      <button className="btn-ghost btn-sm" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Suivant</button>
    </div>}
  </div>
}

/** Action de bail d'une fiche logement (propriétaire, disponibilité, préparation du bail). */
export function ActionBail({ bien, formulaire }: {
  bien: LogementBail
  formulaire?: (bien: LogementBail) => React.ReactNode
}) {
  const { session } = useAuth()
  const { toast } = useToast()
  const proprietaire = session?.subject === bien.proprietaireId
  if (!bien.disponibilite || bien.loyerMensuel < 0.01)
    return <p role="alert">Ce logement n’est pas disponible pour un bail.</p>
  if (proprietaire) return <>
    <p>Tu es propriétaire de ce logement. Partage ce lien avec le locataire pour qu’il prépare le bail depuis son compte.</p>
    <button className="btn-ink" onClick={async () => {
      try {
        await navigator.clipboard.writeText(window.location.origin + lien(bien.id))
        toast('Lien du bail copié.', 'success')
      } catch { toast('Impossible de copier le lien.', 'error') }
    }}><Copy className="size-4" /> Copier le lien du bail</button>
  </>
  return formulaire ? <>{formulaire(bien)}</> : <Link className="btn-primary" to={lien(bien.id)}>Préparer le bail</Link>
}

export function FicheBail({ id, formulaire }: {
  id: string
  formulaire?: (bien: LogementBail) => React.ReactNode
}) {
  const [bien, setBien] = useState<LogementBail>()
  const [erreur, setErreur] = useState('')
  const [revision, reload] = useState(0)
  useEffect(() => {
    const ctrl = new AbortController()
    setErreur('')
    setBien(undefined)
    logementsApi.detail(id, ctrl.signal).then(data => {
      if (ctrl.signal.aborted) return
      if (data.id !== id) throw new Error()
      setBien(data)
    }).catch(() => {
      if (!ctrl.signal.aborted) setErreur('Annonce introuvable ou service indisponible.')
    })
    return () => ctrl.abort()
  }, [id, revision])

  if (erreur) return <p role="alert">{erreur} <button className="link-underline" onClick={() => reload(revision + 1)}>Réessayer</button></p>
  if (!bien || bien.id !== id) return <p role="status">Chargement du logement…</p>
  return <div className="space-y-4">
    <div className="rounded-2xl bg-white p-5">
      <p className="eyebrow">{types[bien.typeLogement]}</p>
      <h2 className="mt-2 break-words text-xl font-semibold">{bien.titre}</h2>
      <p className="break-words text-sm text-ink-soft">{bien.adresse}</p>
      <div className="mt-3 flex flex-wrap gap-x-6 gap-y-1 text-sm">
        <p>Loyer mensuel <strong>{montant(bien.loyerMensuel)}</strong></p>
        <p>Dépôt <strong>{bien.depotGarantie == null ? 'Non indiqué (0 DT)' : montant(bien.depotGarantie)}</strong></p>
      </div>
    </div>
    <ActionBail bien={bien} formulaire={formulaire} />
  </div>
}

const statuts = { PENDING: 'En vérification', APPROVED: 'En ligne', REJECTED: 'Refusée', REMOVED: 'Retirée' }

export function MesLogements({ statut }: { statut?: StatutAnnonceLogement }) {
  const { toast } = useToast()
  const [page, setPage] = useState(0)
  const [annonces, setAnnonces] = useState<Awaited<ReturnType<typeof logementsApi.mesAnnonces>>>()
  const [erreur, setErreur] = useState(false)
  const [revision, setRevision] = useState(0)
  const [aSupprimer, setASupprimer] = useState<string | null>(null)
  const [suppressionEnCours, setSuppressionEnCours] = useState<string | null>(null)
  const [erreurSuppression, setErreurSuppression] = useState<{ id: string; message: string } | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    setAnnonces(undefined)
    setErreur(false)
    setASupprimer(null)
    setErreurSuppression(null)
    logementsApi.mesAnnonces(page, ctrl.signal)
      .then(data => { if (!ctrl.signal.aborted) setAnnonces(data) })
      .catch(() => { if (!ctrl.signal.aborted) setErreur(true) })
    return () => ctrl.abort()
  }, [page, revision])

  async function supprimer(id: string) {
    if (suppressionEnCours) return
    setSuppressionEnCours(id)
    setErreurSuppression(null)
    try {
      await logementsApi.supprimer(id)
      setASupprimer(null)
      toast('Annonce supprimée.', 'success')
      if (annonces && annonces.content.length === 1 && page > 0) {
        setPage(page - 1)
      } else {
        setAnnonces(current => current
          ? { ...current, content: current.content.filter(item => item.id !== id) }
          : current)
      }
    } catch (error) {
      setErreurSuppression({
        id,
        message: error instanceof Error && error.message ? error.message : 'Erreur inconnue',
      })
    } finally {
      setSuppressionEnCours(null)
    }
  }

  const logements = annonces?.content.filter(item => !statut || item.status === statut)
  return (
    <section className="rounded-2xl border border-ink/10 bg-white p-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="font-semibold">Mes logements</h2>
        <Link className="btn-primary btn-sm" to="/app/annonces/nouvelle">Publier un logement</Link>
      </div>
      {erreur && <p className="mt-3 text-sm" role="alert">Impossible de charger tes logements.{' '}
        <button className="link-underline" onClick={() => setRevision(value => value + 1)}>Réessayer</button>
      </p>}
      {!annonces && !erreur && <p className="mt-3 text-sm" role="status">Chargement de tes logements…</p>}
      {logements?.length === 0 && <p className="mt-3 text-sm">Aucun logement à afficher sur cette page.</p>}
      <ul className="divide-y divide-ink/10">
        {logements?.map(item => (
          <li key={item.id} className="py-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="font-medium">{item.title}</p>
                <p className="text-sm text-ink-soft">{item.city} · {montant(item.rent)} / mois · {statuts[item.status]}</p>
                {item.moderationNote && <p className="text-sm">{item.moderationNote}</p>}
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {item.status === 'APPROVED' && <Link className="btn-ghost btn-sm" to={`/logements/${item.id}`}>Voir l’annonce</Link>}
                <Link
                  className={`btn-ghost btn-sm ${suppressionEnCours ? 'pointer-events-none opacity-50' : ''}`}
                  to={`/app/annonces/${item.id}/modifier`}
                  aria-disabled={suppressionEnCours ? true : undefined}
                  tabIndex={suppressionEnCours ? -1 : undefined}
                >
                  Modifier
                </Link>
                <button
                  type="button"
                  className="btn-ghost btn-sm text-rust"
                  onClick={() => {
                    setASupprimer(item.id)
                    setErreurSuppression(null)
                  }}
                  disabled={suppressionEnCours !== null}
                >
                  Supprimer
                </button>
              </div>
            </div>
            {aSupprimer === item.id && (
              <div
                role="alertdialog"
                aria-labelledby={`confirmation-suppression-${item.id}`}
                className="mt-3 rounded-xl border border-rust/25 bg-rust-soft/40 p-3 text-sm"
              >
                <p id={`confirmation-suppression-${item.id}`} className="font-semibold text-rust">
                  Supprimer cette annonce ?
                </p>
                <p className="mt-1">
                  Cette action ne peut pas être annulée depuis l’application : l’annonce disparaîtra
                  de tes annonces et du catalogue.
                </p>
                <p className="mt-1">
                  Les baux en brouillon liés à ce logement ne pourront plus être activés. Les baux
                  actifs ne sont pas modifiés.
                </p>
                {erreurSuppression?.id === item.id && (
                  <p role="alert" className="mt-2 text-rust">
                    Impossible de supprimer cette annonce : {erreurSuppression.message}
                  </p>
                )}
                <div className="mt-3 flex flex-wrap gap-2">
                  <button
                    type="button"
                    className="btn-primary btn-sm"
                    onClick={() => void supprimer(item.id)}
                    disabled={suppressionEnCours === item.id}
                  >
                    {suppressionEnCours === item.id ? 'Suppression…' : 'Confirmer la suppression'}
                  </button>
                  <button
                    type="button"
                    className="btn-ghost btn-sm"
                    onClick={() => {
                      setASupprimer(null)
                      setErreurSuppression(null)
                    }}
                    disabled={suppressionEnCours === item.id}
                  >
                    Annuler
                  </button>
                </div>
              </div>
            )}
          </li>
        ))}
      </ul>
      {annonces && (page > 0 || annonces.totalPages > 1) && <div className="flex justify-between">
        <button className="btn-ghost btn-sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Précédent</button>
        <button className="btn-ghost btn-sm" disabled={page + 1 >= annonces.totalPages} onClick={() => setPage(page + 1)}>Suivant</button>
      </div>}
    </section>
  )
}
