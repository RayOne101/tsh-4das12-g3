import { useEffect, useRef, useState } from 'react'
import { Crosshair } from 'lucide-react'
import { circleMarker, map, tileLayer, type LeafletMouseEvent, type Map } from 'leaflet'
import type { TransportMapPoint } from '@/lib/transportAttachments'
import 'leaflet/dist/leaflet.css'

export function TransportOpenStreetMapPicker({ center, zoom, point, onSelect }: {
  center: TransportMapPoint
  zoom: number
  point: TransportMapPoint | null
  onSelect: (point: TransportMapPoint) => void
}) {
  const container = useRef<HTMLDivElement>(null)
  const mapRef = useRef<Map | null>(null)
  const [tileStatus, setTileStatus] = useState<'loading' | 'ready' | 'error'>('loading')
  const { lat, lng } = center

  useEffect(() => {
    if (!container.current) return
    const view = map(container.current, { scrollWheelZoom: false, worldCopyJump: true }).setView([lat, lng], zoom)
    mapRef.current = view

    const tiles = tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>',
      maxZoom: 19,
    }).addTo(view)
    let hasTiles = false
    tiles.on('tileload', () => {
      hasTiles = true
      setTileStatus('ready')
    })
    tiles.on('load', () => { if (!hasTiles) setTileStatus('error') })
    view.on('click', (event: LeafletMouseEvent) => { if (hasTiles) onSelect(event.latlng.wrap()) })

    const observer = new ResizeObserver(() => { view.invalidateSize({ pan: false }) })
    observer.observe(container.current)
    return () => {
      observer.disconnect()
      view.remove()
      mapRef.current = null
    }
  }, [lat, lng, onSelect, zoom])

  useEffect(() => {
    if (!point || !mapRef.current) return
    const marker = circleMarker([point.lat, point.lng], {
      radius: 9,
      color: '#fff',
      weight: 3,
      fillColor: '#b94d20',
      fillOpacity: 1,
      interactive: false,
    }).addTo(mapRef.current)
    return () => { marker.remove() }
  }, [lat, lng, point, zoom])

  return (
    <div className="space-y-2">
      <div className="relative isolate overflow-hidden rounded-xl border border-ink/10">
        <div ref={container} role="region" aria-label="Carte OpenStreetMap du point de départ" className="h-64 sm:h-80" />
        {tileStatus === 'ready' && (
          <Crosshair aria-hidden="true" className="pointer-events-none absolute left-1/2 top-1/2 z-[500] size-5 -translate-x-1/2 -translate-y-1/2 text-ink drop-shadow-[0_0_2px_white]" />
        )}
      </div>
      {tileStatus === 'error' && <p role="status" className="text-xs text-rust">Impossible de charger le fond de carte. Déplace la carte pour réessayer ou saisis ton adresse.</p>}
      <button
        type="button"
        className="btn-ghost btn-sm"
        disabled={tileStatus !== 'ready'}
        onClick={() => { if (mapRef.current) onSelect(mapRef.current.getCenter().wrap()) }}
      >
        Choisir le centre de la carte
      </button>
    </div>
  )
}
