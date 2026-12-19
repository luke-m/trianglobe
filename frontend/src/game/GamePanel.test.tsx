import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import { GamePanel } from './GamePanel'
import type { PlayState } from './playReducer'
import type { PlayedGuess } from './types'

const playing = (guesses: PlayedGuess[]): PlayState => ({
  phase: 'playing',
  guessFailed: false,
  needsReload: false,
  session: {
    sessionId: 1, questionText: 'Largest French-speaking cities?',
    guessesRemaining: 8 - guesses.length, targetCount: 5, bullseyeRadiusKm: 50, guesses,
  },
})

const miss = (hint: PlayedGuess['hint']): PlayedGuess => ({ seq: 1, lat: 12.6, lng: -8, result: 'MISS', hint })
const noop = () => {}

test('the last miss names the area that is right (spec 006 AC 13)', () => {
  render(<GamePanel state={playing([miss({ level: 'REGION', areaName: 'Western Africa', countryCodes: ['466'] })])}
    onRetry={noop} onRetryResult={noop} />)

  expect(screen.getByText(/Last guess: Western Africa is right/)).toBeInTheDocument()
  expect(screen.queryByText(/km/)).not.toBeInTheDocument()
})

test('a cold miss says so', () => {
  render(<GamePanel state={playing([miss({ level: 'NONE' })])} onRetry={noop} onRetryResult={noop} />)

  expect(screen.getByText(/Last guess: cold/)).toBeInTheDocument()
})

test('text outside the globe keeps its accents', () => {
  render(<GamePanel state={playing([miss({ level: 'COUNTRY', areaName: "Côte d'Ivoire", countryCodes: ['384'] })])}
    onRetry={noop} onRetryResult={noop} />)

  expect(screen.getByText(/Last guess: Côte d'Ivoire is right/)).toBeInTheDocument()
})
