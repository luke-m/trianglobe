import { circle } from './circle'
import type { Geometry, Position } from 'geojson'
import { hitLabel } from './globeProps'
import type { HintLevel, PlayedGuess, Result, Tap } from './types'

/**
 * What the globe draws, as plain data: rings (paths layer) and labels (labels layer).
 * Pure functions, so the look is testable without WebGL; the globe only renders them.
 */
export const COLOR = {
  hit: '#4ade80',
  miss: '#fb923c',
  pending: '#e2e8f0',
  /**
   * Spec 006 AC 14: a miss's colour by its hint, cold → hot. Rings and labels use these;
   * the area fills use the same hues, translucent (FILL).
   */
  hint: {
    NONE: '#60a5fa',
    CONTINENT: '#fde047',
    REGION: '#fdba74',
    // orange, never red: red reads as "wrong", but the right country is good news
    COUNTRY: '#fb923c',
  } satisfies Record<HintLevel, string>,
  /** End reveal (spec 005 Q1): a target the player did not find. */
  unfound: '#f87171',
  /** End reveal: the player's taps, as small markers without a label. */
  tap: '#e2e8f0',
} as const

const BULLSEYE_RING_WIDTH = 3

/**
 * How each hinted area is marked (spec 006 AC 14, amended): continent and region as
 * stripes in their colour, so they show on desert too; the country as a solid fill.
 */
export const FILL: Record<Exclude<HintLevel, 'NONE'>, { color: string; opacity: number; striped: boolean }> = {
  CONTINENT: { color: '#fde047', opacity: 0.35, striped: true },
  REGION: { color: '#fdba74', opacity: 0.45, striped: true },
  COUNTRY: { color: '#f97316', opacity: 0.3, striped: false },
}

/** Hint names on the globe are translucent, so they cover less relief (AC 14b). */
export const HINT_LABEL_OPACITY = 0.7

/**
 * The globe's label font has no accented Latin letters and draws them as "?" (spec 006
 * AC 14a), so labels on the globe drop accents: "Côte d'Ivoire" → "Cote d'Ivoire".
 * Text outside the globe keeps them.
 */
export function globeText(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/ß/g, 'ss').replace(/[Øø]/g, (c) => (c === 'Ø' ? 'O' : 'o'))
    .replace(/Æ/g, 'AE').replace(/æ/g, 'ae').replace(/Œ/g, 'OE').replace(/œ/g, 'oe')
    .replace(/[Łł]/g, (c) => (c === 'Ł' ? 'L' : 'l')).replace(/[Đđ]/g, (c) => (c === 'Đ' ? 'D' : 'd'))
}

/** Cold → hot: a later hint only replaces an earlier one for a country if it is hotter. */
const HEAT: Record<HintLevel, number> = { NONE: 0, CONTINENT: 1, REGION: 2, COUNTRY: 3 }

export interface Ring { points: Tap[]; color: string; width: number }
export interface Label { lat: number; lng: number; text: string; color: string }

/** '#rrggbb' → 'rgba(r, g, b, a)': hint labels are translucent (spec 006 AC 14b). */
export function withAlpha(hex: string, alpha: number): string {
  const n = parseInt(hex.slice(1), 16)
  return `rgba(${(n >> 16) & 255}, ${(n >> 8) & 255}, ${n & 255}, ${alpha})`
}
export interface Scene { rings: Ring[]; labels: Label[] }

/** The running round (spec 004 AC 6, 7, 7a; spec 006 AC 13–15): taps with their rings and answers. */
export function playScene(
  guesses: PlayedGuess[],
  pendingTap: Tap | undefined,
  bullseyeRadiusKm: number,
  targetCount: number,
): Scene {
  const rings: Ring[] = []
  const labels: Label[] = []
  for (const g of guesses) {
    if (g.result === 'HIT') {
      rings.push({ points: circle(g, bullseyeRadiusKm), color: COLOR.hit, width: BULLSEYE_RING_WIDTH })
      labels.push({ lat: g.lat, lng: g.lng, text: globeText(hitLabel(g, targetCount)), color: COLOR.hit })
    } else {
      const level = g.hint?.level ?? 'NONE'
      const color = COLOR.hint[level]
      rings.push({ points: circle(g, bullseyeRadiusKm), color, width: BULLSEYE_RING_WIDTH })
      const text = level === 'NONE' ? 'Cold' : globeText(g.hint?.areaName ?? '')
      labels.push({ lat: g.lat, lng: g.lng, text, color: withAlpha(color, HINT_LABEL_OPACITY) })
    }
  }
  if (pendingTap) {
    rings.push({ points: circle(pendingTap, bullseyeRadiusKm), color: COLOR.pending, width: BULLSEYE_RING_WIDTH })
    labels.push({ ...pendingTap, text: '…', color: COLOR.pending })
  }
  return { rings, labels }
}

/**
 * The end reveal (spec 005 AC 1–4): every target at its own position with name, rank and
 * bullseye ring, green if found and red if not; the player's taps as unlabelled markers.
 * Tap rings and hint fills are left out (005 Q1, 006 AC 17). Draws only what the result contains: the
 * server sends it for finished sessions only.
 */
export function revealScene(result: Result, bullseyeRadiusKm: number): Scene {
  const count = result.targets.length
  const rings: Ring[] = []
  const labels: Label[] = []
  for (const t of result.targets) {
    const color = t.found ? COLOR.hit : COLOR.unfound
    rings.push({ points: circle(t, bullseyeRadiusKm), color, width: BULLSEYE_RING_WIDTH })
    labels.push({ lat: t.lat, lng: t.lng, text: globeText(`${t.name} — place ${t.rank} of ${count}`), color })
  }
  for (const g of result.guesses) labels.push({ lat: g.lat, lng: g.lng, text: '', color: COLOR.tap })
  return { rings, labels }
}

/**
 * Spec 006 AC 14: the countries to fill on the globe, by ISO numeric code, each with the
 * hottest hint any miss gave it. Hints stay as they were given, also after later hits
 * (Q14). Only what the server sent: the hint lists its own countries.
 */
export function hintFills(guesses: PlayedGuess[]): Map<string, Exclude<HintLevel, 'NONE'>> {
  return new Map([...hintFillAreas(guesses)].map(([code, fill]) => [code, fill.level]))
}

export type AreaFill = { level: Exclude<HintLevel, 'NONE'>; area: string }

/**
 * Like hintFills, plus the area each country is marked for: the area of its hottest hint.
 * Every area gets its own stripe direction, so neighbouring areas don't share one pattern.
 * None in the end reveal (AC 17).
 */
export function hintFillAreas(guesses: PlayedGuess[], reveal?: Result): Map<string, AreaFill> {
  const fills = new Map<string, AreaFill>()
  if (reveal) return fills
  for (const g of guesses) {
    const level = g.hint?.level
    if (g.result !== 'MISS' || !level || level === 'NONE') continue
    for (const code of g.hint?.countryCodes ?? []) {
      const current = fills.get(code)
      if (!current || HEAT[level] > HEAT[current.level]) fills.set(code, { level, area: g.hint?.areaName ?? code })
    }
  }
  return fills
}

export type Vec3 = [number, number, number]

const RAD = Math.PI / 180

/** A point on the globe as a unit vector in the globe's own 3D frame (three-globe's polar2Cartesian). */
export function toGlobe(lat: number, lng: number): Vec3 {
  const phi = (90 - lat) * RAD
  const theta = (90 - lng) * RAD
  return [Math.sin(phi) * Math.cos(theta), Math.cos(phi), Math.sin(phi) * Math.sin(theta)]
}

function normalize(v: Vec3): Vec3 {
  const length = Math.hypot(...v)
  return [v[0] / length, v[1] / length, v[2] / length]
}

function cross(a: Vec3, b: Vec3): Vec3 {
  return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]
}

/** The middle of [lng, lat] points (GeoJSON order) on the sphere: their mean direction. */
export function areaCenter(points: [number, number][]): Vec3 {
  const sum: Vec3 = [0, 0, 0]
  for (const [lng, lat] of points) {
    const v = toGlobe(lat, lng)
    sum[0] += v[0]; sum[1] += v[1]; sum[2] += v[2]
  }
  return normalize(sum)
}

/**
 * Stripes are the cuts of parallel planes through the sphere, so they always circle some
 * point. Choosing the planes' normal perpendicular to the area's centre puts that point
 * 90° away from the area: there the stripes run nearly straight and parallel, at 45° to
 * north (spec 006 AC 14, amended after Lukas's playtest showed stripes fanning out from Iraq).
 */
export function stripeNormal(center: Vec3): Vec3 {
  const up: Vec3 = [0, 1, 0]
  const eastRaw = cross(up, center)
  const east = Math.hypot(...eastRaw) < 1e-6 ? [1, 0, 0] as Vec3 : normalize(eastRaw)
  const north = cross(center, east)
  return normalize([east[0] + north[0], east[1] + north[1], east[2] + north[2]])
}

/** The fills the globe draws: none in the end reveal (AC 17). */
export function fillsFor(guesses: PlayedGuess[], reveal: Result | undefined) {
  return new Map([...hintFillAreas(guesses, reveal)].map(([code, fill]) => [code, fill.level]))
}

/**
 * A ring that crosses ±180° (Russia's mainland, Fiji) jumps from 179 to -179. globe.gl's
 * polygon triangulation then takes a spherical path that blocks the page for seconds
 * (3.5 s for Russia alone, measured). Continuing the longitudes past 180 instead keeps it
 * on the fast planar path (0.15 s); on the globe the point is the same. Holes are shifted
 * to sit next to their outer ring. Rings on one side of ±180° come back unchanged.
 */
export function unwrapAntimeridian<G extends Geometry>(geometry: G): G {
  const unwrapPolygon = (rings: Position[][]): Position[][] => {
    const unwrapped = rings.map(unwrapRing)
    const anchor = unwrapped[0]?.[0]?.[0] ?? 0
    return unwrapped.map((ring, i) => {
      if (i === 0 || ring.length === 0) return ring
      const shift = Math.round((anchor - ring[0][0]) / 360) * 360
      return shift === 0 ? ring : ring.map(([lng, lat]) => [lng + shift, lat])
    })
  }
  if (geometry.type === 'Polygon') return { ...geometry, coordinates: unwrapPolygon(geometry.coordinates) }
  if (geometry.type === 'MultiPolygon') return { ...geometry, coordinates: geometry.coordinates.map(unwrapPolygon) }
  return geometry
}

function unwrapRing(ring: Position[]): Position[] {
  let shift = 0
  let previous: number | undefined
  let changed = false
  const out = ring.map(([lng, lat]) => {
    if (previous !== undefined && Math.abs(lng + shift - previous) > 180) {
      shift += previous > lng + shift ? 360 : -360
    }
    previous = lng + shift
    if (shift !== 0) changed = true
    return [lng + shift, lat]
  })
  return changed ? out : ring
}
