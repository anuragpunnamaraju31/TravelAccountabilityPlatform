import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'
import { cx } from './ui'

export interface MapMarker {
  id: string
  lat: number
  lng: number
  title: string
  /** Popup lines, rendered as plain text (never HTML). */
  details?: string[]
}

// Centre of India: used when there is nothing to show yet.
const INDIA_CENTER: L.LatLngTuple = [22.5, 79]
const INDIA_ZOOM = 4

function pinIcon(selected: boolean): L.DivIcon {
  return L.divIcon({
    className: 'taf-pin',
    html: `<span style="display:block;width:22px;height:22px;border-radius:50% 50% 50% 0;transform:rotate(-45deg);border:2px solid #fff;box-shadow:0 1px 4px rgba(0,0,0,.45);background:${selected ? '#e11d48' : '#0284c7'}"></span>`,
    iconSize: [22, 22],
    iconAnchor: [11, 22],
    popupAnchor: [0, -22],
  })
}

function popupContent(m: MapMarker): HTMLElement {
  const root = document.createElement('div')
  const title = document.createElement('strong')
  title.textContent = m.title
  root.appendChild(title)
  for (const line of m.details ?? []) {
    const p = document.createElement('div')
    p.textContent = line
    root.appendChild(p)
  }
  return root
}

/**
 * Interactive OpenStreetMap (Leaflet, standard OSM tiles, no API key). Shows pins with popups, pan/zoom controls and,
 * when `onPick` is given, lets the user click to choose a location. It is display-only: it never changes a trip.
 */
export default function DestinationMap({
  markers,
  selectedId,
  onPick,
  onSelect,
  className,
  ariaLabel = 'Map of destinations',
}: {
  markers: MapMarker[]
  selectedId?: string | null
  onPick?: (lat: number, lng: number) => void
  onSelect?: (id: string) => void
  className?: string
  ariaLabel?: string
}) {
  const containerRef = useRef<HTMLDivElement | null>(null)
  const mapRef = useRef<L.Map | null>(null)
  const layerRef = useRef<L.LayerGroup | null>(null)
  const onPickRef = useRef(onPick)
  const onSelectRef = useRef(onSelect)

  useEffect(() => {
    onPickRef.current = onPick
    onSelectRef.current = onSelect
  })

  // create the map once
  useEffect(() => {
    const el = containerRef.current
    if (!el) return
    const map = L.map(el, { center: INDIA_CENTER, zoom: INDIA_ZOOM, scrollWheelZoom: false, worldCopyJump: true })
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 18,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map)
    map.on('click', (e: L.LeafletMouseEvent) => onPickRef.current?.(e.latlng.lat, e.latlng.lng))
    layerRef.current = L.layerGroup().addTo(map)
    mapRef.current = map
    return () => {
      map.remove()
      mapRef.current = null
      layerRef.current = null
    }
  }, [])

  // redraw pins when they change
  useEffect(() => {
    const map = mapRef.current
    const layer = layerRef.current
    if (!map || !layer) return
    layer.clearLayers()
    for (const m of markers) {
      const marker = L.marker([m.lat, m.lng], { icon: pinIcon(m.id === selectedId), title: m.title, alt: m.title, keyboard: true })
      marker.bindPopup(popupContent(m))
      marker.on('click', () => onSelectRef.current?.(m.id))
      marker.addTo(layer)
    }
    if (markers.length === 1) {
      const only = markers[0]!
      map.setView([only.lat, only.lng], 8)
    } else if (markers.length > 1) {
      map.fitBounds(L.latLngBounds(markers.map((m) => [m.lat, m.lng] as L.LatLngTuple)), { padding: [32, 32], maxZoom: 8 })
    } else {
      map.setView(INDIA_CENTER, INDIA_ZOOM)
    }
  }, [markers, selectedId])

  return (
    <div
      ref={containerRef}
      role="region"
      aria-label={ariaLabel}
      className={cx('z-0 w-full overflow-hidden rounded-xl border border-slate-200 bg-slate-100', className ?? 'h-72')}
    />
  )
}
