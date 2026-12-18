/**
 * The player's identity until M3: a random UUID kept in localStorage and sent as
 * X-Device-Id on every API call (spec 004 AC 1).
 *
 * Built from crypto.getRandomValues, not crypto.randomUUID: the latter exists only in a
 * secure context (HTTPS or localhost), and the live site runs on plain HTTP.
 */
const STORAGE_KEY = 'trianglobe.deviceId'
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

export function getDeviceId(): string {
  const stored = localStorage.getItem(STORAGE_KEY)
  if (stored && UUID.test(stored)) return stored
  const created = uuidV4()
  localStorage.setItem(STORAGE_KEY, created)
  return created
}

function uuidV4(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40 // version 4
  bytes[8] = (bytes[8] & 0x3f) | 0x80 // RFC 4122 variant
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

/** Testing aid (spec 004 AC 14a): the next getDeviceId() creates a new player. */
export function forgetDeviceId(): void {
  localStorage.removeItem(STORAGE_KEY)
}
