import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { Game } from './Game'
import type { GlobeProps } from './globeProps'

// WebGL can't run in jsdom: the globe is replaced by a stub that taps a fixed point
// and lists what it was asked to draw.
vi.mock('./LazyGlobe', () => ({
  LazyGlobe: ({ guesses, bullseyeRadiusKm, onTap, interactive }: GlobeProps) => (
    <div>
      <button disabled={!interactive} onClick={() => onTap({ lat: 48.85, lng: 2.35 })}>tap globe</button>
      <ul aria-label="markers">
        {guesses.map((g) => (
          <li key={g.seq}>{g.result} {g.targetName ?? g.distanceKm} r{bullseyeRadiusKm}</li>
        ))}
      </ul>
    </div>
  ),
}))

const fetchMock = vi.fn()
beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  localStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

function json(status: number, body: unknown = {}) {
  return Promise.resolve(new Response(JSON.stringify(body), { status }))
}
const session = (overrides = {}) => ({
  sessionId: 7, questionText: 'Largest French-speaking cities?', guessBudget: 8,
  guessesRemaining: 8, targetCount: 5, bullseyeRadiusKm: 50, completed: false, guesses: [],
  ...overrides,
})
const callsTo = (fragment: string) => fetchMock.mock.calls.filter(([url]) => String(url).includes(fragment))

test('shows today\'s question, the targets and the guesses left (AC 2)', async () => {
  fetchMock.mockImplementation(() => json(201, session()))

  render(<Game />)

  expect(await screen.findByText('Largest French-speaking cities?')).toBeInTheDocument()
  expect(screen.getByText(/0 of 5 found/i)).toBeInTheDocument()
  expect(screen.getByText(/8 guesses left/i)).toBeInTheDocument()
})

test('a resumed session redraws its guesses (AC 3)', async () => {
  fetchMock.mockImplementation(() => json(200, session({
    guessesRemaining: 6,
    guesses: [
      { seq: 1, lat: 48.85, lng: 2.35, result: 'HIT', targetName: 'Paris', rank: 2 },
      { seq: 2, lat: 0, lng: 0, result: 'MISS', distanceKm: 900 },
    ],
  })))

  render(<Game />)

  expect(await screen.findByText(/HIT Paris r50/)).toBeInTheDocument()
  expect(screen.getByText(/MISS 900 r50/)).toBeInTheDocument()
  expect(screen.getByText(/1 of 5 found/i)).toBeInTheDocument()
  expect(screen.getByText(/6 guesses left/i)).toBeInTheDocument()
})

test('no puzzle today is said in plain words, without a globe (AC 4)', async () => {
  fetchMock.mockImplementation(() => json(404))

  render(<Game />)

  expect(await screen.findByText(/no puzzle today/i)).toBeInTheDocument()
  expect(screen.queryByText('tap globe')).not.toBeInTheDocument()
})

test('server down shows an error; retry loads the session (AC 5)', async () => {
  fetchMock.mockImplementationOnce(() => Promise.reject(new TypeError('Failed to fetch')))
  fetchMock.mockImplementation(() => json(201, session()))

  render(<Game />)
  await userEvent.click(await screen.findByRole('button', { name: /try again/i }))

  expect(await screen.findByText('Largest French-speaking cities?')).toBeInTheDocument()
  expect(screen.queryByText(/can't reach/i)).not.toBeInTheDocument()
})

test('hit, miss, finish: labels, counters, and the result is fetched (AC 6, 7, 12)', async () => {
  const answers = [
    { result: 'HIT', seq: 1, targetName: 'Paris', rank: 2, points: 100, guessesRemaining: 1, completed: false },
    { result: 'MISS', seq: 2, distanceKm: 1234, guessesRemaining: 0, completed: true },
  ]
  fetchMock.mockImplementation((url: string) => {
    if (url.endsWith('/guesses')) return json(200, answers.shift())
    if (url.endsWith('/result')) return json(200, { sessionId: 7, questionText: 'Q', targets: [], guesses: [], score: { total: 100 } })
    return json(201, session({ guessesRemaining: 2 }))
  })
  render(<Game />)
  const globe = await screen.findByRole('button', { name: 'tap globe' })

  await userEvent.click(globe)
  expect(await screen.findByText(/Paris — place 2 of 5/)).toBeInTheDocument()
  expect(screen.getByText(/1 of 5 found/i)).toBeInTheDocument()

  await userEvent.click(globe)
  expect(await screen.findByText(/MISS 1234/)).toBeInTheDocument()
  expect(screen.getByText(/last guess: 1,234 km/i)).toBeInTheDocument()
  expect(await screen.findByText(/out of guesses/i)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'tap globe' })).toBeDisabled()
  await waitFor(() => expect(callsTo('/result')).toHaveLength(1))
})

test('a second tap while a guess is in flight sends nothing (AC 9)', async () => {
  let answer: (r: Response) => void = () => {}
  fetchMock.mockImplementation((url: string) =>
    url.endsWith('/guesses') ? new Promise<Response>((resolve) => (answer = resolve)) : json(201, session()))
  render(<Game />)
  const globe = await screen.findByRole('button', { name: 'tap globe' })

  await userEvent.click(globe)
  expect(await screen.findByText(/checking/i)).toBeInTheDocument()
  await userEvent.click(globe).catch(() => {})

  expect(callsTo('/guesses')).toHaveLength(1)
  await act(async () => answer(new Response(JSON.stringify(
    { result: 'MISS', seq: 1, distanceKm: 10, guessesRemaining: 7, completed: false }), { status: 200 })))
})

test('a 409 on a guess reloads the session and redraws (AC 10)', async () => {
  const otherTab = { seq: 1, lat: 1, lng: 1, result: 'MISS', distanceKm: 77 }
  let starts = 0
  fetchMock.mockImplementation((url: string) => {
    if (url.endsWith('/guesses')) return json(409)
    starts++
    return json(200, starts === 1 ? session() : session({ guessesRemaining: 7, guesses: [otherTab] }))
  })
  render(<Game />)

  await userEvent.click(await screen.findByRole('button', { name: 'tap globe' }))

  expect(await screen.findByText(/MISS 77/)).toBeInTheDocument()
  expect(screen.getByText(/7 guesses left/i)).toBeInTheDocument()
})

test('the tab becoming visible again reloads the session (AC 10a)', async () => {
  fetchMock.mockImplementation(() => json(200, session()))
  render(<Game />)
  await screen.findByText('Largest French-speaking cities?')
  fetchMock.mockImplementation(() => json(200, session({
    guessesRemaining: 7, guesses: [{ seq: 1, lat: 1, lng: 1, result: 'MISS', distanceKm: 55 }],
  })))

  act(() => document.dispatchEvent(new Event('visibilitychange')))

  expect(await screen.findByText(/MISS 55/)).toBeInTheDocument()
})

test('a failed guess shows an error, draws nothing and allows another tap (AC 11)', async () => {
  fetchMock.mockImplementation((url: string) =>
    url.endsWith('/guesses') ? json(503) : json(201, session()))
  render(<Game />)

  await userEvent.click(await screen.findByRole('button', { name: 'tap globe' }))

  expect(await screen.findByText(/didn't go through/i)).toBeInTheDocument()
  expect(screen.getByText(/8 guesses left/i)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'tap globe' })).toBeEnabled()
})

test('a session that was already finished fetches its result and accepts no taps (AC 12)', async () => {
  fetchMock.mockImplementation((url: string) => url.endsWith('/result')
    ? json(200, { sessionId: 7, questionText: 'Q', targets: [], guesses: [], score: { total: 575 } })
    : json(200, session({ completed: true, guessesRemaining: 3, guesses: [] })))

  render(<Game />)

  expect(await screen.findByText(/round is over/i)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'tap globe' })).toBeDisabled()
  await waitFor(() => expect(callsTo('/result')).toHaveLength(1))
})
