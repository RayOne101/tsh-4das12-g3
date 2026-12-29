import { apiFetch } from './api'

export const maxTransportFurniturePhotos = 4
export const maxTransportGoogleMapsUrlLength = 2048
const maxPhotoLength = 300_000
const maxSourceFileSize = 15 * 1024 * 1024
const photoTypes = ['image/jpeg', 'image/png', 'image/webp']
export const transportPhotoAccept = photoTypes.join(',')

export interface TransportMapPoint {
  lat: number
  lng: number
}

export function transportMapPoint(value: string): TransportMapPoint | null {
  const coordinates = (transportGoogleMapsQuery(value) ?? value).trim()
  const match = coordinates.match(/^(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)$/)
  if (!match) return null

  const lat = Number(match[1])
  const lng = Number(match[2])
  return Math.abs(lat) <= 90 && Math.abs(lng) <= 180 ? { lat, lng } : null
}

export function transportGoogleMapsSearch(place: string) {
  if (!place.trim()) return 'https://www.google.com/maps'
  const params = new URLSearchParams({ api: '1', query: place.trim() })
  return `https://www.google.com/maps/search/?${params}`
}

export function isTransportGoogleMapsUrl(value: string) {
  if (value.length > maxTransportGoogleMapsUrlLength) return false
  try {
    const { protocol, hostname, pathname, port, username, password } = new URL(value)
    if (protocol !== 'https:' || port || username || password) return false

    const mapsPath = pathname === '/maps' || pathname.startsWith('/maps/')
    if (hostname === 'maps.app.goo.gl') return /^\/[A-Za-z0-9_-]+\/?$/.test(pathname)
    if (hostname === 'goo.gl') return /^\/maps\/[A-Za-z0-9_-]+\/?$/.test(pathname)
    if (hostname === 'maps.google.com') return pathname === '/' || mapsPath
    return mapsPath && /^(www\.)?google\.(com|tn|fr)$/.test(hostname)
  } catch {
    return false
  }
}

export function isShortTransportGoogleMapsUrl(value: string) {
  if (!isTransportGoogleMapsUrl(value)) return false
  const { hostname } = new URL(value)
  return hostname === 'maps.app.goo.gl' || hostname === 'goo.gl'
}

export function transportGoogleMapsQuery(value: string) {
  if (!isTransportGoogleMapsUrl(value)) return null
  const url = new URL(value)
  if (url.hostname === 'maps.app.goo.gl' || url.hostname === 'goo.gl') return null
  const search = url.searchParams.get('query') || url.searchParams.get('q')
  if (search?.trim()) return search.trim()

  let path: string
  try {
    path = decodeURIComponent(url.pathname.replace(/\+/g, ' '))
  } catch {
    return null
  }
  // A place link can include separate coordinates for the map center and the pin.
  const pin = path.match(/!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)/)
  if (pin) return `${pin[1]},${pin[2]}`

  const place = path.match(/\/maps\/(?:place|search)\/([^/@]+)/)?.[1]?.trim()
  if (place) return place

  const center = path.match(/@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/)
  return center ? `${center[1]},${center[2]}` : url.searchParams.get('ll')
}

export function transportGoogleMapsEmbedUrl(value: string) {
  if (!isTransportGoogleMapsUrl(value)) return null
  const url = new URL(value)
  const sharedMap = url.pathname === '/maps/embed' || url.pathname === '/maps/embed/' ? url.searchParams.get('pb') : null
  if (sharedMap) {
    return `https://www.google.com/maps/embed?${new URLSearchParams({ pb: sharedMap })}`
  }

  const query = transportGoogleMapsQuery(value)
  if (!query) return null
  return `https://www.google.com/maps?${new URLSearchParams({ q: query, z: '16', output: 'embed' })}`
}

export async function resolveTransportGoogleMapsUrl(url: string, signal?: AbortSignal) {
  const result = await apiFetch<{ url: string }>('/transports/cartes/resolve', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ url }),
    signal,
  })
  return result.url
}

export function isTransportFurniturePhoto(value: string) {
  return value.length <= maxPhotoLength && photoTypes.some((type) => value.startsWith(`data:${type};base64,`))
}

export async function prepareTransportFurniturePhoto(file: File) {
  if (!photoTypes.includes(file.type)) throw new Error('Choisis une photo JPG, PNG ou WebP.')
  if (file.size > maxSourceFileSize) throw new Error('Chaque fichier doit faire 15 Mo maximum.')

  const bitmap = await createImageBitmap(file).catch(() => {
    throw new Error('Cette photo n’a pas pu être lue.')
  })
  try {
    const canvas = document.createElement('canvas')
    const context = canvas.getContext('2d', { alpha: false })
    if (!context) throw new Error('Impossible de préparer cette photo.')

    let scale = Math.min(1, 1280 / Math.max(bitmap.width, bitmap.height))
    for (let attempt = 0; attempt < 5; attempt++) {
      canvas.width = Math.max(1, Math.round(bitmap.width * scale))
      canvas.height = Math.max(1, Math.round(bitmap.height * scale))
      context.fillStyle = '#fff'
      context.fillRect(0, 0, canvas.width, canvas.height)
      context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
      const photo = canvas.toDataURL('image/jpeg', 0.78)
      if (isTransportFurniturePhoto(photo)) return photo
      scale *= 0.75
    }
    throw new Error('Cette photo est trop volumineuse. Essaie une image plus légère.')
  } finally {
    bitmap.close()
  }
}
