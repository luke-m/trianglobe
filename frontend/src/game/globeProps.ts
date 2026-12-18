import type { PlayedGuess, Tap } from './types'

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
}

/** "Paris — place 2 of 5" (spec 004 AC 6): on the globe and in the found list. */
export function hitLabel(guess: PlayedGuess, targetCount: number): string {
  return `${guess.targetName} — place ${guess.rank} of ${targetCount}`
}
