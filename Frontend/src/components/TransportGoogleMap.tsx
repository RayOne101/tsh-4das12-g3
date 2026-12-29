import { useEffect, useState } from 'react'
import { isShortTransportGoogleMapsUrl, resolveTransportGoogleMapsUrl, transportGoogleMapsEmbedUrl, transportGoogleMapsQuery } from '@/lib/transportAttachments'

export function TransportGoogleMap({ url }: { url: string }) {
  const short = isShortTransportGoogleMapsUrl(url)
  const [resolved, setResolved] = useState<{ source: string; url: string | null } | null>(null)

  useEffect(() => {
    if (!short) return
    const request = new AbortController()
    void resolveTransportGoogleMapsUrl(url, request.signal).then((result) => {
      if (!request.signal.aborted) setResolved({ source: url, url: result })
    }).catch(() => {
      if (!request.signal.aborted) setResolved({ source: url, url: null })
    })
    return () => request.abort()
  }, [short, url])

  const currentResolution = resolved?.source === url ? resolved : null
  const location = short ? currentResolution?.url : url
  const embedUrl = location ? transportGoogleMapsEmbedUrl(location) : null
  if (!embedUrl) {
    return (
      <p role="status" className="rounded-lg bg-cream px-3 py-2 text-xs text-ink-soft">
        {short && !currentResolution ? 'Recherche du point sur Google Maps…' : 'Impossible d’afficher ce point sur la carte. Vérifie l’adresse ou les coordonnées.'}
      </p>
    )
  }

  const place = location && transportGoogleMapsQuery(location)
  return (
    <div className="space-y-2">
      <iframe
        src={embedUrl}
        title="Point de départ sur Google Maps"
        className="block h-64 w-full rounded-xl border border-ink/10 bg-cream sm:h-80"
        referrerPolicy="strict-origin-when-cross-origin"
        sandbox="allow-scripts allow-same-origin allow-forms"
        allowFullScreen
      />
      {place && <p className="break-words text-xs text-ink-soft">{place}</p>}
    </div>
  )
}
