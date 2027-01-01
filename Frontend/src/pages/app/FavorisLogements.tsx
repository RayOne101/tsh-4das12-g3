import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { BedDouble, Building2, Heart } from 'lucide-react'
import { PageHeader } from '@/components/AppBits'
import { BoutonFavori } from '@/components/BoutonFavori'
import { ButtonLink } from '@/components/ButtonLink'
import { ListingCard } from '@/components/ListingCard'
import { montant, types } from '@/components/LogementsBail'
import { EmptyState, Skeleton } from '@/components/ui'
import { USE_MOCKS } from '@/lib/api'
import { useFavorites } from '@/lib/favorites'
import { useFavorisLogements } from '@/lib/favorisLogements'
import { listings } from '@/lib/data'

/** « Mes favoris » : favoris serveur en mode réel, sélection locale en mode démo. */
export function FavorisLogements() {
  return USE_MOCKS ? <FavorisDemo /> : <FavorisReel />
}

function EnteteFavoris() {
  return (
    <PageHeader
      eyebrow="Tes sélections"
      title="Mes favoris"
      description="Retrouve ici les logements que tu as enregistrés. Une annonce retirée ou repassée en vérification n’y apparaît plus."
      actions={
        <ButtonLink to="/logements" variant="ghost">
          Parcourir les logements
        </ButtonLink>
      }
    />
  )
}

function EtatVideFavoris() {
  return (
    <EmptyState
      icon={<Heart className="size-6" />}
      title="Aucun favori pour le moment"
      description="Ajoute des logements à tes favoris avec le cœur sur le catalogue ou sur la fiche d’un logement : tu les retrouveras ici."
      action={
        <ButtonLink to="/logements" variant="ink" className="btn-sm">
          Découvrir les logements
        </ButtonLink>
      }
    />
  )
}

function FavorisDemo() {
  const { favorites, toggleFavorite } = useFavorites()
  const favoris = listings.filter((listing) => favorites.includes(listing.id))

  return (
    <div className="mx-auto max-w-6xl">
      <EnteteFavoris />
      {favoris.length === 0 ? (
        <EtatVideFavoris />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {favoris.map((listing) => (
            <ListingCard
              key={listing.id}
              listing={listing}
              favorite
              onFavorite={toggleFavorite}
            />
          ))}
        </div>
      )}
    </div>
  )
}

function FavorisReel() {
  const { liste, chargement, erreur, recharger } = useFavorisLogements()
  const [verification, setVerification] = useState(true)
  const [erreurAction, setErreurAction] = useState('')

  // Recharge la vérité serveur à l'entrée : une annonce retirée ou repassée en
  // validation entre-temps ne doit jamais être affichée depuis un état ancien.
  useEffect(() => {
    let actif = true
    setVerification(true)
    void recharger().finally(() => {
      if (actif) setVerification(false)
    })
    return () => {
      actif = false
    }
  }, [recharger])

  const enChargement = verification || chargement

  return (
    <div className="mx-auto max-w-6xl">
      <EnteteFavoris />

      {enChargement ? (
        <div aria-busy="true">
          <p role="status" className="sr-only">
            Chargement de tes favoris…
          </p>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {[0, 1, 2].map((index) => (
              <Skeleton key={index} className="h-72" />
            ))}
          </div>
        </div>
      ) : erreur ? (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-white px-4 py-3 text-sm"
        >
          <span>Impossible de charger tes favoris : {erreur}</span>
          <button type="button" className="btn-ghost btn-sm" onClick={() => void recharger()}>
            Réessayer
          </button>
        </div>
      ) : (
        <>
          {erreurAction && (
            <div
              role="alert"
              className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rust/25 bg-rust-soft/40 px-4 py-3 text-sm text-rust"
            >
              <span>{erreurAction}</span>
              <button type="button" className="btn-ghost btn-sm" onClick={() => setErreurAction('')}>
                Fermer
              </button>
            </div>
          )}

          {liste.length === 0 ? (
            <EtatVideFavoris />
          ) : (
            <>
              <p role="status" className="mb-4 text-sm text-ink-soft">
                {liste.length} logement{liste.length > 1 ? 's' : ''} enregistré{liste.length > 1 ? 's' : ''}
              </p>
              <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {liste.map((item) => (
                  <li key={item.id} className="relative h-full">
                    <Link
                      to={`/logements/${item.id}`}
                      className="block h-full overflow-hidden rounded-[1.75rem] border border-ink/[0.06] bg-white p-2 transition hover:border-sage"
                    >
                      {item.photos?.[0]?.url ? (
                        <img
                          src={item.photos[0].url}
                          alt=""
                          loading="lazy"
                          className="aspect-[5/3] w-full rounded-[1.4rem] object-cover"
                        />
                      ) : (
                        <span className="grid aspect-[5/3] place-items-center rounded-[1.4rem] bg-cream-deep text-sage">
                          <Building2 className="size-10" />
                        </span>
                      )}
                      <div className="space-y-1 p-3">
                        <p className="break-words text-xs text-ink-soft">
                          {types[item.type]} · {[item.district, item.city].filter(Boolean).join(', ')}
                        </p>
                        <h2 className="break-words font-semibold">{item.title}</h2>
                        <p className="flex items-center gap-1.5 text-xs text-ink-soft">
                          <BedDouble className="size-3.5" /> {item.bedroomCount} chambre
                          {item.bedroomCount > 1 ? 's' : ''}
                          {item.furnished && ' · Meublé'}
                        </p>
                        <p className="pt-1 font-semibold">
                          {montant(item.rent)}{' '}
                          <span className="text-xs font-normal text-ink-soft">/ mois</span>
                        </p>
                      </div>
                    </Link>
                    <BoutonFavori
                      logementId={item.id}
                      logement={item}
                      variante="carte"
                      className="absolute right-4 top-4 z-10"
                      onError={setErreurAction}
                      onSuccess={() => setErreurAction('')}
                    />
                  </li>
                ))}
              </ul>
            </>
          )}
        </>
      )}
    </div>
  )
}
