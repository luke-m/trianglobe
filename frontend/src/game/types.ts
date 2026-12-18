/**
 * Mirrors of the backend's JSON responses (game package). Server-authoritative: these
 * hold only what the server sends; a target appears only once it is found or the
 * session is finished (spec 002 AC 3, 13).
 */
export type Outcome = 'HIT' | 'MISS'

/** StartSessionResponse */
export interface Session {
  sessionId: number
  questionText: string
  guessBudget: number
  guessesRemaining: number
  targetCount: number
  bullseyeRadiusKm: number
  completed: boolean
  guesses: PlayedGuess[]
}

/** PlayedGuessResponse: HIT carries targetName + rank, MISS carries distanceKm. */
export interface PlayedGuess {
  seq: number
  lat: number
  lng: number
  result: Outcome
  targetName?: string
  rank?: number
  distanceKm?: number
}

/** GuessResponse */
export interface GuessAnswer {
  result: Outcome
  seq: number
  targetName?: string
  rank?: number
  points?: number
  distanceKm?: number
  guessesRemaining: number
  completed: boolean
}

/** ResultResponse */
export interface Result {
  sessionId: number
  questionText: string
  targets: {
    name: string
    rank: number
    lat: number
    lng: number
    found: boolean
    foundByGuess?: number
  }[]
  guesses: PlayedGuess[]
  score: {
    targetsFound: number
    unusedGuesses: number
    pointsForTargets: number
    pointsForUnusedGuesses: number
    total: number
  }
}

export interface Tap {
  lat: number
  lng: number
}
