import { lazy, Suspense, useEffect, useId, useRef, useState } from 'react'
import { MapPin, X } from 'lucide-react'
import type { TransportMapPoint } from '@/lib/transportAttachments'

const GooglePicker = lazy(() => import('./TransportGooglePointPicker').then(({ TransportGooglePointPicker }) => ({ default: TransportGooglePointPicker })))
const OpenStreetMapPicker = lazy(() => import('./TransportOpenStreetMapPicker').then(({ TransportOpenStreetMapPicker }) => ({ default: TransportOpenStreetMapPicker })))
const googleMapsKey = import.meta.env.VITE_GOOGLE_MAPS_API_KEY?.trim()
const tunisiaCenter = { lat: 34, lng: 9.7 }

export function TransportPointPicker({ initialPoint, onCancel, onSelect }: {
  initialPoint: TransportMapPoint | null
  onCancel: () => void
  onSelect: (point: TransportMapPoint) => void
}) {
  const title = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const [point, setPoint] = useState(initialPoint)
  const [googleFailed, setGoogleFailed] = useState(false)
  const center = initialPoint ?? tunisiaCenter
  const zoom = initialPoint ? 16 : 6

  useEffect(() => {
    if (dialog.current && !dialog.current.open) dialog.current.showModal()
  }, [])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={title}
      className="m-auto max-h-[92dvh] w-[min(92vw,44rem)] space-y-3 overflow-auto rounded-2xl bg-white p-4 text-ink shadow-xl backdrop:bg-ink/65 sm:p-5"
      onClose={onCancel}
      onKeyDown={(event) => { if (event.key === 'Escape') event.stopPropagation() }}
    >
      <div className="flex items-center justify-between gap-2">
        <h3 id={title} className="flex items-center gap-2 text-base font-semibold">
          <MapPin className="size-5 text-clay-deep" aria-hidden="true" />
          Choisir le point de départ
        </h3>
        <button type="button" aria-label="Fermer la sélection" className="btn-ghost btn-sm" onClick={() => dialog.current?.close()}>
          <X className="size-4" aria-hidden="true" />
        </button>
      </div>
      <p className="text-sm text-ink-soft">Clique ou touche la carte pour placer le repère.</p>
      <Suspense fallback={<p role="status" className="rounded-xl bg-cream p-4 text-sm text-ink-soft">Chargement de la carte…</p>}>
        {googleMapsKey && !googleFailed ? (
          <GooglePicker apiKey={googleMapsKey} center={center} zoom={zoom} point={point} onSelect={setPoint} onError={() => setGoogleFailed(true)} />
        ) : (
          <OpenStreetMapPicker center={center} zoom={zoom} point={point} onSelect={setPoint} />
        )}
      </Suspense>
      <div className="flex flex-wrap items-center justify-end gap-2 border-t border-ink/10 pt-3">
        {point && <p role="status" className="mr-auto text-xs tabular-nums text-ink-soft">{point.lat.toFixed(6)}, {point.lng.toFixed(6)}</p>}
        <button type="button" className="btn-ghost btn-sm" onClick={() => dialog.current?.close()}>Annuler</button>
        <button
          type="button"
          className="btn-primary btn-sm"
          disabled={!point}
          onClick={() => {
            if (!point) return
            dialog.current?.close()
            onSelect(point)
          }}
        >
          Utiliser ce point
        </button>
      </div>
    </dialog>
  )
}
