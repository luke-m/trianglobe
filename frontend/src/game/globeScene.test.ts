import { describe, expect, test } from 'vitest'
import { COLOR, playScene, revealScene } from './globeScene'
import type { PlayedGuess, Result } from './types'

const hit: PlayedGuess = { seq: 1, lat: 48.85, lng: 2.35, result: 'HIT', targetName: 'Paris', rank: 2 }
const miss: PlayedGuess = { seq: 2, lat: 10, lng: 20, result: 'MISS', distanceKm: 900 }

describe('playScene (spec 004: what the globe draws during play)', () => {
  test('a hit gets a green bullseye ring and its name and rank', () => {
    const scene = playScene([hit], undefined, 50, 5)

    expect(scene.rings).toHaveLength(1)
    expect(scene.rings[0]).toMatchObject({ color: COLOR.hit, width: 3 })
    expect(scene.labels).toEqual([{ lat: 48.85, lng: 2.35, text: 'Paris — place 2 of 5', color: COLOR.hit }])
  })

  test('a miss gets a bullseye ring, a distance ring and its distance', () => {
    const scene = playScene([miss], undefined, 50, 5)

    expect(scene.rings.map((r) => [r.color, r.width])).toEqual([[COLOR.miss, 3], [COLOR.distance, 2]])
    expect(scene.labels).toEqual([{ lat: 10, lng: 20, text: '900 km', color: COLOR.miss }])
  })

  test('the rings have the bullseye radius and the miss distance', () => {
    const [bullseye, distance] = playScene([miss], undefined, 50, 5).rings
    const north = (ring: { points: { lat: number }[] }) => Math.max(...ring.points.map((p) => p.lat))

    // 1° of latitude is ~111.2 km
    expect(north(bullseye) - 10).toBeCloseTo(50 / 111.2, 1)
    expect(north(distance) - 10).toBeCloseTo(900 / 111.2, 0)
  })

  test('a tap in flight gets a pending ring and a placeholder label', () => {
    const scene = playScene([], { lat: 1, lng: 2 }, 50, 5)

    expect(scene.rings).toHaveLength(1)
    expect(scene.rings[0].color).toBe(COLOR.pending)
    expect(scene.labels).toEqual([{ lat: 1, lng: 2, text: '…', color: COLOR.pending }])
  })
})

const result: Result = {
  sessionId: 7,
  questionText: 'Largest French-speaking cities?',
  targets: [
    { name: 'Kinshasa', rank: 1, lat: -4.32, lng: 15.31, found: false },
    { name: 'Paris', rank: 2, lat: 48.86, lng: 2.35, found: true, foundByGuess: 1 },
  ],
  guesses: [hit, miss],
  score: { targetsFound: 1, unusedGuesses: 0, pointsForTargets: 100, pointsForUnusedGuesses: 0, total: 100 },
}

describe('revealScene (spec 005: the end reveal)', () => {
  test('every target is labelled with name and rank, green if found, red if not (AC 1, 2)', () => {
    const { labels } = revealScene(result, 50)
    const targets = labels.filter((l) => l.text !== '')

    expect(targets).toEqual([
      { lat: -4.32, lng: 15.31, text: 'Kinshasa — place 1 of 2', color: COLOR.unfound },
      { lat: 48.86, lng: 2.35, text: 'Paris — place 2 of 2', color: COLOR.hit },
    ])
  })

  test('every target gets a bullseye ring at its own position in its colour (AC 2)', () => {
    const { rings } = revealScene(result, 50)
    const centre = (r: { points: { lat: number; lng: number }[] }) =>
      r.points.reduce((sum, p) => sum + p.lat, 0) / r.points.length

    expect(rings.map((r) => r.color)).toEqual([COLOR.unfound, COLOR.hit])
    expect(centre(rings[0])).toBeCloseTo(-4.32, 1)
    expect(centre(rings[1])).toBeCloseTo(48.86, 1)
  })

  test('taps stay as unlabelled markers; no tap rings, no distances (AC 3)', () => {
    const { rings, labels } = revealScene(result, 50)
    const taps = labels.filter((l) => l.text === '')

    expect(taps).toEqual([
      { lat: 48.85, lng: 2.35, text: '', color: COLOR.tap },
      { lat: 10, lng: 20, text: '', color: COLOR.tap },
    ])
    expect(rings).toHaveLength(result.targets.length)
    expect(labels.some((l) => l.text.includes('km'))).toBe(false)
  })

  test('draws nothing that is not in the result (AC 4)', () => {
    const empty: Result = { ...result, targets: [], guesses: [] }

    expect(revealScene(empty, 50)).toEqual({ rings: [], labels: [] })
  })
})
