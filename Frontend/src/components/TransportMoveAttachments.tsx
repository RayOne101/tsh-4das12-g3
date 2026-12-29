import { useRef, useState } from 'react'
import { MapPin, X } from 'lucide-react'
import { TransportGoogleMap } from '@/components/TransportGoogleMap'
import { isTransportFurniturePhoto, isTransportGoogleMapsUrl } from '@/lib/transportAttachments'
import type { MoveDetails } from '@/lib/transportRequests'

export function TransportMoveAttachments({ move }: { move: MoveDetails }) {
  const mapDialog = useRef<HTMLDialogElement>(null)
  const photoDialog = useRef<HTMLDialogElement>(null)
  const [mapOpen, setMapOpen] = useState(false)
  const [openPhotoIndex, setOpenPhotoIndex] = useState<number | null>(null)
  const photos = move.furniturePhotos?.filter(isTransportFurniturePhoto) ?? []
  const openPhoto = openPhotoIndex === null ? undefined : photos[openPhotoIndex]
  const mapsUrl = move.googleMapsUrl && isTransportGoogleMapsUrl(move.googleMapsUrl) ? move.googleMapsUrl : null

  if (!mapsUrl && photos.length === 0) return null

  return (
    <div className="mt-3 space-y-2 text-xs">
      {mapsUrl && (
        <>
          <button
            type="button"
            aria-haspopup="dialog"
            className="inline-flex items-center gap-1.5 font-semibold text-clay-deep underline-offset-2 hover:underline"
            onClick={() => {
              setMapOpen(true)
              mapDialog.current?.showModal()
            }}
          >
            <MapPin className="size-4 shrink-0" aria-hidden="true" />
            Voir la carte Google Maps
          </button>
          <dialog
            ref={mapDialog}
            aria-label="Localisation du point de départ"
            className="m-auto max-h-[90dvh] w-[min(92vw,48rem)] rounded-2xl bg-white p-4 shadow-xl backdrop:bg-ink/65"
            onClose={() => setMapOpen(false)}
            onKeyDown={(event) => { if (event.key === 'Escape') event.stopPropagation() }}
          >
            <div className="mb-2 flex items-center justify-between gap-2 text-ink">
              <p className="text-sm font-semibold">Point de départ</p>
              <button
                type="button"
                aria-label="Fermer la carte"
                className="btn-ghost btn-sm"
                onClick={() => mapDialog.current?.close()}
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>
            {mapOpen && <TransportGoogleMap url={mapsUrl} />}
          </dialog>
        </>
      )}
      {photos.length > 0 && (
        <>
          <p className="font-semibold text-ink">Photos des meubles</p>
          <ul className="grid max-w-xs grid-cols-4 gap-1.5">
            {photos.map((photo, index) => (
              <li key={index}>
                <button
                  type="button"
                  aria-label={`Agrandir la photo ${index + 1}`}
                  aria-haspopup="dialog"
                  className="block aspect-square w-full overflow-hidden rounded-lg border border-ink/10 bg-cream transition hover:border-clay"
                  onClick={() => {
                    setOpenPhotoIndex(index)
                    photoDialog.current?.showModal()
                  }}
                >
                  <img src={photo} alt="" loading="lazy" decoding="async" className="size-full object-cover" />
                </button>
              </li>
            ))}
          </ul>
          <dialog
            ref={photoDialog}
            aria-label="Photo du mobilier"
            className="m-auto max-h-[90dvh] w-[min(92vw,48rem)] rounded-2xl bg-white p-3 shadow-xl backdrop:bg-ink/65"
            onClose={() => setOpenPhotoIndex(null)}
            onKeyDown={(event) => { if (event.key === 'Escape') event.stopPropagation() }}
          >
            <div className="mb-2 flex items-center justify-between gap-2 text-ink">
              {openPhotoIndex !== null && (
                <p className="text-sm font-semibold">Photo {openPhotoIndex + 1} sur {photos.length}</p>
              )}
              <button
                type="button"
                aria-label="Fermer la photo"
                className="btn-ghost btn-sm"
                onClick={() => photoDialog.current?.close()}
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>
            {openPhoto && openPhotoIndex !== null && (
              <img
                src={openPhoto}
                alt={`Photo du mobilier à transporter ${openPhotoIndex + 1}`}
                className="max-h-[74dvh] w-full rounded-xl object-contain"
              />
            )}
          </dialog>
        </>
      )}
    </div>
  )
}
