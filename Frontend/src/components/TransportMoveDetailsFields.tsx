import { useId, useState } from 'react'
import { Camera, LocateFixed, MapPin, X } from 'lucide-react'
import { TransportGoogleMap } from '@/components/TransportGoogleMap'
import { TransportPointPicker } from '@/components/TransportPointPicker'
import {
  isShortTransportGoogleMapsUrl,
  isTransportGoogleMapsUrl,
  maxTransportFurniturePhotos,
  maxTransportGoogleMapsUrlLength,
  prepareTransportFurniturePhoto,
  transportGoogleMapsEmbedUrl,
  transportGoogleMapsQuery,
  transportGoogleMapsSearch,
  transportMapPoint,
  transportPhotoAccept,
  type TransportMapPoint,
} from '@/lib/transportAttachments'

interface MoveExtras {
  googleMapsUrl: string
  furniturePhotos: string[]
}

type PendingField = 'location' | 'photos'

export function TransportMoveDetailsFields({ departureCity, value, disabled, pending, onChange, onPendingChange }: {
  departureCity: string
  value: MoveExtras
  disabled: boolean
  pending: Record<PendingField, boolean>
  onChange: (updates: Partial<MoveExtras>) => void
  onPendingChange: (field: PendingField, pending: boolean) => void
}) {
  const id = useId()
  const [locationInput, setLocationInput] = useState(() => transportGoogleMapsQuery(value.googleMapsUrl) ?? value.googleMapsUrl)
  const [preview, setPreview] = useState<string | null>(null)
  const [picking, setPicking] = useState(false)
  const [locationError, setLocationError] = useState('')
  const [photosError, setPhotosError] = useState('')
  const remainingPhotos = maxTransportFurniturePhotos - value.furniturePhotos.length
  const location = value.googleMapsUrl.trim()
  const invalidLocation = Boolean(location) && !isTransportGoogleMapsUrl(location)

  function changeLocation(text: string) {
    const place = text.trim()
    const link = /^(?:https?:|[a-z][\w+.-]*:\/\/)/i.test(place)
    setLocationInput(text)
    setLocationError('')
    setPreview(null)
    onChange({ googleMapsUrl: place && !link ? transportGoogleMapsSearch(place) : place })
  }

  function showMap() {
    const candidate = location || (departureCity.trim() ? transportGoogleMapsSearch(departureCity) : '')
    if (!transportGoogleMapsEmbedUrl(candidate) && !isShortTransportGoogleMapsUrl(candidate)) {
      setLocationError('Saisis une adresse, des coordonnées ou un lien Google Maps qui indique un lieu.')
      return
    }
    setLocationError('')
    setPreview(candidate)
  }

  function usePoint(point: TransportMapPoint) {
    const coordinates = `${point.lat.toFixed(6)},${point.lng.toFixed(6)}`
    const url = transportGoogleMapsSearch(coordinates)
    setLocationError('')
    setLocationInput(coordinates)
    setPreview(url)
    setPicking(false)
    onChange({ googleMapsUrl: url })
  }

  function locate() {
    if (!navigator.geolocation) {
      setLocationError('La géolocalisation est indisponible. Saisis l’adresse de départ.')
      return
    }
    setLocationError('')
    onPendingChange('location', true)
    navigator.geolocation.getCurrentPosition(({ coords }) => {
      usePoint({ lat: coords.latitude, lng: coords.longitude })
      onPendingChange('location', false)
    }, () => {
      setLocationError('Impossible de récupérer ta position. Tu peux saisir l’adresse de départ.')
      onPendingChange('location', false)
    }, { enableHighAccuracy: true, timeout: 10_000 })
  }

  async function addPhotos(files: File[]) {
    if (!files.length || remainingPhotos <= 0) return
    setPhotosError('')
    onPendingChange('photos', true)
    try {
      const results = await Promise.allSettled(files.slice(0, remainingPhotos).map(prepareTransportFurniturePhoto))
      const photos = results.flatMap((result) => result.status === 'fulfilled' ? [result.value] : [])
      onChange({ furniturePhotos: [...value.furniturePhotos, ...photos] })
      const failure = results.find((result) => result.status === 'rejected')
      if (failure) {
        setPhotosError(failure.reason instanceof Error ? failure.reason.message : 'Impossible d’ajouter une photo.')
      } else if (files.length > remainingPhotos) {
        setPhotosError(`Tu peux joindre jusqu’à ${maxTransportFurniturePhotos} photos.`)
      }
    } finally {
      onPendingChange('photos', false)
    }
  }

  return (
    <div className="space-y-3">
      <p className="text-xs text-ink-soft">Le point de départ et les photos sont partagés avec le transporteur choisi.</p>
      <div className="rounded-xl border border-ink/10 bg-white/80 p-3">
        <label htmlFor={`${id}-maps`} className="flex items-center gap-2 text-[13px] font-semibold">
          <MapPin className="size-4 text-clay-deep" aria-hidden="true" />
          Point de départ sur Google Maps (facultatif)
        </label>
        <div className="my-2 flex flex-wrap items-center gap-2">
          <button
            type="button"
            className="btn-ghost btn-sm border border-ink/10"
            aria-haspopup="dialog"
            disabled={disabled || pending.location}
            onClick={() => setPicking(true)}
          >
            <MapPin className="size-4" aria-hidden="true" />
            Choisir sur la carte
          </button>
          <button type="button" className="btn-ghost btn-sm border border-ink/10" disabled={disabled || pending.location} onClick={locate}>
            <LocateFixed className="size-4" aria-hidden="true" />
            {pending.location ? 'Recherche de ta position…' : 'Utiliser ma position'}
          </button>
          <button type="button" className="btn-ghost btn-sm" disabled={disabled || pending.location} onClick={showMap}>
            Afficher sur la carte
          </button>
        </div>
        <p id={`${id}-maps-help`} className="mb-2 text-xs text-ink-soft">
          Choisis le point sur la carte, utilise ta position ou saisis une adresse complète.
        </p>
        <input
          id={`${id}-maps`}
          type="text"
          autoComplete="off"
          className="w-full rounded-lg border border-ink/15 bg-white px-3 py-2 text-sm outline-none focus:border-clay focus:ring-1 focus:ring-clay"
          value={locationInput}
          maxLength={maxTransportGoogleMapsUrlLength}
          placeholder="Adresse, coordonnées ou lien Google Maps"
          aria-describedby={`${id}-maps-help`}
          aria-invalid={invalidLocation || undefined}
          disabled={disabled || pending.location}
          onChange={(event) => changeLocation(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter') {
              event.preventDefault()
              showMap()
            }
          }}
        />
        {preview && <div className="mt-3"><TransportGoogleMap url={preview} /></div>}
        {locationError && <p role="status" className="mt-2 text-xs text-rust">{locationError}</p>}
        {picking && (
          <TransportPointPicker initialPoint={transportMapPoint(location)} onCancel={() => setPicking(false)} onSelect={usePoint} />
        )}
      </div>

      <div className="rounded-xl border border-ink/10 bg-white/80 p-3">
        <label htmlFor={`${id}-photos`} className="flex items-center gap-2 text-[13px] font-semibold">
          <Camera className="size-4 text-clay-deep" aria-hidden="true" />
          Photos des meubles (facultatif)
        </label>
        <p id={`${id}-photos-help`} className="my-2 text-xs text-ink-soft">
          {maxTransportFurniturePhotos} photos maximum, au format JPG, PNG ou WebP.
        </p>
        <input
          id={`${id}-photos`}
          type="file"
          accept={transportPhotoAccept}
          multiple
          aria-describedby={`${id}-photos-help`}
          className="w-full min-w-0 text-xs text-ink-soft file:mr-2 file:cursor-pointer file:rounded-full file:border-0 file:bg-cream file:px-3 file:py-2 file:font-semibold file:text-ink disabled:opacity-50"
          disabled={disabled || pending.photos || remainingPhotos <= 0}
          onChange={(event) => {
            const files = Array.from(event.currentTarget.files ?? [])
            event.currentTarget.value = ''
            void addPhotos(files)
          }}
        />
        {pending.photos && <p role="status" className="mt-2 text-xs text-ink-soft">Préparation des photos…</p>}
        {photosError && <p role="alert" className="mt-2 text-xs text-rust">{photosError}</p>}
        {value.furniturePhotos.length > 0 && (
          <ul aria-label="Photos ajoutées" className="mt-3 flex flex-wrap gap-2">
            {value.furniturePhotos.map((photo, index) => (
              <li key={index} className="relative size-16">
                <img src={photo} alt={`Photo de meuble ${index + 1}`} className="size-full rounded-lg object-cover" />
                <button
                  type="button"
                  aria-label={`Retirer la photo ${index + 1}`}
                  className="absolute right-0.5 top-0.5 grid size-6 place-items-center rounded-full bg-white text-ink shadow-sm"
                  disabled={disabled || pending.photos}
                  onClick={() => {
                    setPhotosError('')
                    onChange({ furniturePhotos: value.furniturePhotos.filter((_, position) => position !== index) })
                  }}
                >
                  <X className="size-3.5" aria-hidden="true" />
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}
