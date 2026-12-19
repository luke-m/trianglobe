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

/** How close a miss came, from most to least specific (spec 006). */
export type HintLevel = 'COUNTRY' | 'REGION' | 'CONTINENT' | 'NONE'

/**
 * HintResponse (spec 006 AC 12): the area a miss shares with an unfound target, and the
 * countries (ISO numeric codes) that make it up. A cold hint carries only its level.
 */
export interface Hint {
  level: HintLevel
  areaName?: string
  countryCodes?: string[]
}

/** PlayedGuessResponse: HIT carries targetName + rank, MISS carries a hint. */
export interface PlayedGuess {
  seq: number
  lat: number
  lng: number
  result: Outcome
  targetName?: string
  rank?: number
  hint?: Hint
}

/** GuessResponse */
export interface GuessAnswer {
  result: Outcome
  seq: number
  targetName?: string
  rank?: number
  points?: number
  hint?: Hint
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
    /** Not found, but a miss landed in its country (spec 006 AC 19). */
    rightCountry: boolean
  }[]
  guesses: PlayedGuess[]
  score: {
    targetsFound: number
    targetsInRightCountry: number
    unusedGuesses: number
    pointsForTargets: number
    pointsForRightCountry: number
    pointsForUnusedGuesses: number
    total: number
  }
}

export interface Tap {
  lat: number
  lng: number
}
