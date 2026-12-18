'use client'

import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import ReactGlobe, { type GlobeMethods } from 'react-globe.gl'
import type { Feature, Geometry } from 'geojson'
import { BufferGeometry, Float32BufferAttribute, LineBasicMaterial, LineSegments } from 'three'
import { borderLinePositions, bordersFromTopology } from './borders'
import { circle } from './circle'
import { hitLabel, type GlobeProps } from './globeProps'
import type { Tap } from './types'

const COLOR = {
  hit: '#4ade80',
  miss: '#fb923c',
  pending: '#e2e8f0',
  distance: 'rgba(251, 146, 60, 0.55)',
  border: '#e2e8f0',
}

/** Border lines sit just above the surface so the texture never hides them. */
const BORDER_ALTITUDE = 0.002
const BORDER_OPACITY = 0.55
/**
 * Retina screens report 2-3 device pixels per CSS pixel; drawing all of them made
 * rotating sluggish (issue #12). 1.5 keeps lines and labels sharp enough.
 */
const MAX_PIXEL_RATIO = 1.5

/** How long the globe keeps drawing after the last movement or change. */
const IDLE_BEFORE_PAUSE_MS = 1500

interface Ring { points: Tap[]; color: string; width: number }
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
  const globe = useRef<GlobeMethods | undefined>(undefined)

  const rings = useMemo<Ring[]>(() => {
    const all: Ring[] = []
    for (const g of guesses) {
      all.push({ points: circle(g, bullseyeRadiusKm), color: g.result === 'HIT' ? COLOR.hit : COLOR.miss, width: 3 })
      if (g.result === 'MISS' && g.distanceKm) {
        all.push({ points: circle(g, g.distanceKm), color: COLOR.distance, width: 2 })
      }
    }
    if (pendingTap) all.push({ points: circle(pendingTap, bullseyeRadiusKm), color: COLOR.pending, width: 3 })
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

  const [ready, setReady] = useState(false)
  const wake = useRenderOnDemand(globe, container)
  const borders = useBorders(globe, ready, countries)
  useCappedPixelRatio(globe, ready)
  useEffect(() => wake(), [rings, labels, borders, size, ready, wake])

  // Taps on a country, a ring or a label count like taps on the globe itself.
  const tap = (coords: { lat: number; lng: number }) => {
    if (interactive) onTap({ lat: coords.lat, lng: coords.lng })
  }

  return (
    <div ref={container} className={`w-full ${interactive ? 'cursor-crosshair' : 'cursor-default'}`}>
      {size.width > 0 && (
        <ReactGlobe
          ref={globe}
          onGlobeReady={() => setReady(true)}
          customLayerData={borders}
          customThreeObject={(d: object) => (d as { lines: LineSegments }).lines}
          width={size.width}
          height={size.height}
          backgroundColor="rgba(0,0,0,0)"
          globeImageUrl="/globe/earth-blue-marble.jpg"
          atmosphereColor="#93c5fd"
          onGlobeClick={tap}
          onPathClick={(_, __, coords) => tap(coords)}
          onLabelClick={(_, __, coords) => tap(coords)}
          pathsData={rings}
          pathPoints="points"
          pathPointLat="lat"
          pathPointLng="lng"
          pathPointAlt={0.004}
          pathColor={(r: object) => (r as Ring).color}
          pathStroke={(r: object) => (r as Ring).width}
          pathTransitionDuration={0}
          labelsData={labels}
          labelLat="lat"
          labelLng="lng"
          labelText="text"
          labelColor={(l: object) => (l as Label).color}
          labelSize={1.8}
          labelDotRadius={0.5}
          labelAltitude={0.006}
          labelResolution={2}
          labelsTransitionDuration={0}
        />
      )}
    </div>
  )
}

/**
 * globe.gl redraws the whole WebGL scene on every frame (~60 per second) even when
 * nothing moves, which kept one CPU core busy. Here the loop runs only while something
 * changes: a drag or zoom and its inertia, new rings or labels, a resize. After IDLE_BEFORE_PAUSE_MS without change it pauses.
 */
function useRenderOnDemand(
  globe: React.RefObject<GlobeMethods | undefined>,
  container: React.RefObject<HTMLDivElement | null>,
) {
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)

  const interacting = useRef(false)
  const scheduled = useRef(false)

  const wake = useCallback(() => {
    const instance = globe.current
    if (!instance) return
    instance.resumeAnimation()
    clearTimeout(timer.current)
    if (interacting.current) return // keep drawing until the drag or zoom ends
    timer.current = setTimeout(() => globe.current?.pauseAnimation(), IDLE_BEFORE_PAUSE_MS)
  }, [globe])

  useEffect(() => {
    const element = container.current
    const controls = globe.current?.controls()
    // globe.gl starts its loop on mount; schedule the first pause once the instance exists.
    if (globe.current && !scheduled.current) {
      scheduled.current = true
      wake()
    }
    // OrbitControls also emits 'change' about once a second while idle, which would
    // never let the loop pause, so only the start and end of real input count.
    const onStart = () => { interacting.current = true; wake() }
    const onEnd = () => { interacting.current = false; wake() } // grace period covers inertia
    const events = ['pointerdown', 'wheel', 'touchstart'] as const
    events.forEach((e) => element?.addEventListener(e, wake, { passive: true }))
    controls?.addEventListener('start', onStart)
    controls?.addEventListener('end', onEnd)
    return () => {
      events.forEach((e) => element?.removeEventListener(e, wake))
      controls?.removeEventListener('start', onStart)
      controls?.removeEventListener('end', onEnd)
    }
  }) // re-attached after each render: the controls exist only once the globe has mounted

  useEffect(() => () => clearTimeout(timer.current), [])

  return wake
}

/**
 * All country borders as ONE THREE.LineSegments: one draw call instead of globe.gl's
 * polygon layer, which built several objects per country part (~8,000 draw calls per
 * frame at 1:50m; issue #12). It goes into globe.gl's custom layer, which lives inside
 * the globe's own group, so the borders scale and spin with the intro animation.
 */
function useBorders(globe: React.RefObject<GlobeMethods | undefined>, ready: boolean, countries: Feature<Geometry>[]) {
  const [layer, setLayer] = useState<{ lines: LineSegments }[]>([])
  useEffect(() => {
    const instance = globe.current
    if (!ready || !instance || countries.length === 0) return
    const positions = borderLinePositions(countries, (lat, lng) => instance.getCoords(lat, lng, BORDER_ALTITUDE))
    const geometry = new BufferGeometry()
    geometry.setAttribute('position', new Float32BufferAttribute(positions, 3))
    const material = new LineBasicMaterial({ color: COLOR.border, transparent: true, opacity: BORDER_OPACITY })
    const lines = new LineSegments(geometry, material)
    lines.raycast = () => {} // decoration only: taps must reach the globe underneath
    setLayer([{ lines }])
    return () => {
      setLayer([])
      geometry.dispose()
      material.dispose()
    }
  }, [globe, ready, countries])
  return layer
}

function useCappedPixelRatio(globe: React.RefObject<GlobeMethods | undefined>, ready: boolean) {
  useEffect(() => {
    if (ready) globe.current?.renderer().setPixelRatio(Math.min(window.devicePixelRatio, MAX_PIXEL_RATIO))
  }, [globe, ready])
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
  const [countries, setCountries] = useState<Feature<Geometry>[]>([])
  useEffect(() => {
    let cancelled = false
    fetch('/globe/countries-50m.json')
      .then((r) => (r.ok ? r.json() : null))
      .then((topology: unknown) => { if (!cancelled) setCountries(bordersFromTopology(topology)) })
      .catch(() => {}) // borders are decoration; the game works without them
    return () => { cancelled = true }
  }, [])
  return countries
}
