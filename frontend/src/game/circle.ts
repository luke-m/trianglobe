/**
 * Points of a circle of `radiusKm` around `centre` on the sphere, for drawing the
 * bullseye and miss-distance rings (spec 004 AC 7a/7b). Pure drawing geometry: it turns
 * a radius the server sent into a line; it decides nothing about the game (plan
 * decision 4).
 */
const EARTH_RADIUS_KM = 6371.0 // same Earth radius as the backend's GeoPoint
const SEGMENTS = 96

export function circle(centre: { lat: number; lng: number }, radiusKm: number) {
  const r = Math.PI / 180
  const lat1 = centre.lat * r
  const lng1 = centre.lng * r
  const angular = radiusKm / EARTH_RADIUS_KM
  const points: { lat: number; lng: number }[] = []
  for (let i = 0; i < SEGMENTS; i++) {
    const bearing = (2 * Math.PI * i) / SEGMENTS
    const lat2 = Math.asin(
      Math.sin(lat1) * Math.cos(angular) + Math.cos(lat1) * Math.sin(angular) * Math.cos(bearing),
    )
    const lng2 = lng1 + Math.atan2(
      Math.sin(bearing) * Math.sin(angular) * Math.cos(lat1),
      Math.cos(angular) - Math.sin(lat1) * Math.sin(lat2),
    )
    points.push({ lat: lat2 / r, lng: normalize(lng2 / r) })
  }
  points.push(points[0])
  return points
}

function normalize(lng: number) {
  return ((((lng + 180) % 360) + 360) % 360) - 180
}
