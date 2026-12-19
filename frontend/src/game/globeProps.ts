import type { Hint, PlayedGuess, Result, Tap } from './types'

/** What the globe draws and reports. Shared by the real globe and the test stub. */
export interface GlobeProps {
  guesses: PlayedGuess[]
  bullseyeRadiusKm: number
  targetCount: number
  /** The tap whose answer is still in flight (AC 9). */
  pendingTap?: Tap
  /** False while a guess is in flight, a reload is due, or the round is over. */
  interactive: boolean
  onTap: (tap: Tap) => void
  /**
   * The finished round's result (spec 005). When set, the globe draws the end reveal
   * instead of the play view. Only ever set from the result of a finished session.
   */
  reveal?: Result
}

/** "Paris — place 2 of 5" (spec 004 AC 6): on the globe and in the found list. */
export function hitLabel(guess: PlayedGuess, targetCount: number): string {
  return `${guess.targetName} — place ${guess.rank} of ${targetCount}`
}

/** "Western Africa is right." / "cold." (spec 006 AC 13): what a miss's hint says. */
export function hintText(hint: Hint | undefined): string {
  if (!hint || hint.level === 'NONE' || !hint.areaName) return 'cold — no city left anywhere near.'
  return `${hint.areaName} is right.`
}
