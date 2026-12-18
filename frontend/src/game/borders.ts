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
