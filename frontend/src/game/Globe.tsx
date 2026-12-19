'use client'

import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import ReactGlobe, { type GlobeMethods } from 'react-globe.gl'
import type { Feature, Geometry } from 'geojson'
import {
  BufferGeometry, Color, Float32BufferAttribute, LineBasicMaterial, LineSegments, ShaderMaterial, Vector3, type Material,
} from 'three'
import { borderLinePositions, bordersFromTopology } from './borders'
import type { GlobeProps } from './globeProps'
import {
  areaCenter, FILL, HOVER_OPACITY, hintFillAreas, playScene, revealScene, stripeNormal, withAlpha,
  type AreaFill, type Label, type Ring,
} from './globeScene'
import { createTapGuard, type PointerSample } from './tapGuard'

const BORDER_COLOR = '#e2e8f0'

/** Hint fills lie on the surface, under the border lines (spec 006 AC 14). */
const FILL_ALTITUDE = 0.001
/**
 * Degrees per triangle of a fill. globe.gl's default (5°) makes flat triangles across big
 * areas like Russia that dip below the curved globe surface, which then shows through in
 * flickering fragments while the globe turns (z-fighting). Finer triangles follow the curve.
 */
const FILL_CURVATURE_RESOLUTION = 1
/** Finest stripe period in globe units (radius 100 ≈ 6,371 km): about 64 km (AC 14). */
const STRIPE_PERIOD = 1
/** Coarsest look on screen: below this many pixels per period, stripes double their period. */
const STRIPE_MIN_PIXELS = 6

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

/**
 * The 3D globe (spec 004 AC 6, 7, 7a, 12a, 13; the end reveal of spec 005; the hint fills of spec 006). It only draws what it is given and
 * reports taps; every answer comes from the server via the play flow. Checked by hand
 * (jsdom has no WebGL); what counts as a tap is unit-tested in tapGuard.
 */
export function Globe({ guesses, bullseyeRadiusKm, targetCount, pendingTap, interactive, onTap, reveal }: GlobeProps) {
  const container = useRef<HTMLDivElement>(null)
  const size = useSize(container)
  const countries = useCountries()
  const globe = useRef<GlobeMethods | undefined>(undefined)

  const { rings, labels } = useMemo(
    () => reveal
      ? revealScene(reveal, bullseyeRadiusKm)
      : playScene(guesses, pendingTap, bullseyeRadiusKm, targetCount),
    [reveal, guesses, pendingTap, bullseyeRadiusKm, targetCount],
  )

  // Only the hinted countries become polygons — at most a continent (~60), never all 241,
  // which is what made the polygon layer slow for the borders (#12).
  const fills = useFills(countries, guesses, reveal)
  const [hovered, setHovered] = useState<{ area?: string; label?: Label }>({})
  useEffect(() => {
    for (const f of fills) {
      const uniforms = (f.material as ShaderMaterial).uniforms
      uniforms.opacity.value = f.area === hovered.area ? HOVER_OPACITY : FILL[f.level].opacity
    }
  }, [fills, hovered])
  const labelColor = useCallback((l: object) => {
    const label = l as Label
    const seeThrough = label === hovered.label || (label.area !== undefined && label.area === hovered.area)
    return seeThrough ? withAlpha(label.color, HOVER_OPACITY) : label.color
  }, [hovered])

  const [ready, setReady] = useState(false)
  const wake = useRenderOnDemand(globe, container)
  const borders = useBorders(globe, ready, countries)
  useCappedPixelRatio(globe, ready)
  useEffect(() => wake(), [rings, labels, fills, borders, size, ready, wake, hovered])
  useTaps(globe, container, interactive, onTap)

  return (
    <div ref={container} className={`h-full w-full overflow-hidden ${interactive ? 'cursor-crosshair' : 'cursor-default'}`}>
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
          polygonsData={fills}
          polygonGeoJsonGeometry="geometry"
          polygonCapMaterial={(f: object) => (f as { material: Material }).material}
          polygonSideColor={() => 'rgba(0,0,0,0)'}
          polygonStrokeColor={() => false}
          polygonAltitude={FILL_ALTITUDE}
          polygonCapCurvatureResolution={FILL_CURVATURE_RESOLUTION}
          polygonsTransitionDuration={0}
          onPolygonHover={(f: object | null) =>
            setHovered((h) => ({ ...h, area: (f as { area: string } | null)?.area ?? h.label?.area }))}
          onLabelHover={(l: object | null) =>
            setHovered({ label: (l as Label | null) ?? undefined, area: (l as Label | null)?.area })}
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
          labelColor={labelColor}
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
 * The hinted countries to fill (spec 006 AC 14). Each hinted area gets its own material:
 * its stripes run across the area's own middle, so neighbouring areas (Europe, Africa)
 * don't share one pattern that visibly fans out from a single point.
 *
 * The result keeps its identity while the hints are unchanged: returning to the tab
 * reloads the session (004 AC 10a) with the same guesses, and a new array would make
 * globe.gl triangulate every filled country again.
 */
function useFills(
  countries: Feature<Geometry>[],
  guesses: GlobeProps['guesses'],
  reveal: GlobeProps['reveal'],
): { geometry: Geometry; material: Material; area: string; level: AreaFill['level'] }[] {
  const areas = hintFillAreas(guesses, reveal)
  const key = JSON.stringify([...areas].sort(([a], [b]) => a.localeCompare(b)))
  const materials = useRef(new Map<string, Material>())

  const fills = useMemo(() => {
    const byArea = new Map<string, { fill: AreaFill; features: Feature<Geometry>[] }>()
    for (const f of countries) {
      const fill = f.id === undefined ? undefined : areas.get(String(f.id))
      if (!fill) continue
      const entry = byArea.get(fill.area) ?? { fill, features: [] }
      entry.features.push(f)
      byArea.set(fill.area, entry)
    }
    return [...byArea].flatMap(([area, { fill, features }]) => {
      const id = `${area}|${fill.level}`
      let material = materials.current.get(id)
      if (!material) {
        material = fillMaterial(fill.level, stripeNormal(areaCenter(features.flatMap(outerRingPoints))))
        materials.current.set(id, material)
      }
      return features.map((f) => ({ geometry: f.geometry, material: material!, area, level: fill.level }))
    })
    // `areas` is fully described by `key`; recomputing on a new but equal map is the rebuild we avoid
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [countries, key])

  useEffect(() => {
    const all = materials.current
    return () => { all.forEach((m) => m.dispose()); all.clear() }
  }, [])
  return fills
}

function outerRingPoints(f: Feature<Geometry>): [number, number][] {
  const g = f.geometry
  if (g.type === 'Polygon') return g.coordinates[0] as [number, number][]
  if (g.type === 'MultiPolygon') return g.coordinates.flatMap((p) => p[0] as [number, number][])
  return []
}

/**
 * Stripes are computed in the shader from the surface position: parallel planes with the
 * area's own normal cut the sphere in bands, so they need no texture and turn with the
 * globe; fwidth() softens their edges against shimmering. Every fill is drawn with a depth
 * offset towards the camera and without writing depth, so it never fights the globe
 * surface (no flicker).
 */
function fillMaterial(level: AreaFill['level'], normal: [number, number, number]): Material {
  const { color, opacity, striped } = FILL[level]
  return new ShaderMaterial({
    uniforms: {
      color: { value: new Color(color) },
      opacity: { value: opacity },
      period: { value: STRIPE_PERIOD },
      striped: { value: striped ? 1 : 0 },
      normal: { value: new Vector3(...normal) },
      minPixels: { value: STRIPE_MIN_PIXELS },
    },
    vertexShader: `
      varying vec3 vPosition;
      void main() {
        vPosition = position;
        gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
      }`,
    fragmentShader: `
      uniform vec3 color;
      uniform float opacity;
      uniform float period;
      uniform float striped;
      uniform vec3 normal;
      uniform float minPixels;
      varying vec3 vPosition;
      float stripes(float d, float p, float w) {
        float edge = w / p;
        return smoothstep(0.25 - edge, 0.25 + edge, abs(fract(d / p) - 0.5));
      }
      void main() {
        // arc length (globe units) from the stripe system's equator: same width to the edge
        float d = asin(clamp(dot(normalize(vPosition), normal), -1.0, 1.0)) * 100.0;
        float w = fwidth(d); // globe units per screen pixel
        // finest period that still spans minPixels; cross-fade between octaves like a mipmap
        float level = max(log2(minPixels * w / period), 0.0);
        float p0 = period * exp2(floor(level));
        float stripe = mix(stripes(d, p0, w), stripes(d, 2.0 * p0, w), fract(level));
        float alpha = striped > 0.5 ? stripe : 1.0;
        gl_FragColor = vec4(color, opacity * alpha);
      }`,
    transparent: true,
    depthWrite: false,
    polygonOffset: true,
    polygonOffsetFactor: -4,
    polygonOffsetUnits: -4,
  })
}

/**
 * Taps become guesses here, not through globe.gl's onGlobeClick (issue #13): that let a
 * pinch or drag on phones through and, with the render loop paused, sometimes dropped a
 * real click, because it acts on a hover state only the render loop updates. The tap
 * guard decides what a tap is; the tap point is then ray-cast onto the globe directly,
 * so a tap on a country, ring or label counts like one on the globe beneath it, and a
 * tap into space next to the globe sends nothing.
 */
function useTaps(
  globe: React.RefObject<GlobeMethods | undefined>,
  container: React.RefObject<HTMLDivElement | null>,
  interactive: boolean,
  onTap: GlobeProps['onTap'],
) {
  const latest = useRef({ interactive, onTap })
  useEffect(() => { latest.current = { interactive, onTap } })

  useEffect(() => {
    const element = container.current
    if (!element) return
    const guard = createTapGuard()
    const sample = (e: PointerEvent): PointerSample => ({
      pointerId: e.pointerId, pointerType: e.pointerType, button: e.button,
      x: e.clientX, y: e.clientY, time: e.timeStamp,
    })
    const onDown = (e: PointerEvent) => guard.down(sample(e))
    const onMove = (e: PointerEvent) => guard.move(sample(e))
    const onCancel = (e: PointerEvent) => guard.cancel(e.pointerId, e.timeStamp)
    const onUp = (e: PointerEvent) => {
      const point = guard.up(sample(e))
      const instance = globe.current
      if (!point || !instance || !latest.current.interactive) return
      const box = element.getBoundingClientRect()
      const coords = instance.toGlobeCoords(point.x - box.left, point.y - box.top)
      if (coords) latest.current.onTap({ lat: coords.lat, lng: coords.lng })
    }
    const listeners = [
      ['pointerdown', onDown], ['pointermove', onMove], ['pointerup', onUp], ['pointercancel', onCancel],
    ] as const
    listeners.forEach(([type, listener]) => element.addEventListener(type, listener, { passive: true }))
    return () => listeners.forEach(([type, listener]) => element.removeEventListener(type, listener))
  }, [globe, container])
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
    // pointermove too: globe.gl updates hover (AC 14b) only while its loop draws
    const events = ['pointerdown', 'pointermove', 'wheel', 'touchstart'] as const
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
    const material = new LineBasicMaterial({ color: BORDER_COLOR, transparent: true, opacity: BORDER_OPACITY })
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
      // The container gets the height the page layout leaves for it (spec 005 AC 8a).
      setSize({ width: element.clientWidth, height: element.clientHeight })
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
