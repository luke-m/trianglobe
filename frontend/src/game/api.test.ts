import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { fetchResult, startSession, submitGuess } from './api'

const DEVICE = '11111111-2222-4333-8444-555555555555'
const fetchMock = vi.fn()

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
})
afterEach(() => vi.unstubAllGlobals())

function answer(status: number, body: unknown = {}) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const session = {
  sessionId: 7, questionText: 'Q?', guessBudget: 8, guessesRemaining: 8, targetCount: 5,
  bullseyeRadiusKm: 50, completed: false, guesses: [],
}

test('start sends POST /api/sessions with the device id', async () => {
  fetchMock.mockResolvedValue(answer(201, session))

  const outcome = await startSession(DEVICE)

  expect(outcome).toEqual({ kind: 'ok', value: session })
  const [url, init] = fetchMock.mock.calls[0]
  expect(url).toBe('/api/sessions')
  expect(init.method).toBe('POST')
  expect(new Headers(init.headers).get('X-Device-Id')).toBe(DEVICE)
})

test('start maps 404 to "no puzzle today"', async () => {
  fetchMock.mockResolvedValue(answer(404))

  expect(await startSession(DEVICE)).toEqual({ kind: 'noPuzzle' })
})

test.each([
  ['a 5xx', () => fetchMock.mockResolvedValue(answer(503))],
  ['a network error', () => fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))],
])('start maps %s to failed', async (_, arrange) => {
  arrange()

  expect(await startSession(DEVICE)).toEqual({ kind: 'failed' })
})

test('guess posts the tap as JSON and parses the answer', async () => {
  const hit = { result: 'HIT', seq: 1, targetName: 'Paris', rank: 2, points: 100, guessesRemaining: 7, completed: false }
  fetchMock.mockResolvedValue(answer(200, hit))

  const outcome = await submitGuess(DEVICE, 7, { lat: 48.85, lng: 2.35 })

  expect(outcome).toEqual({ kind: 'ok', value: hit })
  const [url, init] = fetchMock.mock.calls[0]
  expect(url).toBe('/api/sessions/7/guesses')
  expect(init.method).toBe('POST')
  expect(JSON.parse(init.body)).toEqual({ lat: 48.85, lng: 2.35 })
  const headers = new Headers(init.headers)
  expect(headers.get('X-Device-Id')).toBe(DEVICE)
  expect(headers.get('Content-Type')).toBe('application/json')
})

test.each([409, 404])('guess maps %i to stale (the view must be reloaded)', async (status) => {
  fetchMock.mockResolvedValue(answer(status))

  expect(await submitGuess(DEVICE, 7, { lat: 0, lng: 0 })).toEqual({ kind: 'stale' })
})

test.each([
  ['a 5xx', () => fetchMock.mockResolvedValue(answer(500))],
  ['a 400', () => fetchMock.mockResolvedValue(answer(400))],
  ['a network error', () => fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))],
])('guess maps %s to failed', async (_, arrange) => {
  arrange()

  expect(await submitGuess(DEVICE, 7, { lat: 0, lng: 0 })).toEqual({ kind: 'failed' })
})

test('result is fetched with GET and the device id', async () => {
  const result = { sessionId: 7, questionText: 'Q?', targets: [], guesses: [], score: {} }
  fetchMock.mockResolvedValue(answer(200, result))

  expect(await fetchResult(DEVICE, 7)).toEqual({ kind: 'ok', value: result })
  const [url, init] = fetchMock.mock.calls[0]
  expect(url).toBe('/api/sessions/7/result')
  expect(init.method ?? 'GET').toBe('GET')
  expect(new Headers(init.headers).get('X-Device-Id')).toBe(DEVICE)
})

test('result maps any error to failed', async () => {
  fetchMock.mockResolvedValue(answer(409))

  expect(await fetchResult(DEVICE, 7)).toEqual({ kind: 'failed' })
})
