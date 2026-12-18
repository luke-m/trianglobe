import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { getDeviceId } from './deviceId'

const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/

beforeEach(() => localStorage.clear())
afterEach(() => vi.unstubAllGlobals())

test('creates a UUID v4 on the first visit and stores it', () => {
  const id = getDeviceId()

  expect(id).toMatch(UUID_V4)
  expect(localStorage.getItem('trianglobe.deviceId')).toBe(id)
})

test('reuses the stored id on later visits', () => {
  const first = getDeviceId()

  expect(getDeviceId()).toBe(first)
})

test('works where crypto.randomUUID is missing (plain HTTP is not a secure context)', () => {
  vi.stubGlobal('crypto', { getRandomValues: crypto.getRandomValues.bind(crypto) })

  expect(getDeviceId()).toMatch(UUID_V4)
})

test('replaces a stored value that is not a UUID', () => {
  localStorage.setItem('trianglobe.deviceId', 'garbage')

  expect(getDeviceId()).toMatch(UUID_V4)
})
