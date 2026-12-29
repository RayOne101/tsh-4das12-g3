import { useEffect, useRef, useState } from 'react'
import { Crosshair } from 'lucide-react'

declare global {
  interface Window {
    gm_authFailure?: () => void
    transportGoogleMapsReady?: () => void
  }
}

let mapsPromise: Promise<typeof google.maps> | undefined
let authorizationFailed = false
const authorizationListeners = new Set<() => void>()

function loadGoogleMaps(apiKey: string) {
  if (authorizationFailed) return Promise.reject(new Error('Google Maps est indisponible.'))
  if (mapsPromise) return mapsPromise

  const previousAuthFailure = window.gm_authFailure
  window.gm_authFailure = () => {
    authorizationFailed = true
    authorizationListeners.forEach((listener) => listener())
    previousAuthFailure?.()
  }

  mapsPromise = new Promise<typeof google.maps>((resolve, reject) => {
    const script = document.createElement('script')
    const url = new URL('https://maps.googleapis.com/maps/api/js')
    url.search = new URLSearchParams({
      key: apiKey,
      callback: 'transportGoogleMapsReady',
      libraries: 'marker',
      loading: 'async',
      language: 'fr',
    }).toString()
    script.src = url.toString()
    script.async = true

    function cleanup() {
      window.clearTimeout(timeout)
      window.gm_authFailure = previousAuthFailure
      delete window.transportGoogleMapsReady
      script.onerror = null
    }

    function fail() {
      cleanup()
      script.remove()
      reject(new Error('Impossible de charger Google Maps.'))
    }

    const timeout = window.setTimeout(fail, 12_000)
    window.transportGoogleMapsReady = () => {
      if (authorizationFailed || typeof google === 'undefined' || !google.maps?.Map) {
        fail()
        return
      }
      window.clearTimeout(timeout)
      delete window.transportGoogleMapsReady
      script.onerror = null
      resolve(google.maps)
    }
    script.onerror = fail
    document.head.append(script)
  }).catch((error: unknown) => {
    mapsPromise = undefined
    throw error
  })

  return mapsPromise
}

type Point = { lat: number; lng: number }

export function TransportGooglePointPicker({ apiKey, center, zoom, point, onSelect, onError, id }: {
  apiKey: string
  center: Point
  zoom: number
  point: Point | null
  onSelect: (point: Point) => void
  onError: () => void
  id?: string
}) {
  const container = useRef<HTMLDivElement>(null)
  const map = useRef<google.maps.Map | null>(null)
  const marker = useRef<google.maps.Marker | null>(null)
  const viewport = useRef({ center, zoom })
  const selection = useRef(point)
  const callbacks = useRef({ onSelect, onError })
  const [ready, setReady] = useState(false)
  const { lat, lng } = center

  useEffect(() => {
    callbacks.current = { onSelect, onError }
  }, [onSelect, onError])

  useEffect(() => {
    viewport.current = { center: { lat, lng }, zoom }
    map.current?.setOptions(viewport.current)
  }, [lat, lng, zoom])

  useEffect(() => {
    selection.current = point
    marker.current?.setOptions({ position: point, visible: point !== null })
  }, [point])

  useEffect(() => {
    const element = container.current
    if (!element) return

    let disposed = false
    let failed = false
    let clickListener: google.maps.MapsEventListener | undefined
    function reportFailure() {
      if (disposed || failed) return
      failed = true
      callbacks.current.onError()
    }
    authorizationListeners.add(reportFailure)

    void loadGoogleMaps(apiKey).then((maps) => {
      if (disposed || failed) return
      const instance = new maps.Map(element, {
        ...viewport.current,
        clickableIcons: false,
        fullscreenControl: false,
        gestureHandling: 'cooperative',
        mapTypeControl: false,
        streetViewControl: false,
      })
      map.current = instance
      // The standard marker does not require a separate map ID.
      marker.current = new maps.Marker({
        map: instance,
        position: selection.current,
        visible: selection.current !== null,
        clickable: false,
        title: 'Point de prise en charge sélectionné',
      })
      clickListener = instance.addListener('click', (event: google.maps.MapMouseEvent) => {
        if (event.latLng) callbacks.current.onSelect(event.latLng.toJSON())
      })
      setReady(true)
    }).catch(reportFailure)

    return () => {
      disposed = true
      authorizationListeners.delete(reportFailure)
      clickListener?.remove()
      marker.current?.setMap(null)
      marker.current = null
      map.current = null
      element.replaceChildren()
    }
  }, [apiKey])

  return (
    <div className="relative space-y-2">
      <div id={id} ref={container} aria-label="Carte Google Maps interactive" className="h-72 w-full overflow-hidden rounded-xl border border-ink/10 bg-cream" />
      {!ready && <p role="status" className="absolute inset-x-0 top-24 text-center text-sm text-ink-soft">Chargement de Google Maps…</p>}
      <button
        type="button"
        disabled={!ready}
        className="btn-ghost btn-sm"
        onClick={() => {
          const position = map.current?.getCenter()
          if (position) onSelect(position.toJSON())
        }}
      >
        <Crosshair className="size-4" aria-hidden="true" />
        Sélectionner le centre de la carte
      </button>
    </div>
  )
}
