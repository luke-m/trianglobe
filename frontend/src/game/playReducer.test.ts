import { describe, expect, test } from 'vitest'
import { found, initialState, playReducer, type PlayState } from './playReducer'
import type { GuessAnswer, PlayedGuess, Result, Session } from './types'

function session(overrides: Partial<Session> = {}): Session {
  return {
    sessionId: 7, questionText: 'Largest French-speaking cities?', guessBudget: 8,
    guessesRemaining: 8, targetCount: 5, bullseyeRadiusKm: 50, completed: false, guesses: [],
    ...overrides,
  }
}

const hitOne: PlayedGuess = { seq: 1, lat: 48.85, lng: 2.35, result: 'HIT', targetName: 'Paris', rank: 2 }
const missTwo: PlayedGuess = { seq: 2, lat: 10, lng: 10, result: 'MISS', hint: { level: 'NONE' } }

function playing(overrides: Partial<Session> = {}): PlayState {
  return playReducer(initialState, { type: 'loaded', session: session(overrides) })
}

function answer(overrides: Partial<GuessAnswer>): GuessAnswer {
  return { result: 'MISS', seq: 1, hint: { level: 'NONE' }, guessesRemaining: 7, completed: false, ...overrides }
}

describe('start and resume', () => {
  test('starts loading', () => {
    expect(initialState.phase).toBe('loading')
  })

  test('a loaded session is playable with the server counters', () => {
    const state = playing({ guessesRemaining: 8 })

    expect(state.phase).toBe('playing')
    if (state.phase !== 'playing') return
    expect(state.session.questionText).toBe('Largest French-speaking cities?')
    expect(state.session.guessesRemaining).toBe(8)
    expect(found(state.session)).toBe(0)
  })

  test('a resumed session brings its earlier guesses back (AC 3)', () => {
    const state = playing({ guesses: [hitOne, missTwo], guessesRemaining: 6 })

    if (state.phase !== 'playing') throw new Error(state.phase)
    expect(state.session.guesses).toEqual([hitOne, missTwo])
    expect(found(state.session)).toBe(1)
  })

  test('an already completed session loads as finished (AC 12)', () => {
    expect(playing({ completed: true }).phase).toBe('finished')
  })

  test('no puzzle today (AC 4)', () => {
    expect(playReducer(initialState, { type: 'noPuzzle' }).phase).toBe('noPuzzle')
  })

  test('start failing shows the error, retry goes back to loading (AC 5)', () => {
    const failed = playReducer(initialState, { type: 'loadFailed' })
    expect(failed.phase).toBe('error')

    expect(playReducer(failed, { type: 'retry' }).phase).toBe('loading')
  })

  test('a failing background reload keeps the current game on screen', () => {
    const state = playing()

    expect(playReducer(state, { type: 'loadFailed' })).toEqual({ ...state, needsReload: false })
  })
})

describe('guessing', () => {
  test('a tap while playing is sent and blocks further taps (AC 9)', () => {
    const submitting = playReducer(playing(), { type: 'tap', tap: { lat: 1, lng: 2 } })

    expect(submitting.phase).toBe('submitting')
    expect(playReducer(submitting, { type: 'tap', tap: { lat: 3, lng: 4 } })).toBe(submitting)
  })

  test('a HIT is drawn with name and rank, found goes up (AC 6)', () => {
    const submitting = playReducer(playing(), { type: 'tap', tap: { lat: 48.85, lng: 2.35 } })

    const state = playReducer(submitting, {
      type: 'guessAnswered',
      answer: answer({ result: 'HIT', seq: 1, targetName: 'Paris', rank: 2, points: 100, hint: undefined }),
    })

    if (state.phase !== 'playing') throw new Error(state.phase)
    expect(state.session.guesses).toEqual([hitOne])
    expect(found(state.session)).toBe(1)
    expect(state.session.guessesRemaining).toBe(7)
  })

  test('a MISS is drawn with its distance (AC 7)', () => {
    const submitting = playReducer(playing(), { type: 'tap', tap: { lat: 10, lng: 10 } })

    const state = playReducer(submitting, { type: 'guessAnswered', answer: answer({ seq: 1, hint: { level: 'NONE' } }) })

    if (state.phase !== 'playing') throw new Error(state.phase)
    expect(state.session.guesses).toEqual([{ seq: 1, lat: 10, lng: 10, result: 'MISS', hint: { level: 'NONE' } }])
    expect(found(state.session)).toBe(0)
  })

  test('only server fields are kept: points and unknown fields are not stored (AC 8)', () => {
    const submitting = playReducer(playing(), { type: 'tap', tap: { lat: 10, lng: 10 } })
    const sneaky = { ...answer({ seq: 1 }), secret: 'x' } as GuessAnswer

    const state = playReducer(submitting, { type: 'guessAnswered', answer: sneaky })

    if (state.phase !== 'playing') throw new Error(state.phase)
    expect(Object.keys(state.session.guesses[0]).sort()).toEqual(['hint', 'lat', 'lng', 'result', 'seq'])
  })

  test('a seq gap marks the view stale and draws nothing (AC 10)', () => {
    const submitting = playReducer(playing(), { type: 'tap', tap: { lat: 10, lng: 10 } })

    const state = playReducer(submitting, { type: 'guessAnswered', answer: answer({ seq: 2 }) })

    if (state.phase !== 'playing') throw new Error(state.phase)
    expect(state.needsReload).toBe(true)
    expect(state.session.guesses).toEqual([])
  })

  test('a stale answer (409/404) asks for a reload; taps wait until it is done (AC 10)', () => {
    const submitting = playReducer(playing(), { type: 'tap', tap: { lat: 10, lng: 10 } })

    const stale = playReducer(submitting, { type: 'stale' })

    expect(stale.needsReload).toBe(true)
    expect(playReducer(stale, { type: 'tap', tap: { lat: 1, lng: 1 } })).toBe(stale)
    const reloaded = playReducer(stale, { type: 'loaded', session: session({ guesses: [missTwo] }) })
    expect(reloaded.needsReload).toBe(false)
  })

  test('a failed guess draws nothing, keeps the counters and shows an error (AC 11)', () => {
    const before = playing()
    const submitting = playReducer(before, { type: 'tap', tap: { lat: 10, lng: 10 } })

    const state = playReducer(submitting, { type: 'guessFailed' })

    if (state.phase !== 'playing') throw new Error(state.phase)
    expect(state.guessFailed).toBe(true)
    expect(state.session).toEqual(before.phase === 'playing' && before.session)
    const next = playReducer(state, { type: 'tap', tap: { lat: 1, lng: 1 } })
    expect(next.phase).toBe('submitting')
    if (next.phase === 'submitting') expect(next.guessFailed).toBe(false)
  })
})

describe('end of session', () => {
  test('a completing answer finishes the round and blocks taps (AC 12)', () => {
    const submitting = playReducer(playing({ guessesRemaining: 1 }), { type: 'tap', tap: { lat: 10, lng: 10 } })

    const state = playReducer(submitting, {
      type: 'guessAnswered', answer: answer({ seq: 1, guessesRemaining: 0, completed: true }),
    })

    expect(state.phase).toBe('finished')
    expect(playReducer(state, { type: 'tap', tap: { lat: 1, lng: 1 } })).toBe(state)
  })

  test('the fetched result is kept for the end reveal (AC 12)', () => {
    const finished = playing({ completed: true })
    const result = { sessionId: 7 } as Result

    const state = playReducer(finished, { type: 'resultLoaded', result })

    if (state.phase !== 'finished') throw new Error(state.phase)
    expect(state.result).toBe(result)
  })

  test('a failed result fetch is remembered, the round stays over', () => {
    const state = playReducer(playing({ completed: true }), { type: 'resultFailed' })

    if (state.phase !== 'finished') throw new Error(state.phase)
    expect(state.resultFailed).toBe(true)
  })
})
