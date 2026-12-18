import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from 'vitest'
import { bordersFromTopology } from './borders'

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
