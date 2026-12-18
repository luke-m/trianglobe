import type { GuessAnswer, PlayedGuess, Result, Session, Tap } from './types'

/**
 * The play flow as a pure state machine (spec 004):
 * loading → noPuzzle | error | playing ⇄ submitting → finished.
 *
 * Server-authoritative (AC 8): the state holds only fields the server sent, copied
 * explicitly — it never computes a hit, a distance or a score.
 */
export interface SessionView {
  sessionId: number
  questionText: string
  targetCount: number
  guessesRemaining: number
  bullseyeRadiusKm: number
  guesses: PlayedGuess[]
}

type Phase =
  | { phase: 'loading' }
  | { phase: 'noPuzzle' }
  | { phase: 'error' }
  | { phase: 'playing'; session: SessionView; guessFailed: boolean }
  | { phase: 'submitting'; session: SessionView; guessFailed: boolean; pendingTap: Tap }
  | { phase: 'finished'; session: SessionView; result?: Result; resultFailed: boolean }

/** needsReload: the view may be out of date; the hook reloads via POST /api/sessions (AC 10). */
export type PlayState = Phase & { needsReload: boolean }

export type PlayEvent =
  | { type: 'loaded'; session: Session }
  | { type: 'noPuzzle' }
  | { type: 'loadFailed' }
  | { type: 'retry' }
  | { type: 'tap'; tap: Tap }
  | { type: 'guessAnswered'; answer: GuessAnswer }
  | { type: 'guessFailed' }
  | { type: 'stale' }
  | { type: 'resultLoaded'; result: Result }
  | { type: 'resultFailed' }

export const initialState: PlayState = { phase: 'loading', needsReload: false }

export function found(session: SessionView): number {
  return session.guesses.filter((g) => g.result === 'HIT').length
}

export function playReducer(state: PlayState, event: PlayEvent): PlayState {
  switch (event.type) {
    case 'loaded':
      return loaded(state, event.session)
    case 'noPuzzle':
      return { phase: 'noPuzzle', needsReload: false }
    case 'loadFailed':
      // A failed background reload (focus, stale) keeps the game on screen.
      return 'session' in state ? { ...state, needsReload: false } : { phase: 'error', needsReload: false }
    case 'retry':
      return state.phase === 'error' ? { phase: 'loading', needsReload: false } : state
    case 'tap':
      if (state.phase !== 'playing' || state.needsReload) return state
      return { phase: 'submitting', session: state.session, guessFailed: false, pendingTap: event.tap, needsReload: false }
    case 'guessAnswered':
      return answered(state, event.answer)
    case 'guessFailed':
      if (state.phase !== 'submitting') return state
      return { phase: 'playing', session: state.session, guessFailed: true, needsReload: false }
    case 'stale':
      if (state.phase !== 'submitting') return { ...state, needsReload: true }
      return { phase: 'playing', session: state.session, guessFailed: false, needsReload: true }
    case 'resultLoaded':
      return state.phase === 'finished' ? { ...state, result: event.result, resultFailed: false } : state
    case 'resultFailed':
      return state.phase === 'finished' ? { ...state, resultFailed: true } : state
  }
}

function loaded(state: PlayState, session: Session): PlayState {
  const view: SessionView = {
    sessionId: session.sessionId,
    questionText: session.questionText,
    targetCount: session.targetCount,
    guessesRemaining: session.guessesRemaining,
    bullseyeRadiusKm: session.bullseyeRadiusKm,
    guesses: session.guesses.map(copyGuess),
  }
  if (!session.completed) return { phase: 'playing', session: view, guessFailed: false, needsReload: false }
  // A reload of an already finished round keeps the result fetched before.
  const keep = state.phase === 'finished' && state.session.sessionId === session.sessionId
  return {
    phase: 'finished',
    session: view,
    result: keep ? state.result : undefined,
    resultFailed: keep ? state.resultFailed : false,
    needsReload: false,
  }
}

function answered(state: PlayState, answer: GuessAnswer): PlayState {
  if (state.phase !== 'submitting') return state
  const { session, pendingTap } = state
  if (answer.seq !== session.guesses.length + 1) {
    // Another tab guessed in between: draw nothing, reload (AC 10).
    return { phase: 'playing', session, guessFailed: false, needsReload: true }
  }
  const next: SessionView = {
    ...session,
    guessesRemaining: answer.guessesRemaining,
    guesses: [...session.guesses, copyGuess({ ...answer, lat: pendingTap.lat, lng: pendingTap.lng })],
  }
  return answer.completed
    ? { phase: 'finished', session: next, resultFailed: false, needsReload: false }
    : { phase: 'playing', session: next, guessFailed: false, needsReload: false }
}

function copyGuess(g: PlayedGuess): PlayedGuess {
  return g.result === 'HIT'
    ? { seq: g.seq, lat: g.lat, lng: g.lng, result: 'HIT', targetName: g.targetName, rank: g.rank }
    : { seq: g.seq, lat: g.lat, lng: g.lng, result: 'MISS', distanceKm: g.distanceKm }
}
