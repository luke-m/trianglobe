import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from 'vitest'
import { borderLinePositions, bordersFromTopology } from './borders'

test('turns the shipped 1:50m TopoJSON into one GeoJSON feature per country', () => {
  const topology = JSON.parse(readFileSync(join(__dirname, '../../public/globe/countries-50m.json'), 'utf8'))

  const features = bordersFromTopology(topology)

  expect(features.length).toBeGreaterThan(200)
  for (const f of features) {
    expect(f.type).toBe('Feature')
    expect(['Polygon', 'MultiPolygon']).toContain(f.geometry.type)
  }
})

test('an unexpected file yields no borders instead of an error', () => {
  expect(bordersFromTopology({ type: 'Topology', objects: {} })).toEqual([])
})

test('all borders become one list of line segments: two endpoints per ring edge', () => {
  const square = {
    type: 'Feature' as const,
    properties: {},
    geometry: { type: 'Polygon' as const, coordinates: [[[0, 0], [10, 0], [10, 10], [0, 10], [0, 0]]] },
  }
  const twoIslands = {
    type: 'Feature' as const,
    properties: {},
    geometry: {
      type: 'MultiPolygon' as const,
      coordinates: [[[[20, 20], [21, 20], [21, 21], [20, 20]]], [[[30, 30], [31, 30], [31, 31], [30, 30]]]],
    },
  }

  // GeoJSON order is [lng, lat]; the projection gets (lat, lng).
  const positions = borderLinePositions([square, twoIslands], (lat, lng) => ({ x: lng, y: lat, z: 1 }))

  expect(positions).toBeInstanceOf(Float32Array)
  expect(positions.length).toBe((4 + 3 + 3) * 2 * 3) // edges × endpoints × xyz
  expect(Array.from(positions.slice(0, 6))).toEqual([0, 0, 1, 10, 0, 1])
})
