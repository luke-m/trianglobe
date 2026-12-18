import { feature } from 'topojson-client'
import type { Feature, Geometry } from 'geojson'
import type { Topology } from 'topojson-specification'

/**
 * The country borders ship as TopoJSON (Natural Earth 1:50m via world-atlas): shared
 * edges are stored once, so the file is a fraction of the GeoJSON size. The globe draws
 * GeoJSON features, so they are converted once in the browser (spec 004 AC 12a).
 */
export function bordersFromTopology(topology: unknown): Feature<Geometry>[] {
  const topo = topology as Topology
  const countries = topo?.objects?.countries
  if (!countries) return []
  const result = feature(topo, countries)
  return 'features' in result ? result.features : [result]
}

/**
 * Every border edge of every country as one flat list of line-segment endpoints
 * (x, y, z per endpoint), ready for a single THREE.LineSegments: one draw call for all
 * borders instead of one or more objects per country (issue #12).
 */
export function borderLinePositions(
  features: Feature<Geometry>[],
  project: (lat: number, lng: number) => { x: number; y: number; z: number },
): Float32Array {
  const rings: number[][][] = []
  for (const f of features) {
    if (f.geometry.type === 'Polygon') rings.push(...f.geometry.coordinates)
    else if (f.geometry.type === 'MultiPolygon') f.geometry.coordinates.forEach((p) => rings.push(...p))
  }
  const edges = rings.reduce((sum, ring) => sum + Math.max(ring.length - 1, 0), 0)
  const positions = new Float32Array(edges * 6)
  let i = 0
  for (const ring of rings) {
    for (let k = 0; k < ring.length - 1; k++) {
      for (const [lng, lat] of [ring[k], ring[k + 1]]) {
        const p = project(lat, lng)
        positions[i++] = p.x
        positions[i++] = p.y
        positions[i++] = p.z
      }
    }
  }
  return positions
}
