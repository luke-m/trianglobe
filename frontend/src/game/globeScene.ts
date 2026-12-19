import { circle } from './circle'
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
    CONTINENT: '#facc15',
    REGION: '#fb923c',
    // dark orange, not red: red reads as "wrong", but the right country is good news
    COUNTRY: '#ea580c',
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
  CONTINENT: { color: '#facc15', opacity: 0.6, striped: true },
  REGION: { color: '#fb923c', opacity: 0.7, striped: true },
  COUNTRY: { color: '#c2410c', opacity: 0.55, striped: false },
}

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
      labels.push({ lat: g.lat, lng: g.lng, text: level === 'NONE' ? 'Cold' : globeText(g.hint?.areaName ?? ''), color })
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
  const fills = new Map<string, Exclude<HintLevel, 'NONE'>>()
  for (const g of guesses) {
    const level = g.hint?.level
    if (g.result !== 'MISS' || !level || level === 'NONE') continue
    for (const code of g.hint?.countryCodes ?? []) {
      const current = fills.get(code)
      if (!current || HEAT[level] > HEAT[current]) fills.set(code, level)
    }
  }
  return fills
}

/** The fills the globe draws: none in the end reveal (AC 17). */
export function fillsFor(guesses: PlayedGuess[], reveal: Result | undefined) {
  return reveal ? new Map<string, Exclude<HintLevel, 'NONE'>>() : hintFills(guesses)
}
