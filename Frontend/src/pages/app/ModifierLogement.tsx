import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { AlertTriangle, ArrowLeft, CheckCircle2, ImagePlus, Loader2, X } from 'lucide-react'
import { PageHeader, Panel } from '@/components/AppBits'
import { ButtonLink } from '@/components/ButtonLink'
import {
  CHAMPS_LOGEMENT_INITIAUX,
  ChampsLogement,
  MAX_IMAGES,
  TAILLE_MAX_IMAGE,
  TYPES_IMAGES,
  type ChampLogement,
  type ValeursChampsLogement,
} from '@/components/ChampsLogement'
import {
  ApiError,
  USE_MOCKS,
  logementsApi,
  type DetailLogement,
  type ModificationLogement,
  type PhotoLogement,
  type StatutAnnonceLogement,
} from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { useToast } from '@/lib/toast'

const statuts: Record<StatutAnnonceLogement, string> = {
  PENDING: 'En vérification',
  APPROVED: 'En ligne',
  REJECTED: 'Refusée',
  REMOVED: 'Retirée',
}

/** Champs comparés par MS-Contract à l'activation d'un brouillon (loyer, dépôt, adresse complète). */
const CHAMPS_CONDITIONS_BAIL: (keyof ModificationLogement)[] = [
  'rent',
  'deposit',
  'address',
  'city',
  'district',
]

const CLES_COMPAREES: (keyof ModificationLogement)[] = [
  'title',
  'description',
  'address',
  'city',
  'district',
  'rent',
  'deposit',
  'furnished',
  'bedroomCount',
  'availableFrom',
  'type',
]

interface ImageChoisie {
  id: string
  file: File
  apercu: string
}

type OperationEchec = 'champs' | 'suppression' | 'ajout'

interface Echec {
  operation: OperationEchec
  message: string
  cible?: string
}

function messageErreur(error: unknown) {
  return error instanceof Error && error.message ? error.message : 'Erreur inconnue'
}

function messageErreurChamps(error: unknown) {
  if (error instanceof ApiError) {
    const champs = Object.values(error.fields).join(' ')
    return champs || error.message
  }
  return messageErreur(error)
}

function valeursDepuisDetail(detail: DetailLogement): ValeursChampsLogement {
  return {
    titre: detail.title,
    type: detail.type,
    chambres: String(detail.bedroomCount),
    description: detail.description ?? '',
    adresse: detail.address,
    ville: detail.city,
    quartier: detail.district ?? '',
    loyer: String(detail.rent),
    depot: detail.deposit == null ? '' : String(detail.deposit),
    disponible: detail.availableFrom ?? '',
    meuble: detail.furnished,
  }
}

function donneesDepuisValeurs(valeurs: ValeursChampsLogement): ModificationLogement {
  const description = valeurs.description.trim()
  const quartier = valeurs.quartier.trim()
  const depot = valeurs.depot.trim()
  return {
    title: valeurs.titre.trim(),
    description: description || null,
    address: valeurs.adresse.trim(),
    city: valeurs.ville.trim(),
    district: quartier || null,
    rent: Number(valeurs.loyer),
    deposit: depot === '' ? null : Number(depot),
    furnished: valeurs.meuble,
    bedroomCount: Number(valeurs.chambres),
    availableFrom: valeurs.disponible,
    type: valeurs.type,
  }
}

function donneesDepuisDetail(detail: DetailLogement): ModificationLogement {
  return {
    title: detail.title.trim(),
    description: detail.description?.trim() || null,
    address: detail.address.trim(),
    city: detail.city.trim(),
    district: detail.district?.trim() || null,
    rent: detail.rent,
    deposit: detail.deposit,
    furnished: detail.furnished,
    bedroomCount: detail.bedroomCount,
    availableFrom: detail.availableFrom ?? '',
    type: detail.type,
  }
}

function clesDifferentes(a: ModificationLogement, b: ModificationLogement) {
  return CLES_COMPAREES.filter((cle) => a[cle] !== b[cle])
}

/** En mode démo, l'édition réelle n'est pas proposée (les boutons de la démo restent inchangés). */
export function ModifierLogement() {
  return USE_MOCKS ? <Navigate to="/app/annonces" replace /> : <ModifierLogementReel />
}

function ModifierLogementReel() {
  const { id } = useParams<{ id: string }>()
  const { session } = useAuth()
  const { toast } = useToast()

  const [detail, setDetail] = useState<DetailLogement>()
  const [valeurs, setValeurs] = useState<ValeursChampsLogement>(CHAMPS_LOGEMENT_INITIAUX)
  const [chargement, setChargement] = useState(true)
  const [erreurChargement, setErreurChargement] = useState<{
    introuvable: boolean
    message: string
  } | null>(null)
  const [revision, setRevision] = useState(0)

  const [supprimees, setSupprimees] = useState<Set<string>>(new Set())
  const [images, setImages] = useState<ImageChoisie[]>([])
  const [erreurImages, setErreurImages] = useState('')

  const [enregistrement, setEnregistrement] = useState(false)
  const [verification, setVerification] = useState(false)
  const [echec, setEchec] = useState<Echec | null>(null)
  const [erreurReessai, setErreurReessai] = useState('')
  const [confirmation, setConfirmation] = useState<string[] | null>(null)
  const [info, setInfo] = useState('')
  const [succes, setSucces] = useState<{ statut: StatutAnnonceLogement; titre: string } | null>(null)

  const cleImage = useRef(0)
  const imagesRef = useRef(images)
  imagesRef.current = images

  useEffect(
    () => () => {
      imagesRef.current.forEach((image) => URL.revokeObjectURL(image.apercu))
    },
    [],
  )

  useEffect(() => {
    if (!id) {
      setChargement(false)
      setErreurChargement({ introuvable: true, message: '' })
      return
    }
    const ctrl = new AbortController()
    setChargement(true)
    setErreurChargement(null)
    setDetail(undefined)
    setSucces(null)
    setEchec(null)
    setErreurReessai('')
    setConfirmation(null)
    setInfo('')
    setErreurImages('')
    setSupprimees(new Set())
    setImages((current) => {
      current.forEach((image) => URL.revokeObjectURL(image.apercu))
      return []
    })
    logementsApi
      .detailComplet(id, ctrl.signal)
      .then((data) => {
        if (ctrl.signal.aborted) return
        if (data.id !== id) throw new Error('Réponse inattendue du service.')
        setDetail(data)
        setValeurs(valeursDepuisDetail(data))
        setChargement(false)
      })
      .catch((error: unknown) => {
        if (ctrl.signal.aborted) return
        setChargement(false)
        if (error instanceof ApiError && error.status === 404) {
          setErreurChargement({ introuvable: true, message: '' })
        } else {
          setErreurChargement({ introuvable: false, message: messageErreur(error) })
        }
      })
    return () => ctrl.abort()
  }, [id, revision])

  // Avertit avant de quitter tant que des opérations restent en échec (ou en cours d'enregistrement).
  const avertirQuitter = !succes && (echec !== null || enregistrement)
  useEffect(() => {
    if (!avertirQuitter) return
    const avantFermeture = (event: BeforeUnloadEvent) => {
      event.preventDefault()
      event.returnValue = ''
    }
    const clicLien = (event: MouseEvent) => {
      if (
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey
      ) {
        return
      }
      const cible = event.target instanceof Element ? event.target.closest('a[href]') : null
      if (!cible || cible.getAttribute('target') === '_blank') return
      const href = cible.getAttribute('href') ?? ''
      if (!href || href.startsWith('#')) return
      const ok = window.confirm(
        'Des opérations sur cette annonce n’ont pas encore abouti. Quitter maintenant abandonne celles qui restent. Continuer ?',
      )
      if (!ok) {
        event.preventDefault()
        event.stopPropagation()
      }
    }
    window.addEventListener('beforeunload', avantFermeture)
    document.addEventListener('click', clicLien, true)
    return () => {
      window.removeEventListener('beforeunload', avantFermeture)
      document.removeEventListener('click', clicLien, true)
    }
  }, [avertirQuitter])

  if (chargement) {
    return (
      <div className="mx-auto max-w-2xl">
        <PageHeader eyebrow="Modification de l’annonce" title="Modifier mon logement" />
        <Panel>
          <p role="status" className="text-sm text-ink-soft">
            Chargement de l’annonce…
          </p>
        </Panel>
      </div>
    )
  }

  if (erreurChargement) {
    return (
      <div className="mx-auto max-w-2xl">
        <PageHeader eyebrow="Modification de l’annonce" title="Modifier mon logement" />
        <Panel>
          {erreurChargement.introuvable ? (
            <>
              <p className="font-semibold">Annonce introuvable</p>
              <p className="mt-2 text-sm text-ink-soft">
                Cette annonce n’existe plus, a été retirée ou n’est pas accessible depuis ton compte.
              </p>
            </>
          ) : (
            <div role="alert" className="flex flex-wrap items-center justify-between gap-3 text-sm">
              <span>Impossible de charger cette annonce : {erreurChargement.message}</span>
              <button
                type="button"
                className="btn-ghost btn-sm"
                onClick={() => setRevision((value) => value + 1)}
              >
                Réessayer
              </button>
            </div>
          )}
          <ButtonLink to="/app/annonces" variant="ink" className="mt-4">
            <ArrowLeft className="size-4" />
            Retour à mes annonces
          </ButtonLink>
        </Panel>
      </div>
    )
  }

  if (!id || !detail || detail.id !== id) {
    return (
      <div className="mx-auto max-w-2xl">
        <PageHeader eyebrow="Modification de l’annonce" title="Modifier mon logement" />
        <Panel>
          <p role="status" className="text-sm text-ink-soft">
            Chargement de l’annonce…
          </p>
        </Panel>
      </div>
    )
  }

  const annonce = detail
  const annonceId = id

  // Seul le propriétaire agit depuis cette page ; le backend conserve les droits admin.
  if (!session?.subject || session.subject !== detail.ownerId) {
    return (
      <div className="mx-auto max-w-2xl">
        <PageHeader eyebrow="Modification de l’annonce" title="Modifier mon logement" />
        <Panel>
          <p role="alert" className="text-sm font-medium">
            Tu ne peux modifier que tes propres annonces.
          </p>
          <ButtonLink to="/app/annonces" variant="ink" className="mt-4">
            <ArrowLeft className="size-4" />
            Retour à mes annonces
          </ButtonLink>
        </Panel>
      </div>
    )
  }

  const formulaireVerrouille = enregistrement || echec !== null
  const donneesBase = donneesDepuisDetail(detail)
  const donneesActuelles = donneesDepuisValeurs(valeurs)
  const modifs = clesDifferentes(donneesBase, donneesActuelles)
  const modifsConditionsBail = modifs.filter((cle) => CHAMPS_CONDITIONS_BAIL.includes(cle))
  const photosConservees = detail.photos.filter((photo) => !supprimees.has(photo.id))
  const photosRetirees = detail.photos.filter((photo) => supprimees.has(photo.id))
  const totalImages = photosConservees.length + images.length
  const aDesChangements = modifs.length > 0 || photosRetirees.length > 0 || images.length > 0

  function modifierChamp<K extends ChampLogement>(champ: K, valeur: ValeursChampsLogement[K]) {
    setValeurs((current) => ({ ...current, [champ]: valeur }))
    setConfirmation(null)
    setInfo('')
  }

  function choisirImages(event: ChangeEvent<HTMLInputElement>) {
    const selection = Array.from(event.currentTarget.files ?? [])
    event.currentTarget.value = ''
    if (selection.length === 0) return
    const erreurs: string[] = []
    const suivantes = [...images]
    const dejaPresentes = photosConservees.length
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
      if (dejaPresentes + suivantes.length >= MAX_IMAGES) {
        erreurs.push(
          `Limite de ${MAX_IMAGES} images par annonce atteinte : « ${file.name} » et les suivantes n’ont pas été ajoutées.`,
        )
        break
      }
      cleImage.current += 1
      suivantes.push({
        id: `image-${cleImage.current}`,
        file,
        apercu: URL.createObjectURL(file),
      })
    }
    setImages(suivantes)
    setErreurImages(erreurs.join(' '))
    setConfirmation(null)
    setInfo('')
  }

  function retirerImage(image: ImageChoisie) {
    URL.revokeObjectURL(image.apercu)
    setImages((current) => current.filter((item) => item.id !== image.id))
    setErreurImages('')
    setConfirmation(null)
    setInfo('')
  }

  function retirerPhotoExistante(photoId: string) {
    setSupprimees((current) => new Set(current).add(photoId))
    setErreurImages('')
    setConfirmation(null)
    setInfo('')
  }

  function retablirPhotoExistante(photoId: string) {
    if (totalImages >= MAX_IMAGES) {
      setErreurImages(
        `Limite de ${MAX_IMAGES} images par annonce atteinte : retire d’abord une autre image pour rétablir celle-ci.`,
      )
      return
    }
    setSupprimees((current) => {
      const next = new Set(current)
      next.delete(photoId)
      return next
    })
    setErreurImages('')
    setConfirmation(null)
    setInfo('')
  }

  /**
   * Applique les modifications dans un ordre sûr : champs texte (PUT), puis suppression
   * des photos retirées, puis ajout des nouvelles images. S'arrête au premier échec
   * sans rejouer ce qui a déjà réussi.
   */
  async function executerEnregistrement(
    depart: DetailLogement,
    suppressionsDepart: Set<string>,
    imagesDepart: ImageChoisie[],
    valeursDepart: ValeursChampsLogement,
  ) {
    setEnregistrement(true)
    setEchec(null)
    setErreurReessai('')
    setConfirmation(null)
    setInfo('')
    try {
      let courant = depart
      const cible = donneesDepuisValeurs(valeursDepart)

      if (clesDifferentes(donneesDepuisDetail(courant), cible).length > 0) {
        try {
          const reponse = await logementsApi.modifier(courant.id, cible)
          courant = {
            ...courant,
            ...cible,
            status: reponse.status,
          }
          setDetail(courant)
        } catch (error) {
          setEchec({ operation: 'champs', message: messageErreurChamps(error) })
          return
        }
      }

      const photosASupprimer = courant.photos.filter((photo) => suppressionsDepart.has(photo.id))
      for (const photo of photosASupprimer) {
        try {
          await logementsApi.supprimerPhoto(courant.id, photo.id)
        } catch (error) {
          setDetail(courant)
          setEchec({
            operation: 'suppression',
            cible: photo.id,
            message: messageErreurChamps(error),
          })
          return
        }
        courant = {
          ...courant,
          photos: courant.photos.filter((item) => item.id !== photo.id),
          status: 'PENDING',
        }
        setDetail(courant)
        setSupprimees((current) => {
          const next = new Set(current)
          next.delete(photo.id)
          return next
        })
      }

      for (const image of imagesDepart) {
        try {
          const photo = await logementsApi.ajouterPhoto(courant.id, image.file)
          courant = {
            ...courant,
            photos: [...courant.photos, photo],
            status: 'PENDING',
          }
          setDetail(courant)
          setImages((current) => current.filter((item) => item.id !== image.id))
          URL.revokeObjectURL(image.apercu)
        } catch (error) {
          setDetail(courant)
          setEchec({
            operation: 'ajout',
            cible: image.id,
            message: `« ${image.file.name} » : ${messageErreurChamps(error)}`,
          })
          return
        }
      }

      setDetail(courant)
      setSupprimees(new Set())
      setImages([])
      setSucces({ statut: courant.status, titre: courant.title })
      toast('Annonce enregistrée.', 'success')
    } finally {
      setEnregistrement(false)
    }
  }

  function soumettre(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (formulaireVerrouille || succes || confirmation) return
    setInfo('')
    setErreurImages('')
    if (!aDesChangements) {
      setInfo('Aucune modification à enregistrer.')
      return
    }

    const messages: string[] = []
    if (annonce.status === 'APPROVED' || annonce.status === 'REJECTED') {
      messages.push(
        'Cette modification va replacer l’annonce en vérification : elle ne sera plus visible publiquement tant qu’elle n’est pas approuvée.',
      )
    }
    if (modifsConditionsBail.length > 0) {
      messages.push(
        'Les conditions du bail changent (loyer, dépôt ou adresse) : les baux en brouillon liés à cette annonce ne pourront plus être activés et devront être recréés. Les baux actifs ne sont pas modifiés.',
      )
    }
    if (messages.length > 0) {
      setConfirmation(messages)
      return
    }
    void executerEnregistrement(annonce, supprimees, images, valeurs)
  }

  function confirmerEnregistrement() {
    if (enregistrement) return
    void executerEnregistrement(annonce, supprimees, images, valeurs)
  }

  /**
   * Après un échec, relit l'annonce côté serveur pour ne renvoyer que ce qui manque :
   * pas de second PUT si les champs sont déjà à jour, pas de suppression déjà faite,
   * et pas de nouvel envoi d'une image qui aurait en réalité été enregistrée.
   */
  async function reessayer() {
    if (enregistrement || !echec) return
    setEnregistrement(true)
    setVerification(true)
    setErreurReessai('')
    try {
      let recharge: DetailLogement
      try {
        recharge = await logementsApi.detailComplet(annonceId, new AbortController().signal)
      } catch (error) {
        setErreurReessai(
          `Impossible de vérifier les opérations déjà enregistrées (${messageErreur(error)}). Rien n’a été renvoyé : réessaie dans un instant.`,
        )
        return
      }
      if (recharge.id !== annonceId) {
        setErreurReessai(
          'Le service a renvoyé une annonce inattendue. Rien n’a été renvoyé : recharge la page avant de réessayer.',
        )
        return
      }

      const idsServeur = new Set(recharge.photos.map((photo) => photo.id))
      const prochainesSuppressions = new Set(
        [...supprimees].filter((photoId) => idsServeur.has(photoId)),
      )
      let imagesRestantes = images

      if (echec.operation === 'ajout' && images.length > 0) {
        // L'envoi en échec (timeout, coupure) a pu aboutir côté serveur : les photos
        // en plus par rapport à notre dernier état connu correspondent aux premiers
        // fichiers encore en attente, dans l'ordre d'envoi.
        const idsConnus = new Set(annonce.photos.map((photo) => photo.id))
        const extras = recharge.photos.filter((photo) => !idsConnus.has(photo.id))
        if (extras.length > 0) {
          const retirees = images.slice(0, Math.min(extras.length, images.length))
          retirees.forEach((image) => URL.revokeObjectURL(image.apercu))
          imagesRestantes = images.slice(retirees.length)
          setImages(imagesRestantes)
        }
      }

      setDetail(recharge)
      setSupprimees(prochainesSuppressions)
      setEchec(null)
      setVerification(false)
      await executerEnregistrement(recharge, prochainesSuppressions, imagesRestantes, valeurs)
    } finally {
      setVerification(false)
      setEnregistrement(false)
    }
  }

  if (succes) {
    return (
      <div className="mx-auto max-w-2xl">
        <PageHeader eyebrow="Modification de l’annonce" title="Annonce modifiée" />
        <Panel>
          <div className="flex items-start gap-3">
            <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-sage" />
            <div>
              <p className="font-semibold">{succes.titre}</p>
              <p role="status" className="mt-2 text-sm">
                Ta modification a bien été enregistrée. Statut actuel :{' '}
                <strong>{statuts[succes.statut]}</strong>.
              </p>
              {succes.statut === 'PENDING' && (
                <p className="mt-1 text-sm text-ink-soft">
                  L’annonce est en vérification : elle n’apparaît plus publiquement tant qu’un
                  modérateur ne l’a pas approuvée.
                </p>
              )}
            </div>
          </div>
          <div className="mt-4 flex flex-wrap gap-2">
            <ButtonLink to="/app/annonces" variant="ink">
              Voir mes annonces
            </ButtonLink>
            <ButtonLink to={`/logements/${annonce.id}`} variant="ghost">
              Voir l’annonce
            </ButtonLink>
          </div>
        </Panel>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-2xl">
      <nav className="mb-3">
        <Link
          to="/app/annonces"
          className="inline-flex items-center gap-1.5 text-[12px] font-medium text-ink-soft transition hover:text-ink"
        >
          <ArrowLeft className="size-3.5" />
          Mes annonces
        </Link>
      </nav>
      <PageHeader
        eyebrow="Modification de l’annonce"
        title="Modifier mon logement"
        description="Les champs sont préremplis avec l’annonce actuelle. Tu peux aussi retirer des photos existantes ou en ajouter de nouvelles."
      />
      <Panel>
        <form onSubmit={soumettre}>
          <div className="mb-4 flex flex-wrap items-center gap-2 text-xs">
            <span className="rounded-full bg-cream-deep px-2.5 py-1 font-semibold text-ink-soft">
              Statut actuel : {statuts[detail.status]}
            </span>
          </div>

          <ChampsLogement
            valeurs={valeurs}
            onChange={modifierChamp}
            disabled={formulaireVerrouille}
          />

          <div className="mt-6 border-t border-ink/10 pt-5">
            <h2 className="text-[17px] font-semibold tracking-[-0.02em]">Images du logement</h2>
            <p className="mt-1 text-sm text-ink-soft">
              Jusqu’à {MAX_IMAGES} images au total, formats JPEG, PNG ou WebP, 5 Mo maximum par
              image. La première image conservée (ou ajoutée) sera l’image principale.
            </p>

            <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
              {photosConservees.map((photo: PhotoLogement, index) => (
                <div
                  key={photo.id}
                  className="relative aspect-[4/3] overflow-hidden rounded-xl border border-ink/10 bg-cream"
                >
                  <img
                    src={photo.url}
                    alt={`Photo existante ${index + 1}`}
                    className="size-full object-cover"
                  />
                  {index === 0 && (
                    <span className="absolute bottom-1.5 left-1.5 rounded-full bg-ink/85 px-2 py-0.5 text-[8.5px] font-semibold text-cream">
                      Image principale
                    </span>
                  )}
                  <button
                    type="button"
                    onClick={() => retirerPhotoExistante(photo.id)}
                    disabled={formulaireVerrouille}
                    aria-label={`Retirer la photo existante ${index + 1}`}
                    title="Retirer cette photo"
                    className="absolute right-1.5 top-1.5 grid size-6 place-items-center rounded-full bg-white/90 text-rust hover:bg-white disabled:opacity-50"
                  >
                    <X className="size-3" />
                  </button>
                </div>
              ))}

              {images.map((image, index) => (
                <div
                  key={image.id}
                  className="relative aspect-[4/3] overflow-hidden rounded-xl border border-ink/10 bg-cream"
                >
                  <img
                    src={image.apercu}
                    alt={`Aperçu de ${image.file.name}`}
                    className="size-full object-cover"
                  />
                  {photosConservees.length === 0 && index === 0 && (
                    <span className="absolute bottom-1.5 left-1.5 rounded-full bg-ink/85 px-2 py-0.5 text-[8.5px] font-semibold text-cream">
                      Image principale
                    </span>
                  )}
                  <button
                    type="button"
                    onClick={() => retirerImage(image)}
                    disabled={formulaireVerrouille}
                    aria-label={`Retirer ${image.file.name}`}
                    title={`Retirer ${image.file.name}`}
                    className="absolute right-1.5 top-1.5 grid size-6 place-items-center rounded-full bg-white/90 text-rust hover:bg-white disabled:opacity-50"
                  >
                    <X className="size-3" />
                  </button>
                </div>
              ))}

              {totalImages < MAX_IMAGES && (
                <label className="flex aspect-[4/3] cursor-pointer flex-col items-center justify-center gap-1.5 rounded-xl border border-dashed border-ink/20 bg-cream/50 text-ink-soft transition hover:border-ink/40 hover:text-ink">
                  <ImagePlus className="size-5" />
                  <span className="text-[11.5px] font-semibold">Ajouter des images</span>
                  <span className="text-[10px]">
                    {totalImages} / {MAX_IMAGES}
                  </span>
                  <input
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    multiple
                    className="sr-only"
                    onChange={choisirImages}
                    disabled={formulaireVerrouille}
                  />
                </label>
              )}
            </div>

            <p className="mt-2 text-[11.5px] text-ink-soft">
              {totalImages} / {MAX_IMAGES} images conservées ou ajoutées.
            </p>

            {photosRetirees.length > 0 && (
              <div className="mt-4 rounded-xl border border-dashed border-rust/30 bg-rust-soft/30 p-3">
                <p className="text-sm font-semibold text-rust">
                  Photos retirées avant enregistrement ({photosRetirees.length})
                </p>
                <p className="mt-1 text-[11.5px] text-ink-soft">
                  Elles seront supprimées de l’annonce et du stockage à l’enregistrement. Tu peux
                  encore les rétablir.
                </p>
                <div className="mt-3 flex flex-wrap gap-3">
                  {photosRetirees.map((photo) => (
                    <div key={photo.id} className="w-24">
                      <img
                        src={photo.url}
                        alt="Photo retirée"
                        className="aspect-[4/3] w-full rounded-lg object-cover opacity-50"
                      />
                      <button
                        type="button"
                        className="btn-ghost btn-sm mt-1 w-full"
                        onClick={() => retablirPhotoExistante(photo.id)}
                        disabled={formulaireVerrouille}
                      >
                        Rétablir
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {erreurImages && (
              <p role="alert" className="mt-2 text-sm text-rust">
                {erreurImages}
              </p>
            )}
          </div>

          {info && (
            <p role="status" className="mt-4 text-sm text-ink-soft">
              {info}
            </p>
          )}

          {echec && (
            <div
              role="alert"
              className="mt-4 space-y-3 rounded-xl border border-rust/30 bg-rust-soft/40 p-4 text-sm"
            >
              <p className="flex items-start gap-2 font-semibold text-rust">
                <AlertTriangle className="mt-0.5 size-4 shrink-0" />
                {echec.operation === 'champs' && 'Les informations du logement n’ont pas été enregistrées.'}
                {echec.operation === 'suppression' &&
                  'Une photo retirée n’a pas pu être supprimée.'}
                {echec.operation === 'ajout' && 'Une image n’a pas pu être envoyée.'}
              </p>
              <p role="alert" className="text-rust">
                {echec.message}
              </p>
              <p>
                Les opérations déjà réussies sont conservées et ne seront pas rejouées. Réessayer
                vérifie d’abord l’état de l’annonce sur le serveur, puis reprend uniquement ce qui
                reste à enregistrer.
              </p>
              {erreurReessai && (
                <p role="alert" className="text-rust">
                  {erreurReessai}
                </p>
              )}
              <button
                type="button"
                className="btn-primary btn-sm"
                onClick={() => void reessayer()}
                disabled={enregistrement}
              >
                {enregistrement && verification ? (
                  <>
                    <Loader2 className="size-4 animate-spin" />
                    Vérification…
                  </>
                ) : enregistrement ? (
                  'Reprise…'
                ) : (
                  'Réessayer'
                )}
              </button>
            </div>
          )}

          {confirmation && (
            <div
              role="alertdialog"
              aria-labelledby="confirmation-enregistrement"
              className="mt-4 space-y-3 rounded-xl border border-clay/40 bg-clay-soft/50 p-4 text-sm"
            >
              <p id="confirmation-enregistrement" className="font-semibold">
                Confirmer l’enregistrement ?
              </p>
              {confirmation.map((message) => (
                <p key={message}>{message}</p>
              ))}
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  className="btn-primary btn-sm"
                  onClick={confirmerEnregistrement}
                  disabled={enregistrement}
                >
                  Confirmer l’enregistrement
                </button>
                <button
                  type="button"
                  className="btn-ghost btn-sm"
                  onClick={() => setConfirmation(null)}
                  disabled={enregistrement}
                >
                  Annuler
                </button>
              </div>
            </div>
          )}

          <div className="mt-6 flex flex-wrap items-center gap-2 border-t border-ink/10 pt-5">
            <button
              type="submit"
              className="btn-primary"
              disabled={formulaireVerrouille || confirmation !== null}
            >
              {enregistrement ? 'Enregistrement…' : 'Enregistrer les modifications'}
            </button>
            <Link to="/app/annonces" className="btn-ghost">
              Annuler
            </Link>
          </div>
        </form>
      </Panel>
    </div>
  )
}
