import { describe, expect, test } from 'vitest'
import { COLOR, playScene } from './globeScene'
import type { PlayedGuess } from './types'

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
