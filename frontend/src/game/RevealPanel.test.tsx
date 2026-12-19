import { render, screen, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import { RevealPanel } from './RevealPanel'
import type { Result } from './types'

const result = (overrides: Partial<Result['score']> = {}): Result => ({
  sessionId: 7,
  questionText: 'Largest French-speaking cities?',
  targets: [
    { name: 'Paris', rank: 2, lat: 48.86, lng: 2.35, found: true, foundByGuess: 3, rightCountry: false },
    { name: 'Kinshasa', rank: 1, lat: -4.32, lng: 15.31, found: false, rightCountry: false },
    { name: 'Abidjan', rank: 3, lat: 5.36, lng: -4.01, found: true, foundByGuess: 1, rightCountry: false },
  ],
  guesses: [],
  score: {
    targetsFound: 2, targetsInRightCountry: 0, unusedGuesses: 3,
    pointsForTargets: 200, pointsForRightCountry: 0, pointsForUnusedGuesses: 75, total: 275, ...overrides,
  },
})

test('lists every target in rank order with found or not (AC 6)', () => {
  render(<RevealPanel result={result()} />)

  const rows = within(screen.getByRole('list', { name: /cities/i })).getAllByRole('listitem')
  expect(rows.map((r) => r.textContent)).toEqual([
    expect.stringMatching(/1.*Kinshasa.*not found/),
    expect.stringMatching(/2.*Paris.*found with guess 3/),
    expect.stringMatching(/3.*Abidjan.*found with guess 1/),
  ])
})

test('shows the score breakdown exactly as the server sent it (AC 7)', () => {
  render(<RevealPanel result={result()} />)

  expect(screen.getByText('2 cities found — 200 points')).toBeInTheDocument()
  expect(screen.getByText('3 unused guesses — 75 points')).toBeInTheDocument()
  expect(screen.getByText('Total 275')).toBeInTheDocument()
  expect(screen.queryByText(/575/)).not.toBeInTheDocument()
})

test('uses the singular for one city, one guess and one point', () => {
  render(<RevealPanel result={result({ targetsFound: 1, pointsForTargets: 1, unusedGuesses: 1, pointsForUnusedGuesses: 25 })} />)

  expect(screen.getByText('1 city found — 1 point')).toBeInTheDocument()
  expect(screen.getByText('1 unused guess — 25 points')).toBeInTheDocument()
})

test('an unfound target whose country was tapped says so, and the score shows its points (spec 006 AC 19)', () => {
  const base = result({ targetsInRightCountry: 1, pointsForRightCountry: 25, total: 300 })
  const withRightCountry: Result = {
    ...base,
    targets: base.targets.map((t) => (t.name === 'Kinshasa' ? { ...t, rightCountry: true } : t)),
  }
  render(<RevealPanel result={withRightCountry} />)

  const rows = within(screen.getByRole('list', { name: /cities/i })).getAllByRole('listitem')
  expect(rows[0].textContent).toMatch(/Kinshasa.*not found, right country/)
  expect(screen.getByText('1 city in the right country — 25 points')).toBeInTheDocument()
  expect(screen.getByText('Total 300')).toBeInTheDocument()
})
