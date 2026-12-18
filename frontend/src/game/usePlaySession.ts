'use client'

import { useCallback, useEffect, useReducer, useRef } from 'react'
import { fetchResult, startSession, submitGuess } from './api'
import { getDeviceId } from './deviceId'
import { initialState, playReducer, type PlayState } from './playReducer'
import type { Tap } from './types'

/**
 * Wires the pure reducer to the network (spec 004): start on mount, one guess at a
 * time, reload when the view is stale or the tab becomes visible again, fetch the
 * result once the round is over. Refs guard against duplicate requests, including
 * React's development double-run of effects.
 */
export function usePlaySession() {
  const [state, dispatch] = useReducer(playReducer, initialState)
  const stateRef = useRef<PlayState>(state)
  stateRef.current = state
  const deviceId = useRef<string | null>(null)
  const loading = useRef(false)
  const guessing = useRef(false)
  const resultFor = useRef<number | null>(null)

  const device = () => (deviceId.current ??= getDeviceId())

  const load = useCallback(async () => {
    if (loading.current) return
    loading.current = true
    const outcome = await startSession(device())
    loading.current = false
    if (outcome.kind === 'ok') dispatch({ type: 'loaded', session: outcome.value })
    else if (outcome.kind === 'noPuzzle') dispatch({ type: 'noPuzzle' })
    else dispatch({ type: 'loadFailed' })
  }, [])

  const tap = useCallback(async (where: Tap) => {
    const current = stateRef.current
    if (current.phase !== 'playing' || current.needsReload || guessing.current) return
    guessing.current = true
    dispatch({ type: 'tap', tap: where })
    const outcome = await submitGuess(device(), current.session.sessionId, where)
    guessing.current = false
    if (outcome.kind === 'ok') dispatch({ type: 'guessAnswered', answer: outcome.value })
    else if (outcome.kind === 'stale') dispatch({ type: 'stale' })
    else dispatch({ type: 'guessFailed' })
  }, [])

  const retry = useCallback(() => {
    dispatch({ type: 'retry' })
    void load()
  }, [load])

  const loadResult = useCallback(async (sessionId: number) => {
    resultFor.current = sessionId
    const outcome = await fetchResult(device(), sessionId)
    if (outcome.kind === 'ok') dispatch({ type: 'resultLoaded', result: outcome.value })
    else dispatch({ type: 'resultFailed' })
  }, [])

  const retryResult = useCallback(() => {
    if (stateRef.current.phase === 'finished') void loadResult(stateRef.current.session.sessionId)
  }, [loadResult])

  // Start on mount (AC 2).
  useEffect(() => { void load() }, [load])

  // Stale view: reload and redraw (AC 10).
  useEffect(() => { if (state.needsReload) void load() }, [state.needsReload, load])

  // Another tab may have guessed meanwhile (AC 10a).
  useEffect(() => {
    const onVisible = () => {
      if (document.visibilityState === 'visible' && 'session' in stateRef.current && !guessing.current) void load()
    }
    document.addEventListener('visibilitychange', onVisible)
    return () => document.removeEventListener('visibilitychange', onVisible)
  }, [load])

  // Round over: fetch the result once per session (AC 12).
  const finishedSession = state.phase === 'finished' ? state.session.sessionId : null
  useEffect(() => {
    if (finishedSession !== null && resultFor.current !== finishedSession) void loadResult(finishedSession)
  }, [finishedSession, loadResult])

  return { state, tap, retry, retryResult }
}
