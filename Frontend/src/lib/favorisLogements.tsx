import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { ApiError, USE_MOCKS, logementsApi, type AnnonceBail } from './api'
import { useAuth } from './auth'

type ModeChargement = 'initial' | 'rechargement' | 'silencieux'

interface EtatFavoris {
  subject: string | null
  ids: string[]
  liste: AnnonceBail[]
  chargement: boolean
  erreur: string | null
}

export interface ResultatBascule {
  ok: boolean
  favori?: boolean
  message?: string
}

interface FavorisLogementsContextValue {
  ids: string[]
  liste: AnnonceBail[]
  chargement: boolean
  erreur: string | null
  estFavori: (id: string) => boolean
  estEnAttente: (id: string) => boolean
  basculer: (id: string, logement?: AnnonceBail) => Promise<ResultatBascule>
  recharger: () => Promise<void>
}

const VIDE: ReadonlySet<string> = new Set()

function etatVide(subject: string | null): EtatFavoris {
  return { subject, ids: [], liste: [], chargement: false, erreur: null }
}

function messageErreur(error: unknown) {
  return error instanceof Error && error.message ? error.message : 'Erreur inconnue'
}

const FavorisLogementsContext = createContext<FavorisLogementsContextValue | null>(null)

/**
 * Favoris des annonces de logement en mode réel (jamais de localStorage).
 * L'état est indexé par le sujet Keycloak courant : au changement de compte,
 * les favoris du membre précédent ne sont jamais réutilisés ni affichés.
 */
export function FavorisLogementsProvider({ children }: { children: ReactNode }) {
  const { session } = useAuth()
  const subject = !USE_MOCKS && session?.subject ? session.subject : null

  const [etat, setEtat] = useState<EtatFavoris>(() => etatVide(null))
  const etatRef = useRef(etat)
  const subjectRef = useRef(subject)
  subjectRef.current = subject

  const [enAttente, setEnAttente] = useState<Set<string>>(() => new Set())
  const enAttenteRef = useRef(enAttente)
  const generation = useRef(0)
  const requeteRef = useRef<AbortController | null>(null)

  const appliquer = useCallback((next: EtatFavoris) => {
    etatRef.current = next
    setEtat(next)
  }, [])

  /** Charge la liste serveur. Renvoie null en cas de succès, sinon le message d'erreur. */
  const charger = useCallback(
    async (cible: string, mode: ModeChargement): Promise<string | null> => {
      requeteRef.current?.abort()
      const ctrl = new AbortController()
      requeteRef.current = ctrl
      const gen = ++generation.current

      if (mode === 'initial') {
        appliquer({ ...etatVide(cible), chargement: true })
      } else if (mode === 'rechargement') {
        const prev = etatRef.current
        appliquer(
          prev.subject === cible
            ? { ...prev, chargement: true, erreur: null }
            : { ...etatVide(cible), chargement: true },
        )
      }

      try {
        const liste = await logementsApi.favoris(ctrl.signal)
        if (gen !== generation.current || ctrl.signal.aborted || subjectRef.current !== cible) {
          return null
        }
        appliquer({
          subject: cible,
          ids: liste.map((item) => item.id),
          liste,
          chargement: false,
          erreur: null,
        })
        return null
      } catch (error) {
        if (gen !== generation.current || ctrl.signal.aborted || subjectRef.current !== cible) {
          return null
        }
        const message = messageErreur(error)
        if (mode !== 'silencieux') {
          const prev = etatRef.current
          appliquer(
            prev.subject === cible
              ? { ...prev, chargement: false, erreur: message }
              : { ...etatVide(cible), erreur: message },
          )
        }
        return message
      } finally {
        if (requeteRef.current === ctrl) requeteRef.current = null
      }
    },
    [appliquer],
  )

  useEffect(() => {
    const vide = new Set<string>()
    enAttenteRef.current = vide
    setEnAttente(vide)

    if (!subject) {
      requeteRef.current?.abort()
      generation.current += 1
      appliquer(etatVide(null))
      return
    }

    void charger(subject, 'initial')
    return () => {
      requeteRef.current?.abort()
    }
  }, [subject, charger, appliquer])

  const recharger = useCallback(async () => {
    const cible = subjectRef.current
    if (!cible) return
    await charger(cible, 'rechargement')
  }, [charger])

  const basculer = useCallback(
    async (id: string, logement?: AnnonceBail): Promise<ResultatBascule> => {
      const cible = subjectRef.current
      if (!cible) return { ok: false, message: 'Connecte-toi pour enregistrer tes favoris.' }
      if (enAttenteRef.current.has(id)) return { ok: false, message: '' }
      if (etatRef.current.subject !== cible) {
        return { ok: false, message: 'Tes favoris sont en cours de chargement. Réessaie dans un instant.' }
      }

      const avant = etatRef.current
      const dejaFavori = avant.ids.includes(id)
      const avantItem = avant.liste.find((item) => item.id === id)

      const marquerEnAttente = (actif: boolean) => {
        const next = new Set(enAttenteRef.current)
        if (actif) next.add(id)
        else next.delete(id)
        enAttenteRef.current = next
        setEnAttente(next)
      }
      const modifier = (fn: (prev: EtatFavoris) => EtatFavoris) => {
        if (subjectRef.current !== cible) return
        appliquer(fn(etatRef.current))
      }

      marquerEnAttente(true)
      try {
        if (dejaFavori) {
          modifier((prev) => ({
            ...prev,
            ids: prev.ids.filter((item) => item !== id),
            liste: prev.liste.filter((item) => item.id !== id),
          }))
        } else {
          modifier((prev) => ({
            ...prev,
            ids: prev.ids.includes(id) ? prev.ids : [...prev.ids, id],
            liste:
              logement && !prev.liste.some((item) => item.id === id)
                ? [logement, ...prev.liste]
                : prev.liste,
          }))
        }

        if (dejaFavori) await logementsApi.retirerFavori(id)
        else await logementsApi.ajouterFavori(id)

        if (subjectRef.current !== cible) return { ok: true, favori: !dejaFavori }

        if (!dejaFavori && !logement) {
          const erreur = await charger(cible, 'silencieux')
          if (erreur) {
            return {
              ok: false,
              favori: true,
              message: `Favori enregistré, mais la liste n’a pas pu être actualisée : ${erreur}`,
            }
          }
        }
        return { ok: true, favori: !dejaFavori }
      } catch (error) {
        const toujoursCible = subjectRef.current === cible

        // 409 à l'ajout = déjà favori (autre onglet) ; 404 au retrait = déjà retiré.
        // On ne remet pas l'ancien état : on recharge la vérité serveur.
        if (!dejaFavori && error instanceof ApiError && error.status === 409) {
          const erreur = toujoursCible ? await charger(cible, 'silencieux') : null
          return erreur
            ? {
                ok: false,
                favori: true,
                message: `Ce logement est déjà dans tes favoris, mais la liste n’a pas pu être rechargée : ${erreur}`,
              }
            : { ok: true, favori: true }
        }
        if (dejaFavori && error instanceof ApiError && error.status === 404) {
          const erreur = toujoursCible ? await charger(cible, 'silencieux') : null
          return erreur
            ? {
                ok: false,
                favori: false,
                message: `Ce favori était déjà retiré, mais la liste n’a pas pu être rechargée : ${erreur}`,
              }
            : { ok: true, favori: false }
        }

        // Toute autre erreur : rétablit exactement l'état précédent de ce favori.
        if (toujoursCible) {
          modifier((prev) => {
            if (prev.subject !== cible) return prev
            const ids = dejaFavori
              ? prev.ids.includes(id)
                ? prev.ids
                : [...prev.ids, id]
              : prev.ids.filter((item) => item !== id)
            let liste = prev.liste.filter((item) => item.id !== id)
            if (avantItem) {
              const index = avant.liste.findIndex((item) => item.id === id)
              const copie = [...liste]
              copie.splice(Math.max(0, Math.min(index, copie.length)), 0, avantItem)
              liste = copie
            }
            return { ...prev, ids, liste }
          })
          if (dejaFavori && !avantItem) void charger(cible, 'silencieux')
        }
        return { ok: false, message: messageErreur(error) }
      } finally {
        marquerEnAttente(false)
      }
    },
    [appliquer, charger],
  )

  // Tant que le nouvel état n'est pas celui du sujet courant, on n'expose rien de l'ancien compte.
  const correspond = Boolean(subject) && etat.subject === subject
  const ids = correspond ? etat.ids : []
  const liste = correspond ? etat.liste : []
  const chargement = subject ? (correspond ? etat.chargement : true) : false
  const erreur = correspond ? etat.erreur : null
  const attenteCourante = correspond ? enAttente : VIDE

  const idsSet = useMemo(() => new Set(ids), [ids])
  const estFavori = useCallback((id: string) => idsSet.has(id), [idsSet])
  const estEnAttente = useCallback((id: string) => attenteCourante.has(id), [attenteCourante])

  const value = useMemo<FavorisLogementsContextValue>(
    () => ({ ids, liste, chargement, erreur, estFavori, estEnAttente, basculer, recharger }),
    [ids, liste, chargement, erreur, estFavori, estEnAttente, basculer, recharger],
  )

  return (
    <FavorisLogementsContext.Provider value={value}>{children}</FavorisLogementsContext.Provider>
  )
}

export function useFavorisLogements() {
  const ctx = useContext(FavorisLogementsContext)
  if (!ctx) throw new Error('useFavorisLogements must be used inside FavorisLogementsProvider')
  return ctx
}
