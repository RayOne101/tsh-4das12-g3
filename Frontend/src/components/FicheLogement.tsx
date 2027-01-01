import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ArrowLeft,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  ImageOff,
  MapPin,
} from 'lucide-react'
import {
  ApiError,
  logementsApi,
  type DetailLogement,
  type LogementBail,
  type StatutAnnonceLogement,
} from '@/lib/api'
import { ActionBail, montant, types } from '@/components/LogementsBail'
import { BoutonFavori } from '@/components/BoutonFavori'
import { ButtonLink } from '@/components/ButtonLink'
import { useFavorisLogements } from '@/lib/favorisLogements'
import { cn } from '@/lib/utils'

const statuts: Record<StatutAnnonceLogement, string> = {
  PENDING: 'En vérification',
  APPROVED: 'En ligne',
  REJECTED: 'Refusée',
  REMOVED: 'Retirée',
}

function dateDuJour() {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function formatDate(iso: string | null) {
  if (!iso) return 'Non précisée'
  const date = new Date(`${iso}T00:00:00`)
  if (Number.isNaN(date.getTime())) return iso
  return date.toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' })
}

/** Fiche réelle d'un logement (VITE_USE_MOCKS=false) : détail complet et galerie. */
export function FicheLogement({ id }: { id: string }) {
  const { erreur: erreurFavoris, recharger: rechargerFavoris } = useFavorisLogements()
  const [detail, setDetail] = useState<DetailLogement>()
  const [erreur, setErreur] = useState<{ introuvable: boolean; message: string } | null>(null)
  const [erreurFavori, setErreurFavori] = useState('')
  const [revision, reload] = useState(0)
  const [index, setIndex] = useState(0)

  useEffect(() => {
    const ctrl = new AbortController()
    setDetail(undefined)
    setErreur(null)
    setErreurFavori('')
    setIndex(0)
    logementsApi
      .detailComplet(id, ctrl.signal)
      .then((data) => {
        if (ctrl.signal.aborted) return
        if (data.id !== id) throw new Error('Réponse inattendue du service.')
        setDetail(data)
      })
      .catch((error: unknown) => {
        if (ctrl.signal.aborted) return
        if (error instanceof ApiError && error.status === 404) {
          setErreur({ introuvable: true, message: '' })
        } else {
          setErreur({
            introuvable: false,
            message: error instanceof Error && error.message ? error.message : 'Erreur inconnue',
          })
        }
      })
    return () => ctrl.abort()
  }, [id, revision])

  if (erreur?.introuvable) {
    return (
      <div className="mx-auto flex min-h-[60vh] max-w-lg flex-col items-center justify-center px-5 text-center">
        <p className="eyebrow">Annonce introuvable</p>
        <h1 className="display mt-4 text-4xl">Cette annonce n’existe plus.</h1>
        <p className="mt-4 text-sm text-ink-soft">
          Elle a peut-être été retirée par son propriétaire, suspendue par la modération ou n’a jamais été publiée.
        </p>
        <ButtonLink to="/logements" variant="ink" className="mt-6">
          <ArrowLeft className="size-4" />
          Retour aux logements
        </ButtonLink>
      </div>
    )
  }

  if (erreur) {
    return (
      <section className="mx-auto max-w-3xl space-y-6 px-5 py-10">
        <Link to="/logements" className="link-underline text-sm">
          Retour aux logements
        </Link>
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-white px-4 py-3 text-sm"
        >
          <span>Impossible de charger cette annonce : {erreur.message}</span>
          <button type="button" className="btn-ghost btn-sm" onClick={() => reload(revision + 1)}>
            Réessayer
          </button>
        </div>
      </section>
    )
  }

  if (!detail || detail.id !== id) {
    return (
      <section className="mx-auto max-w-3xl space-y-6 px-5 py-10">
        <Link to="/logements" className="link-underline text-sm">
          Retour aux logements
        </Link>
        <p role="status" className="text-sm text-ink-soft">
          Chargement du logement…
        </p>
      </section>
    )
  }

  const d = detail
  const photos = d.photos ?? []
  const indexSur = Math.min(index, Math.max(photos.length - 1, 0))
  const photo = photos[indexSur]

  const bien: LogementBail = {
    id: d.id,
    proprietaireId: d.ownerId,
    titre: d.title,
    adresse: [d.address, d.district, d.city].filter(Boolean).join(', '),
    typeLogement: d.type,
    loyerMensuel: d.rent,
    depotGarantie: d.deposit,
    // Même règle que le backend (ListingMapper.isAvailable) : publiée et date atteinte.
    disponibilite: d.status === 'APPROVED' && (!d.availableFrom || d.availableFrom <= dateDuJour()),
  }

  const infos = [
    { label: 'Type de logement', valeur: types[d.type] ?? 'Non précisé' },
    { label: 'Loyer mensuel', valeur: `${montant(d.rent)} / mois` },
    { label: 'Dépôt de garantie', valeur: d.deposit == null ? 'Non indiqué' : montant(d.deposit) },
    { label: 'Meublé', valeur: d.furnished ? 'Oui' : 'Non' },
    {
      label: 'Nombre de chambres',
      valeur: `${d.bedroomCount} chambre${d.bedroomCount > 1 ? 's' : ''}`,
    },
    {
      label: 'Disponible à partir du',
      valeur: d.availableFrom ? (
        <span className="inline-flex items-center gap-1.5">
          <CalendarDays className="size-3.5 text-ink-soft" />
          {formatDate(d.availableFrom)}
        </span>
      ) : (
        'Non précisée'
      ),
    },
    { label: 'Adresse', valeur: d.address?.trim() || 'Non précisée' },
    { label: 'Ville', valeur: d.city?.trim() || 'Non précisée' },
    { label: 'Quartier', valeur: d.district?.trim() || 'Non précisé' },
  ]

  return (
    <div className="mx-auto w-full max-w-[76rem] px-5 pt-8 pb-16 sm:px-8">
      <nav className="mb-5">
        <Link
          to="/logements"
          className="inline-flex items-center gap-1.5 text-[12px] font-medium text-ink-soft transition hover:text-ink"
        >
          <ArrowLeft className="size-3.5" />
          Retour aux logements
        </Link>
      </nav>

      {erreurFavoris && (
        <div
          role="alert"
          className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-white px-4 py-3 text-sm"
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
          className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rust/25 bg-rust-soft/40 px-4 py-3 text-sm text-rust"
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

      <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded-full bg-clay-soft px-2.5 py-1 text-[10px] font-semibold uppercase tracking-[0.1em] text-clay-deep">
              {types[d.type] ?? 'Logement'}
            </span>
            {d.status !== 'APPROVED' && (
              <span className="rounded-full bg-cream-deep px-2.5 py-1 text-[10px] font-semibold uppercase tracking-[0.1em] text-ink-soft">
                {statuts[d.status]}
              </span>
            )}
          </div>
          <h1 className="display mt-4 break-words text-[clamp(1.9rem,3.6vw,3rem)]">{d.title}</h1>
          <p className="mt-4 flex flex-wrap items-center gap-x-2 gap-y-1 text-[13px] text-ink-soft">
            <MapPin className="size-4 shrink-0 text-clay" />
            <span className="break-words">{d.address}</span>
            <span aria-hidden="true">·</span>
            <span>{d.city}</span>
            {d.district && (
              <>
                <span aria-hidden="true">·</span>
                <span>{d.district}</span>
              </>
            )}
          </p>
        </div>
        <div className="flex shrink-0 flex-col items-start gap-3 md:items-end">
          <p className="text-[28px] font-semibold leading-none tracking-[-0.05em]">
            {montant(d.rent)}
            <span className="ml-1 text-[13px] font-normal text-ink-soft">/ mois</span>
          </p>
          {d.status === 'APPROVED' && (
            <BoutonFavori
              logementId={d.id}
              logement={d}
              variante="fiche"
              onError={setErreurFavori}
              onSuccess={() => setErreurFavori('')}
            />
          )}
        </div>
      </div>

      {/* Galerie */}
      <section className="mt-7" aria-label="Galerie de l’annonce">
        {photos.length === 0 || !photo ? (
          <div className="flex min-h-56 flex-col items-center justify-center gap-2 rounded-[1.75rem] border border-dashed border-ink/15 bg-cream/60 px-6 py-12 text-center">
            <ImageOff className="size-7 text-ink-soft" />
            <p className="text-[14px] font-semibold">Aucune image pour cette annonce</p>
            <p className="max-w-sm text-[12px] leading-relaxed text-ink-soft">
              Le propriétaire n’a pas ajouté de photo. Les informations ci-dessous décrivent le logement.
            </p>
          </div>
        ) : (
          <>
            <div className="relative aspect-[16/9] overflow-hidden rounded-[1.75rem] bg-cream-deep">
              <img
                src={photo.url}
                alt={`${d.title} — photo ${indexSur + 1} sur ${photos.length}`}
                className="size-full object-cover"
              />
              {photos.length > 1 && (
                <>
                  <button
                    type="button"
                    aria-label="Photo précédente"
                    onClick={() => setIndex((indexSur - 1 + photos.length) % photos.length)}
                    className="absolute left-3 top-1/2 grid size-9 -translate-y-1/2 place-items-center rounded-full bg-white/90 text-ink shadow transition hover:bg-white"
                  >
                    <ChevronLeft className="size-5" />
                  </button>
                  <button
                    type="button"
                    aria-label="Photo suivante"
                    onClick={() => setIndex((indexSur + 1) % photos.length)}
                    className="absolute right-3 top-1/2 grid size-9 -translate-y-1/2 place-items-center rounded-full bg-white/90 text-ink shadow transition hover:bg-white"
                  >
                    <ChevronRight className="size-5" />
                  </button>
                </>
              )}
              <span
                role="status"
                className="absolute bottom-3 right-3 rounded-full bg-ink/80 px-3 py-1 text-[11px] font-semibold text-cream"
              >
                {indexSur + 1} / {photos.length}
              </span>
            </div>
            {photos.length > 1 && (
              <div className="mt-3 flex flex-wrap gap-2">
                {photos.map((p, i) => (
                  <button
                    key={p.id}
                    type="button"
                    onClick={() => setIndex(i)}
                    aria-label={`Afficher la photo ${i + 1}`}
                    aria-current={i === indexSur ? 'true' : undefined}
                    className={cn(
                      'size-16 overflow-hidden rounded-xl border-2 transition',
                      i === indexSur
                        ? 'border-ink'
                        : 'border-transparent opacity-70 hover:opacity-100',
                    )}
                  >
                    <img src={p.url} alt="" className="size-full object-cover" />
                  </button>
                ))}
              </div>
            )}
          </>
        )}
      </section>

      <div className="mt-8 grid gap-8 lg:grid-cols-[1.55fr_0.85fr]">
        <div>
          <section>
            <h2 className="text-[20px] font-semibold tracking-[-0.03em]">Les informations du logement</h2>
            <dl className="mt-4 grid gap-3 sm:grid-cols-2">
              {infos.map((info) => (
                <div key={info.label} className="rounded-2xl border border-ink/[0.07] bg-white px-4 py-3">
                  <dt className="text-[11px] font-semibold uppercase tracking-[0.08em] text-ink-soft">
                    {info.label}
                  </dt>
                  <dd className="mt-1 break-words text-[13.5px] font-semibold">{info.valeur}</dd>
                </div>
              ))}
            </dl>
          </section>

          <section className="mt-8 border-t border-ink/10 pt-6">
            <h2 className="text-[20px] font-semibold tracking-[-0.03em]">Description</h2>
            {d.description?.trim() ? (
              <p className="mt-3 whitespace-pre-line break-words text-[14.5px] leading-relaxed text-ink-soft">
                {d.description}
              </p>
            ) : (
              <p className="mt-3 text-[13.5px] text-ink-soft">
                Aucune description n’a été renseignée pour ce logement.
              </p>
            )}
          </section>
        </div>

        <aside>
          <div className="sticky top-24 rounded-[1.75rem] border border-ink/[0.07] bg-white p-5 sm:p-6">
            <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-ink-soft">Location</p>
            <p className="mt-2 text-[24px] font-semibold leading-none tracking-[-0.05em]">
              {montant(d.rent)}
              <span className="ml-1 text-[12px] font-normal text-ink-soft">/ mois</span>
            </p>
            <p className="mt-1.5 text-[11.5px] text-ink-soft">
              Dépôt de garantie :{' '}
              <strong>{d.deposit == null ? 'Non indiqué' : montant(d.deposit)}</strong>
            </p>
            <div className="my-4 h-px bg-ink/[0.08]" />
            <ActionBail bien={bien} />
            <p className="mt-4 text-[11px] leading-relaxed text-ink-soft">
              Ces informations proviennent de l’annonce publiée sur TSH. Aucun paiement n’est demandé avant la visite.
            </p>
          </div>
        </aside>
      </div>
    </div>
  )
}
