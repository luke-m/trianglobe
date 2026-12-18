'use client'

import { useEffect, useMemo, useRef, useState } from 'react'
import ReactGlobe from 'react-globe.gl'
import { circle } from './circle'
import { hitLabel, type GlobeProps } from './globeProps'
import type { Tap } from './types'

const COLOR = {
  hit: '#4ade80',
  miss: '#fb923c',
  pending: '#e2e8f0',
  distance: 'rgba(251, 146, 60, 0.55)',
  border: 'rgba(226, 232, 240, 0.55)',
}

interface Ring { points: Tap[]; color: string; dashed: boolean }
interface Label { lat: number; lng: number; text: string; color: string }

/**
 * The 3D globe (spec 004 AC 6, 7, 7a, 7b, 12a, 13). It only draws what it is given and
 * reports taps; every answer comes from the server via the play flow. Checked by hand
 * (jsdom has no WebGL).
 */
export function Globe({ guesses, bullseyeRadiusKm, targetCount, pendingTap, interactive, onTap }: GlobeProps) {
  const container = useRef<HTMLDivElement>(null)
  const size = useSize(container)
  const countries = useCountries()

  const rings = useMemo<Ring[]>(() => {
    const all: Ring[] = []
    for (const g of guesses) {
      all.push({ points: circle(g, bullseyeRadiusKm), color: g.result === 'HIT' ? COLOR.hit : COLOR.miss, dashed: false })
      if (g.result === 'MISS' && g.distanceKm) {
        all.push({ points: circle(g, g.distanceKm), color: COLOR.distance, dashed: true })
      }
    }
    if (pendingTap) all.push({ points: circle(pendingTap, bullseyeRadiusKm), color: COLOR.pending, dashed: false })
    return all
  }, [guesses, bullseyeRadiusKm, pendingTap])

  const labels = useMemo<Label[]>(() => {
    const all: Label[] = guesses.map((g) =>
      g.result === 'HIT'
        ? { lat: g.lat, lng: g.lng, text: hitLabel(g, targetCount), color: COLOR.hit }
        : { lat: g.lat, lng: g.lng, text: `${g.distanceKm?.toLocaleString('en')} km`, color: COLOR.miss })
    if (pendingTap) all.push({ ...pendingTap, text: '…', color: COLOR.pending })
    return all
  }, [guesses, pendingTap, targetCount])

  // Taps on a country, a ring or a label count like taps on the globe itself.
  const tap = (coords: { lat: number; lng: number }) => {
    if (interactive) onTap({ lat: coords.lat, lng: coords.lng })
  }

  return (
    <div ref={container} className={`w-full ${interactive ? 'cursor-crosshair' : 'cursor-default'}`}>
      {size.width > 0 && (
        <ReactGlobe
          width={size.width}
          height={size.height}
          backgroundColor="rgba(0,0,0,0)"
          globeImageUrl="/globe/earth-day.jpg"
          atmosphereColor="#93c5fd"
          polygonsData={countries}
          polygonCapColor={() => 'rgba(0,0,0,0)'}
          polygonSideColor={() => 'rgba(0,0,0,0)'}
          polygonStrokeColor={() => COLOR.border}
          polygonAltitude={0.002}
          polygonsTransitionDuration={0}
          onGlobeClick={tap}
          onPolygonClick={(_, __, coords) => tap(coords)}
          onPathClick={(_, __, coords) => tap(coords)}
          onLabelClick={(_, __, coords) => tap(coords)}
          pathsData={rings}
          pathPoints="points"
          pathPointLat="lat"
          pathPointLng="lng"
          pathPointAlt={0.004}
          pathColor={(r: object) => (r as Ring).color}
          pathStroke={1.2}
          pathDashLength={(r: object) => ((r as Ring).dashed ? 0.02 : 1)}
          pathDashGap={(r: object) => ((r as Ring).dashed ? 0.01 : 0)}
          pathTransitionDuration={0}
          labelsData={labels}
          labelLat="lat"
          labelLng="lng"
          labelText="text"
          labelColor={(l: object) => (l as Label).color}
          labelSize={1.1}
          labelDotRadius={0.35}
          labelAltitude={0.006}
          labelResolution={2}
          labelsTransitionDuration={0}
        />
      )}
    </div>
  )
}

function useSize(ref: React.RefObject<HTMLDivElement | null>) {
  const [size, setSize] = useState({ width: 0, height: 0 })
  useEffect(() => {
    const element = ref.current
    if (!element) return
    const update = () => {
      const width = element.clientWidth
      setSize({ width, height: Math.min(width, Math.round(window.innerHeight * 0.72)) })
    }
    update()
    const observer = new ResizeObserver(update)
    observer.observe(element)
    window.addEventListener('resize', update)
    return () => {
      observer.disconnect()
      window.removeEventListener('resize', update)
    }
  }, [ref])
  return size
}

function useCountries() {
  const [countries, setCountries] = useState<object[]>([])
  useEffect(() => {
    let cancelled = false
    fetch('/globe/countries.geojson')
      .then((r) => (r.ok ? r.json() : { features: [] }))
      .then((geo: { features: object[] }) => { if (!cancelled) setCountries(geo.features) })
      .catch(() => {}) // borders are decoration; the game works without them
    return () => { cancelled = true }
  }, [])
  return countries
}
