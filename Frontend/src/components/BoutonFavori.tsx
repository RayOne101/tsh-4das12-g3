import { useState, type MouseEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { Heart, Loader2 } from 'lucide-react'
import type { AnnonceBail } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { useFavorisLogements } from '@/lib/favorisLogements'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

/**
 * Cœur d'ajout/retrait des favoris logements (mode réel uniquement).
 * Visiteur : propose la connexion et revient sur la page courante.
 * Membre : bascule optimiste via le provider, avec rollback et message en cas d'erreur.
 */
export function BoutonFavori({
  logementId,
  logement,
  variante = 'carte',
  className,
  disabled = false,
  onError,
  onSuccess,
}: {
  logementId: string
  logement?: AnnonceBail
  variante?: 'carte' | 'fiche'
  className?: string
  disabled?: boolean
  onError?: (message: string) => void
  onSuccess?: (favori: boolean) => void
}) {
  const { isAuthenticated } = useAuth()
  const { estFavori, estEnAttente, basculer } = useFavorisLogements()
  const { toast } = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [erreurLocale, setErreurLocale] = useState('')

  const favori = isAuthenticated ? estFavori(logementId) : false
  const enAttente = estEnAttente(logementId)

  function signalerErreur(message: string) {
    if (onError) onError(message)
    else {
      setErreurLocale(message)
      toast(message, 'error')
    }
  }

  async function cliquer(event: MouseEvent<HTMLButtonElement>) {
    event.preventDefault()
    event.stopPropagation()
    if (disabled || enAttente) return

    if (!isAuthenticated) {
      toast('Connecte-toi pour enregistrer tes logements favoris.', 'info')
      const retour = encodeURIComponent(location.pathname + location.search)
      navigate(`/connexion?returnTo=${retour}`)
      return
    }

    if (onError) onError('')
    setErreurLocale('')
    const resultat = await basculer(logementId, logement)
    if (!resultat.ok) {
      if (resultat.message) signalerErreur(resultat.message)
      return
    }
    if (resultat.favori) toast('Ajouté à tes favoris.', 'success')
    else toast('Retiré de tes favoris.', 'info')
    onSuccess?.(Boolean(resultat.favori))
  }

  if (variante === 'fiche') {
    return (
      <span className="inline-flex flex-col items-start gap-1 md:items-end">
        <button
          type="button"
          onClick={(event) => void cliquer(event)}
          aria-label={favori ? 'Retirer des favoris' : 'Ajouter aux favoris'}
          aria-pressed={favori}
          aria-busy={enAttente || undefined}
          disabled={disabled || enAttente}
          className={cn(
            'btn-ghost btn-sm',
            favori && 'border-clay/40 bg-clay-soft/60',
            className,
          )}
        >
          {enAttente ? (
            <Loader2 className="size-4 animate-spin" />
          ) : (
            <Heart className={cn('size-4', favori && 'fill-clay text-clay')} />
          )}
          {favori ? 'Enregistré' : 'Enregistrer'}
        </button>
        {erreurLocale && (
          <span role="alert" className="max-w-xs text-left text-[11.5px] text-rust md:text-right">
            {erreurLocale}
          </span>
        )}
      </span>
    )
  }

  return (
    <button
      type="button"
      onClick={(event) => void cliquer(event)}
      aria-label={favori ? 'Retirer des favoris' : 'Ajouter aux favoris'}
      aria-pressed={favori}
      aria-busy={enAttente || undefined}
      title={isAuthenticated ? undefined : 'Connecte-toi pour enregistrer ce logement'}
      disabled={disabled || enAttente}
      className={cn(
        'grid size-9 place-items-center rounded-full border shadow-sm backdrop-blur transition-all duration-300 disabled:cursor-wait disabled:opacity-70',
        favori
          ? 'border-clay bg-clay text-ink'
          : 'border-white/50 bg-white/90 text-ink hover:bg-white',
        className,
      )}
    >
      {enAttente ? (
        <Loader2 className="size-4 animate-spin" />
      ) : (
        <Heart className={cn('size-4', favori && 'fill-ink')} />
      )}
    </button>
  )
}
