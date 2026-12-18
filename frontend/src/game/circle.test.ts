import { expect, test } from 'vitest'
import { circle } from './circle'

// Test-only reference: great-circle distance in km (same Earth radius as the backend).
function km(a: { lat: number; lng: number }, b: { lat: number; lng: number }) {
  const r = Math.PI / 180
  const h = Math.sin(((b.lat - a.lat) * r) / 2) ** 2 +
    Math.cos(a.lat * r) * Math.cos(b.lat * r) * Math.sin(((b.lng - a.lng) * r) / 2) ** 2
  return 2 * 6371.0 * Math.asin(Math.sqrt(h))
}

test.each([
  ['Paris, bullseye', { lat: 48.85, lng: 2.35 }, 50],
  ['Paris, long miss', { lat: 48.85, lng: 2.35 }, 4200],
  ['near the north pole', { lat: 89.5, lng: 0 }, 300],
  ['on the antimeridian', { lat: -17, lng: 179.9 }, 800],
])('every point lies at the radius (%s)', (_, centre, radiusKm) => {
  const points = circle(centre, radiusKm)

  expect(points.length).toBeGreaterThan(32)
  for (const p of points) {
    expect(Math.abs(km(centre, p) - radiusKm)).toBeLessThan(radiusKm * 0.01)
    expect(p.lng).toBeGreaterThanOrEqual(-180)
    expect(p.lng).toBeLessThanOrEqual(180)
  }
})

test('the ring is closed', () => {
  const points = circle({ lat: 10, lng: 20 }, 100)

  expect(points.at(-1)).toEqual(points[0])
})
