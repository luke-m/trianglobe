import { circle } from './circle'
import { hitLabel } from './globeProps'
import type { PlayedGuess, Tap } from './types'

/**
 * What the globe draws, as plain data: rings (paths layer) and labels (labels layer).
 * Pure functions, so the look is testable without WebGL; the globe only renders them.
 */
export const COLOR = {
  hit: '#4ade80',
  miss: '#fb923c',
  pending: '#e2e8f0',
  distance: 'rgba(251, 146, 60, 0.55)',
} as const

const BULLSEYE_RING_WIDTH = 3
const DISTANCE_RING_WIDTH = 2

export interface Ring { points: Tap[]; color: string; width: number }
export interface Label { lat: number; lng: number; text: string; color: string }
export interface Scene { rings: Ring[]; labels: Label[] }

/** The running round (spec 004 AC 6, 7, 7a, 7b): taps with their rings and answers. */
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
      labels.push({ lat: g.lat, lng: g.lng, text: hitLabel(g, targetCount), color: COLOR.hit })
    } else {
      rings.push({ points: circle(g, bullseyeRadiusKm), color: COLOR.miss, width: BULLSEYE_RING_WIDTH })
      if (g.distanceKm) rings.push({ points: circle(g, g.distanceKm), color: COLOR.distance, width: DISTANCE_RING_WIDTH })
      labels.push({ lat: g.lat, lng: g.lng, text: `${g.distanceKm?.toLocaleString('en')} km`, color: COLOR.miss })
    }
  }
  if (pendingTap) {
    rings.push({ points: circle(pendingTap, bullseyeRadiusKm), color: COLOR.pending, width: BULLSEYE_RING_WIDTH })
    labels.push({ ...pendingTap, text: '…', color: COLOR.pending })
  }
  return { rings, labels }
}
