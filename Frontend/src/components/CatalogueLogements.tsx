import { useEffect, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { BedDouble, Building2, SearchX, User } from 'lucide-react'
import { BoutonFavori } from '@/components/BoutonFavori'
import { montant, types } from '@/components/LogementsBail'
import { MyListingsInline } from '@/components/MyListingsInline'
import { EmptyState, Skeleton } from '@/components/ui'
import { logementsApi, type FiltresLogement } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { useFavorisLogements } from '@/lib/favorisLogements'

/** Recherche parmi les annonces approuvées de Housing. Les filtres vivent dans l'URL. */
export function CatalogueLogements() {
  const { isAuthenticated } = useAuth()
  const { erreur: erreurFavoris, recharger: rechargerFavoris } = useFavorisLogements()
  const [erreurFavori, setErreurFavori] = useState('')
  const [params, setParams] = useSearchParams()
  const [resultats, setResultats] = useState<Awaited<ReturnType<typeof logementsApi.rechercher>>>()
  const [erreur, setErreur] = useState(false)
  const [erreurFiltre, setErreurFiltre] = useState('')
  const [revision, setRevision] = useState(0)
  const [mesAnnonces, setMesAnnonces] = useState(false)

  const nombre = (champ: string) => {
    const valeur = params.get(champ) ?? ''
    return valeur && Number(valeur) >= 0 ? valeur : ''
  }
  const type = params.get('type') ?? ''
  const filtres: FiltresLogement = {
    ville: params.get('ville') ?? '',
    type: type in types ? type : '',
    loyerMin: nombre('loyerMin'),
    loyerMax: nombre('loyerMax'),
    meuble: params.get('meuble') === 'true',
  }
  const page = Math.max(0, Math.trunc(Number(params.get('page')) || 0))
  const cle = JSON.stringify(filtres)

  useEffect(() => {
    const ctrl = new AbortController()
    setResultats(undefined)
    setErreur(false)
    logementsApi.rechercher(JSON.parse(cle) as FiltresLogement, page, ctrl.signal)
      .then(data => { if (!ctrl.signal.aborted) setResultats(data) })
      .catch(() => { if (!ctrl.signal.aborted) setErreur(true) })
    return () => ctrl.abort()
  }, [cle, page, revision])

  function rechercher(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const suivant = new URLSearchParams()
    for (const champ of ['ville', 'type', 'loyerMin', 'loyerMax']) {
      const valeur = String(data.get(champ) ?? '').trim()
      if (valeur) suivant.set(champ, valeur)
    }
    if (data.has('meuble')) suivant.set('meuble', 'true')
    const min = suivant.get('loyerMin')
    const max = suivant.get('loyerMax')
    if (min && max && Number(min) > Number(max)) {
      setErreurFiltre('Le loyer minimum ne peut pas dépasser le maximum.')
      return
    }
    setErreurFiltre('')
    setParams(suivant)
  }

  function reinitialiser() {
    setErreurFiltre('')
    setParams({})
  }

  function changerPage(suivante: number) {
    const suivant = new URLSearchParams(params)
    if (suivante) suivant.set('page', String(suivante))
    else suivant.delete('page')
    setParams(suivant)
  }

  const filtre = Object.values(filtres).some(Boolean)
  return <>
    <section className="border-b border-ink/[0.06] bg-cream-deep/60">
      <div className="mx-auto flex w-full max-w-[88rem] flex-wrap items-end justify-between gap-4 px-5 py-8 sm:px-8 lg:px-12">
        <div>
          <p className="eyebrow mb-2">Catalogue des logements</p>
          <h1 className="display text-[clamp(2.2rem,4.6vw,3.8rem)]">
            Trouve ta prochaine <span className="font-serif italic text-clay-deep">adresse.</span>
          </h1>
        </div>
        {isAuthenticated && (
          <button type="button" className="btn-ghost btn-sm" onClick={() => setMesAnnonces(!mesAnnonces)}>
            <User className="size-3.5" /> {mesAnnonces ? 'Retour aux logements' : 'Mes annonces'}
          </button>
        )}
      </div>
    </section>

    <section className="mx-auto w-full max-w-[88rem] px-5 py-8 sm:px-8 lg:px-12">
      {mesAnnonces && isAuthenticated ? <MyListingsInline category="logements" /> : <>
        <form key={cle} onSubmit={rechercher} aria-label="Filtrer les logements"
          className="grid items-end gap-4 rounded-[1.6rem] border border-ink/[0.06] bg-white p-5 sm:grid-cols-2 lg:grid-cols-6">
          <label><span className="field-label">Ville</span>
            <input name="ville" className="field" maxLength={100} defaultValue={filtres.ville} />
          </label>
          <label><span className="field-label">Type de logement</span>
            <select name="type" className="field" defaultValue={filtres.type}>
              <option value="">Tous</option>
              {Object.entries(types).map(([value, label]) => <option key={value} value={value}>{value === 'OTHER' ? 'Autre' : label}</option>)}
            </select>
          </label>
          <label><span className="field-label">Loyer min (DT)</span>
            <input name="loyerMin" type="number" min={0} step="any" className="field" defaultValue={filtres.loyerMin} />
          </label>
          <label><span className="field-label">Loyer max (DT)</span>
            <input name="loyerMax" type="number" min={0} step="any" className="field" defaultValue={filtres.loyerMax} />
          </label>
          <label className="flex items-center gap-2 text-sm lg:pb-3">
            <input name="meuble" type="checkbox" defaultChecked={filtres.meuble} /> Meublé
          </label>
          <button className="btn-primary">Rechercher</button>
          {erreurFiltre && <p role="alert" className="text-sm text-rust sm:col-span-2 lg:col-span-6">{erreurFiltre}</p>}
        </form>

        <div className="mt-6" aria-busy={!resultats && !erreur}>
          {isAuthenticated && erreurFavoris && (
            <div
              role="alert"
              className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-white px-4 py-3 text-sm"
            >
              <span>Impossible de charger tes favoris : {erreurFavoris}</span>
              <button
                type="button"
                className="btn-ghost btn-sm"
                onClick={() => void rechargerFavoris()}
              >
                Réessayer
              </button>
            </div>
          )}
          {erreurFavori && (
            <div
              role="alert"
              className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rust/25 bg-rust-soft/40 px-4 py-3 text-sm text-rust"
            >
              <span>{erreurFavori}</span>
              <button
                type="button"
                className="btn-ghost btn-sm"
                onClick={() => setErreurFavori('')}
              >
                Fermer
              </button>
            </div>
          )}
          {erreur ? (
            <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-white px-4 py-3 text-sm">
              Impossible de charger les logements.
              <button type="button" className="btn-ghost btn-sm" onClick={() => setRevision(revision + 1)}>Réessayer</button>
            </div>
          ) : !resultats ? <>
            <p role="status" className="sr-only">Chargement des logements…</p>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {[0, 1, 2].map(i => <Skeleton key={i} className="h-72" />)}
            </div>
          </> : <>
            <p role="status" className="mb-4 text-sm text-ink-soft">
              {resultats.totalElements} logement{resultats.totalElements > 1 ? 's' : ''}
            </p>
            {!resultats.content.length && (
              <EmptyState
                icon={<SearchX className="size-6" />}
                title={filtre ? 'Aucun logement ne correspond' : 'Aucune annonce à afficher'}
                description={filtre ? 'Essaie d’élargir ton budget ou de retirer un filtre.' : 'Les annonces apparaissent ici après leur vérification.'}
                action={(filtre || page > 0) && <button type="button" onClick={reinitialiser} className="btn-ink btn-sm">Réinitialiser les filtres</button>}
              />
            )}
            <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {resultats.content.map(item => (
                <li key={item.id} className="relative h-full">
                  <Link to={`/logements/${item.id}`} className="block h-full overflow-hidden rounded-[1.75rem] border border-ink/[0.06] bg-white p-2 transition hover:border-sage">
                    {item.photos?.[0]?.url
                      ? <img src={item.photos[0].url} alt="" loading="lazy" className="aspect-[5/3] w-full rounded-[1.4rem] object-cover" />
                      : <span className="grid aspect-[5/3] place-items-center rounded-[1.4rem] bg-cream-deep text-sage"><Building2 className="size-10" /></span>}
                    <div className="space-y-1 p-3">
                      <p className="break-words text-xs text-ink-soft">{types[item.type]} · {[item.district, item.city].filter(Boolean).join(', ')}</p>
                      <h2 className="break-words font-semibold">{item.title}</h2>
                      <p className="flex items-center gap-1.5 text-xs text-ink-soft">
                        <BedDouble className="size-3.5" /> {item.bedroomCount} chambre{item.bedroomCount > 1 ? 's' : ''}{item.furnished && ' · Meublé'}
                      </p>
                      <p className="pt-1 font-semibold">{montant(item.rent)} <span className="text-xs font-normal text-ink-soft">/ mois</span></p>
                    </div>
                  </Link>
                  <BoutonFavori
                    logementId={item.id}
                    logement={item}
                    variante="carte"
                    className="absolute right-4 top-4 z-10"
                    onError={setErreurFavori}
                    onSuccess={() => setErreurFavori('')}
                  />
                </li>
              ))}
            </ul>
            {resultats.totalPages > 1 && <nav aria-label="Pages de résultats" className="mt-6 flex items-center justify-between">
              <button type="button" className="btn-ghost btn-sm" disabled={page === 0} onClick={() => changerPage(page - 1)}>Précédent</button>
              <span className="text-sm text-ink-soft">Page {page + 1} sur {resultats.totalPages}</span>
              <button type="button" className="btn-ghost btn-sm" disabled={page + 1 >= resultats.totalPages} onClick={() => changerPage(page + 1)}>Suivant</button>
            </nav>}
          </>}
        </div>
      </>}
    </section>
  </>
}
