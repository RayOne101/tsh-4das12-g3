import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { ImagePlus, Loader2, X } from 'lucide-react'
import { PageHeader, Panel } from '@/components/AppBits'
import { ButtonLink } from '@/components/ButtonLink'
import {
  CHAMPS_LOGEMENT_INITIAUX,
  ChampsLogement,
  MAX_IMAGES,
  TAILLE_MAX_IMAGE,
  TYPES_IMAGES,
  type ValeursChampsLogement,
} from '@/components/ChampsLogement'
import { ApiError, logementsApi, type MonLogement } from '@/lib/api'

interface ImageChoisie {
  id: string
  file: File
  apercu: string
}

interface EchecEnvoi {
  index: number
  nom: string
  message: string
}

interface BilanEnvoi {
  envoyees: number
  abandonnees: number
}

function messageErreur(error: unknown) {
  return error instanceof Error && error.message ? error.message : 'Erreur inconnue'
}

export function PublierLogement() {
  const [etape, setEtape] = useState<'logement' | 'images'>('logement')
  const [champs, setChamps] = useState<ValeursChampsLogement>(CHAMPS_LOGEMENT_INITIAUX)
  const [images, setImages] = useState<ImageChoisie[]>([])
  const [erreurImages, setErreurImages] = useState('')
  const [annonce, setAnnonce] = useState<MonLogement | null>(null)
  const [envoi, setEnvoi] = useState(false)
  const [erreur, setErreur] = useState('')
  /** Nombre d'images confirmées par une réponse PhotoResponse. */
  const [envoyees, setEnvoyees] = useState(0)
  /** URLs PhotoResponse des images enregistrées (aperçu). */
  const [photos, setPhotos] = useState<string[]>([])
  const [echec, setEchec] = useState<EchecEnvoi | null>(null)
  const [erreurRechargement, setErreurRechargement] = useState('')
  const [bilan, setBilan] = useState<BilanEnvoi | null>(null)

  const imagesRef = useRef(images)
  imagesRef.current = images
  const cleImage = useRef(0)

  useEffect(
    () => () => {
      imagesRef.current.forEach((image) => URL.revokeObjectURL(image.apercu))
    },
    [],
  )

  // Tant que des images ne sont pas enregistrées (en cours ou en échec), quitter la page les abandonne.
  const enAttenteEnvoi = annonce !== null && bilan === null && envoyees < images.length
  useEffect(() => {
    if (!enAttenteEnvoi) return
    const avertir = (event: BeforeUnloadEvent) => {
      event.preventDefault()
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', avertir)
    return () => window.removeEventListener('beforeunload', avertir)
  }, [enAttenteEnvoi])

  function choisirImages(event: ChangeEvent<HTMLInputElement>) {
    const selection = Array.from(event.currentTarget.files ?? [])
    event.currentTarget.value = ''
    if (selection.length === 0) return
    const erreurs: string[] = []
    const suivantes = [...images]
    for (const file of selection) {
      if (!TYPES_IMAGES.includes(file.type)) {
        erreurs.push(`« ${file.name} » : format non accepté (JPEG, PNG ou WebP uniquement).`)
        continue
      }
      if (file.size === 0) {
        erreurs.push(`« ${file.name} » : fichier vide.`)
        continue
      }
      if (file.size > TAILLE_MAX_IMAGE) {
        erreurs.push(`« ${file.name} » : dépasse la taille maximale de 5 Mo.`)
        continue
      }
      if (suivantes.length >= MAX_IMAGES) {
        erreurs.push(`Limite de ${MAX_IMAGES} images par annonce atteinte : « ${file.name} » et les suivantes n’ont pas été ajoutées.`)
        break
      }
      cleImage.current += 1
      suivantes.push({ id: `image-${cleImage.current}`, file, apercu: URL.createObjectURL(file) })
    }
    setImages(suivantes)
    setErreurImages(erreurs.join(' '))
  }

  function retirerImage(image: ImageChoisie) {
    URL.revokeObjectURL(image.apercu)
    setImages((current) => current.filter((item) => item.id !== image.id))
    setErreurImages('')
  }

  /** Relit l'annonce du propriétaire pour connaître les photos réellement enregistrées côté serveur. */
  async function rechargerAnnonce(id: string): Promise<MonLogement> {
    const controller = new AbortController()
    try {
      let page = 0
      let totalPages = 1
      do {
        const resultat = await logementsApi.mesAnnonces(page, controller.signal)
        const trouvee = resultat.content.find((item) => item.id === id)
        if (trouvee) return trouvee
        totalPages = resultat.totalPages
        page += 1
      } while (page < totalPages && page < 50)
    } finally {
      controller.abort()
    }
    throw new Error('Annonce introuvable dans tes annonces.')
  }

  /** Envoie les images à partir de `depart`, une par une ; s'arrête au premier échec. */
  async function envoyerImages(id: string, depart: number) {
    let index = depart
    while (index < images.length) {
      const image = images[index]
      try {
        const photo = await logementsApi.ajouterPhoto(id, image.file)
        index += 1
        setEnvoyees(index)
        setPhotos((current) => [...current, photo.url])
        setEchec(null)
      } catch (error) {
        setEnvoyees(index)
        setEchec({ index, nom: image.file.name, message: messageErreur(error) })
        return
      }
    }
    setEnvoyees(index)
    setEchec(null)
    setBilan({ envoyees: index, abandonnees: images.length - index })
  }

  async function soumettre(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (envoi) return
    if (etape === 'logement') {
      setEtape('images')
      return
    }
    setEnvoi(true)
    setErreur('')
    try {
      const creee = await logementsApi.creer({
        title: champs.titre.trim(),
        description: champs.description.trim(),
        address: champs.adresse.trim(),
        city: champs.ville.trim(),
        district: champs.quartier.trim(),
        rent: Number(champs.loyer),
        deposit: champs.depot.trim() ? Number(champs.depot) : null,
        furnished: champs.meuble,
        bedroomCount: Number(champs.chambres),
        availableFrom: champs.disponible,
        type: champs.type,
      })
      setAnnonce(creee)
      setEnvoyees(0)
      setPhotos([])
      setEchec(null)
      setErreurRechargement('')
      if (images.length === 0) {
        setBilan({ envoyees: 0, abandonnees: 0 })
        return
      }
      await envoyerImages(creee.id, 0)
    } catch (error) {
      const champs = error instanceof ApiError ? Object.values(error.fields).join(' ') : ''
      setErreur(champs || (error instanceof Error ? error.message : "Impossible d’enregistrer l’annonce."))
    } finally {
      setEnvoi(false)
    }
  }

  /**
   * Après un échec ou un délai dépassé, relit l'annonce avant tout nouvel envoi :
   * l'image en échec a pu être enregistrée malgré l'erreur réseau. Si le rechargement
   * échoue, on ne renvoie rien et l'utilisateur relance lui-même.
   */
  async function reessayerEnvoi() {
    if (envoi || !annonce || !echec) return
    setEnvoi(true)
    setErreurRechargement('')
    try {
      let rechargee: MonLogement
      try {
        rechargee = await rechargerAnnonce(annonce.id)
      } catch (error) {
        setErreurRechargement(
          `Impossible de vérifier les images déjà enregistrées (${messageErreur(error)}). Aucune image n’a été renvoyée : réessaie dans un instant.`,
        )
        return
      }
      const enregistrees = rechargee.photos?.length ?? 0
      if (enregistrees < envoyees) {
        setErreurRechargement(
          'Le serveur ne retrouve pas toutes les images déjà confirmées. Aucune image n’a été renvoyée : vérifie ton annonce avant de réessayer.',
        )
        return
      }
      const depart = Math.min(enregistrees, images.length)
      if (depart > envoyees) {
        const retrouvees = (rechargee.photos ?? []).slice(envoyees, depart).map((photo) => photo.url)
        setPhotos((current) => [...current, ...retrouvees])
      }
      setEnvoyees(depart)
      setEchec(null)
      await envoyerImages(annonce.id, depart)
    } finally {
      setEnvoi(false)
    }
  }

  function terminerSansImagesEnEchec() {
    if (envoi) return
    setBilan({ envoyees, abandonnees: images.length - envoyees })
  }

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title={bilan ? 'Annonce envoyée en vérification' : 'Publier un logement'} />
      {bilan ? (
        <Panel>
          <p className="font-semibold">{annonce?.title}</p>
          <p className="mt-2 text-sm">Après validation par la modération, les autres membres pourront trouver ton logement et t’envoyer une demande de bail.</p>
          {images.length === 0 ? (
            <p className="mt-2 text-sm">Aucune image n’a été ajoutée : les images sont facultatives, l’annonce sera publiée sans photo.</p>
          ) : (
            <p role="status" className="mt-2 text-sm">
              Images enregistrées : {bilan.envoyees} sur {images.length}.
              {bilan.abandonnees > 0 && ` Images non envoyées : ${bilan.abandonnees}.`}
            </p>
          )}
          {photos.length > 0 && (
            <div className="mt-4 flex flex-wrap gap-2">
              {photos.map((url, index) => (
                <img key={`${url}-${index}`} src={url} alt={`Photo ${index + 1} enregistrée`} className="size-20 rounded-xl object-cover" />
              ))}
            </div>
          )}
          <ButtonLink to="/app/annonces" variant="ink" className="mt-4">Voir mes annonces</ButtonLink>
        </Panel>
      ) : annonce ? (
        <Panel>
          <p className="font-semibold">{annonce.title}</p>
          <p className="mt-2 text-sm">L’annonce a bien été créée.</p>
          {photos.length > 0 && (
            <div className="mt-4 flex flex-wrap gap-2">
              {photos.map((url, index) => (
                <img key={`${url}-${index}`} src={url} alt={`Photo ${index + 1} enregistrée`} className="size-20 rounded-xl object-cover" />
              ))}
            </div>
          )}
          {envoi && !echec && (
            <p role="status" className="mt-3 flex items-center gap-2 text-sm text-ink-soft">
              <Loader2 className="size-4 animate-spin" />
              Envoi des images ({Math.min(envoyees + 1, images.length)}/{images.length})…
            </p>
          )}
          {envoi && echec && (
            <p role="status" className="mt-3 flex items-center gap-2 text-sm text-ink-soft">
              <Loader2 className="size-4 animate-spin" />
              Vérification des images déjà enregistrées…
            </p>
          )}
          {echec && !envoi && (
            <div className="mt-4 space-y-3 text-sm">
              <p role="alert" className="text-rust">
                L’envoi de « {echec.nom} » a échoué : {echec.message}
              </p>
              <p>
                Images en échec ou non envoyées ({images.length - envoyees}) :{' '}
                {images.slice(echec.index).map((image) => image.file.name).join(', ')}.
              </p>
              <p>
                Quitter cette page maintenant abandonne l’envoi de ces images. Tu peux réessayer, ou terminer sans elles :
                l’annonce restera créée {envoyees === 0
                  ? 'sans image'
                  : `avec ${envoyees} image${envoyees > 1 ? 's' : ''} déjà enregistrée${envoyees > 1 ? 's' : ''}`}
                .
              </p>
              {erreurRechargement && <p role="alert" className="text-rust">{erreurRechargement}</p>}
              <div className="flex flex-wrap gap-2">
                <button type="button" className="btn-primary btn-sm" onClick={reessayerEnvoi} disabled={envoi}>
                  Réessayer l’envoi des images
                </button>
                <button type="button" className="btn-ghost btn-sm" onClick={terminerSansImagesEnEchec} disabled={envoi}>
                  Terminer sans ces images
                </button>
              </div>
            </div>
          )}
        </Panel>
      ) : (
        <Panel>
          <form onSubmit={soumettre} className="space-y-4">
            <div className={etape === 'logement' ? '' : 'hidden'}>
              <ChampsLogement
                valeurs={champs}
                onChange={(champ, valeur) => setChamps((current) => ({ ...current, [champ]: valeur }))}
                disabled={envoi}
              />
            </div>

            {etape === 'images' && (
              <div className="space-y-4">
                <div>
                  <h2 className="text-[17px] font-semibold tracking-[-0.02em]">Images du logement</h2>
                  <p className="mt-1 text-sm text-ink-soft">
                    Les images sont facultatives : tu peux publier sans photo. Jusqu’à {MAX_IMAGES} images, formats JPEG, PNG
                    ou WebP, 5 Mo maximum par image.
                  </p>
                </div>
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                  {images.map((image, index) => (
                    <div key={image.id} className="relative aspect-[4/3] overflow-hidden rounded-xl border border-ink/10 bg-cream">
                      <img src={image.apercu} alt={`Aperçu de ${image.file.name}`} className="size-full object-cover" />
                      {index === 0 && (
                        <span className="absolute bottom-1.5 left-1.5 rounded-full bg-ink/85 px-2 py-0.5 text-[8.5px] font-semibold text-cream">
                          Image principale
                        </span>
                      )}
                      <button
                        type="button"
                        onClick={() => retirerImage(image)}
                        disabled={envoi}
                        aria-label={`Retirer ${image.file.name}`}
                        title={`Retirer ${image.file.name}`}
                        className="absolute right-1.5 top-1.5 grid size-6 place-items-center rounded-full bg-white/90 text-rust hover:bg-white"
                      >
                        <X className="size-3" />
                      </button>
                    </div>
                  ))}
                  {images.length < MAX_IMAGES && (
                    <label className="flex aspect-[4/3] cursor-pointer flex-col items-center justify-center gap-1.5 rounded-xl border border-dashed border-ink/20 bg-cream/50 text-ink-soft transition hover:border-ink/40 hover:text-ink">
                      <ImagePlus className="size-5" />
                      <span className="text-[11.5px] font-semibold">Ajouter des images</span>
                      <span className="text-[10px]">{images.length} / {MAX_IMAGES}</span>
                      <input
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        multiple
                        className="sr-only"
                        onChange={choisirImages}
                        disabled={envoi}
                      />
                    </label>
                  )}
                </div>
                {images.length > 0 && (
                  <p className="text-[11.5px] text-ink-soft">
                    {images.length} / {MAX_IMAGES} images sélectionnées. La première sera l’image principale.
                  </p>
                )}
                {erreurImages && <p role="alert" className="text-sm text-rust">{erreurImages}</p>}
              </div>
            )}

            {erreur && <p role="alert" className="text-sm text-rust">{erreur}</p>}

            <div className="flex flex-wrap items-center gap-2">
              {etape === 'images' && (
                <button
                  type="button"
                  className="btn-ghost"
                  disabled={envoi}
                  onClick={() => {
                    setEtape('logement')
                    setErreur('')
                    setErreurImages('')
                  }}
                >
                  Retour au logement
                </button>
              )}
              <button type="submit" className="btn-primary" disabled={envoi}>
                {etape === 'logement'
                  ? 'Continuer vers les images'
                  : envoi
                    ? 'Envoi en cours…'
                    : images.length === 0
                      ? 'Publier sans image'
                      : `Publier avec ${images.length} image${images.length > 1 ? 's' : ''}`}
              </button>
            </div>
          </form>
        </Panel>
      )}
    </div>
  )
}
