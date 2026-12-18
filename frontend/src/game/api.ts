import type { GuessAnswer, Result, Session, Tap } from './types'

/**
 * The only module that talks HTTP. Every call carries X-Device-Id; status codes are
 * mapped to the few outcomes the play flow cares about (spec 004 AC 4, 5, 10, 11).
 */
export type Outcome<T, Extra extends { kind: string } = never> =
  | { kind: 'ok'; value: T }
  | { kind: 'failed' }
  | Extra

export async function startSession(deviceId: string): Promise<Outcome<Session, { kind: 'noPuzzle' }>> {
  const response = await send('/api/sessions', deviceId, { method: 'POST' })
  if (response?.status === 404) return { kind: 'noPuzzle' }
  return parse<Session>(response)
}

/** 409 (finished or out of sync) and 404 (session gone, e.g. DB wiped) both mean: reload. */
export async function submitGuess(
  deviceId: string,
  sessionId: number,
  tap: Tap,
): Promise<Outcome<GuessAnswer, { kind: 'stale' }>> {
  const response = await send(`/api/sessions/${sessionId}/guesses`, deviceId, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ lat: tap.lat, lng: tap.lng }),
  })
  if (response?.status === 409 || response?.status === 404) return { kind: 'stale' }
  return parse<GuessAnswer>(response)
}

export async function fetchResult(deviceId: string, sessionId: number): Promise<Outcome<Result>> {
  return parse<Result>(await send(`/api/sessions/${sessionId}/result`, deviceId, { method: 'GET' }))
}

async function send(url: string, deviceId: string, init: RequestInit): Promise<Response | null> {
  const headers = new Headers(init.headers)
  headers.set('X-Device-Id', deviceId)
  try {
    return await fetch(url, { ...init, headers })
  } catch {
    return null // network error
  }
}

async function parse<T>(response: Response | null): Promise<{ kind: 'ok'; value: T } | { kind: 'failed' }> {
  if (!response?.ok) return { kind: 'failed' }
  try {
    return { kind: 'ok', value: (await response.json()) as T }
  } catch {
    return { kind: 'failed' }
  }
}
