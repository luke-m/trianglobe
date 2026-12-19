import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { Game } from './Game'
import type { GlobeProps } from './globeProps'

// WebGL can't run in jsdom: the globe is replaced by a stub that taps a fixed point
// and lists what it was asked to draw.
vi.mock('./LazyGlobe', () => ({
  LazyGlobe: ({ guesses, bullseyeRadiusKm, onTap, interactive, reveal }: GlobeProps) => (
    <div>
      <button disabled={!interactive} onClick={() => onTap({ lat: 48.85, lng: 2.35 })}>tap globe</button>
      <ul aria-label="markers">
        {guesses.map((g) => (
          <li key={g.seq}>{g.result} {g.targetName ?? g.hint?.level} r{bullseyeRadiusKm}</li>
        ))}
      </ul>
      <p>{reveal ? `globe reveal: ${reveal.targets.map((t) => t.name).join(', ')}` : 'globe: no reveal'}</p>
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
const result = (overrides = {}) => ({
  sessionId: 7, questionText: 'Largest French-speaking cities?',
  targets: [
    { name: 'Kinshasa', rank: 1, lat: -4.32, lng: 15.31, found: false, rightCountry: false },
    { name: 'Paris', rank: 2, lat: 48.86, lng: 2.35, found: true, foundByGuess: 1, rightCountry: false },
  ],
  guesses: [],
  score: { targetsFound: 1, targetsInRightCountry: 0, unusedGuesses: 0, pointsForTargets: 100, pointsForRightCountry: 0, pointsForUnusedGuesses: 0, total: 100 },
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
      { seq: 2, lat: 0, lng: 0, result: 'MISS', hint: { level: 'NONE' } },
    ],
  })))

  render(<Game />)

  expect(await screen.findByText(/HIT Paris r50/)).toBeInTheDocument()
  expect(screen.getByText(/MISS NONE r50/)).toBeInTheDocument()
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
    { result: 'MISS', seq: 2, hint: { level: 'REGION', areaName: 'Western Africa', countryCodes: ['466'] },
      guessesRemaining: 0, completed: true },
  ]
  fetchMock.mockImplementation((url: string) => {
    if (url.endsWith('/guesses')) return json(200, answers.shift())
    if (url.endsWith('/result')) return json(200, result())
    return json(201, session({ guessesRemaining: 2 }))
  })
  render(<Game />)
  const globe = await screen.findByRole('button', { name: 'tap globe' })

  await userEvent.click(globe)
  expect(await screen.findByText(/Paris — place 2 of 5/)).toBeInTheDocument()
  expect(screen.getByText(/1 of 5 found/i)).toBeInTheDocument()

  await userEvent.click(globe)
  expect(await screen.findByText(/MISS REGION/)).toBeInTheDocument()
  expect(screen.getByText(/last guess: Western Africa is right/i)).toBeInTheDocument()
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
    { result: 'MISS', seq: 1, hint: { level: 'NONE' }, guessesRemaining: 7, completed: false }), { status: 200 })))
})

test('a 409 on a guess reloads the session and redraws (AC 10)', async () => {
  const otherTab = { seq: 1, lat: 1, lng: 1, result: 'MISS', hint: { level: 'NONE' } }
  let starts = 0
  fetchMock.mockImplementation((url: string) => {
    if (url.endsWith('/guesses')) return json(409)
    starts++
    return json(200, starts === 1 ? session() : session({ guessesRemaining: 7, guesses: [otherTab] }))
  })
  render(<Game />)

  await userEvent.click(await screen.findByRole('button', { name: 'tap globe' }))

  expect(await screen.findByText(/MISS NONE/)).toBeInTheDocument()
  expect(screen.getByText(/7 guesses left/i)).toBeInTheDocument()
})

test('the tab becoming visible again reloads the session (AC 10a)', async () => {
  fetchMock.mockImplementation(() => json(200, session()))
  render(<Game />)
  await screen.findByText('Largest French-speaking cities?')
  fetchMock.mockImplementation(() => json(200, session({
    guessesRemaining: 7, guesses: [{ seq: 1, lat: 1, lng: 1, result: 'MISS', hint: { level: 'NONE' } }],
  })))

  act(() => document.dispatchEvent(new Event('visibilitychange')))

  expect(await screen.findByText(/MISS NONE/)).toBeInTheDocument()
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
    ? json(200, result())
    : json(200, session({ completed: true, guessesRemaining: 3, guesses: [] })))

  render(<Game />)

  expect(await screen.findByText(/round is over/i)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'tap globe' })).toBeDisabled()
  await waitFor(() => expect(callsTo('/result')).toHaveLength(1))
})

describe('end reveal (spec 005)', () => {
  test('during the round nothing is revealed and no unconfirmed city appears (AC 4)', async () => {
    fetchMock.mockImplementation(() => json(200, session({
      guessesRemaining: 7, guesses: [{ seq: 1, lat: 48.85, lng: 2.35, result: 'HIT', targetName: 'Paris', rank: 2 }],
    })))

    render(<Game />)

    expect(await screen.findByText('globe: no reveal')).toBeInTheDocument()
    expect(screen.queryByText(/Kinshasa/)).not.toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /show result/i })).not.toBeInTheDocument()
    expect(callsTo('/result')).toHaveLength(0)
  })

  test('once the round ends, the globe and the panel show every city and the score (AC 1, 6, 7)', async () => {
    fetchMock.mockImplementation((url: string) => {
      if (url.endsWith('/guesses')) {
        return json(200, { result: 'MISS', seq: 1, hint: { level: 'NONE' }, guessesRemaining: 0, completed: true })
      }
      if (url.endsWith('/result')) return json(200, result())
      return json(201, session({ guessesRemaining: 1 }))
    })
    render(<Game />)
    expect(await screen.findByText('globe: no reveal')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'tap globe' }))

    expect(await screen.findByText('globe reveal: Kinshasa, Paris')).toBeInTheDocument()
    const dialog = screen.getByRole('dialog', { name: /result/i })
    const cities = within(dialog).getByRole('list', { name: /cities/i })
    expect(cities).toHaveTextContent(/Kinshasa — not found/)
    expect(cities).toHaveTextContent(/Paris — found with guess 1/)
    expect(within(dialog).getByText('Total 100')).toBeInTheDocument()
  })

  test('a failed result fetch keeps the round as it was; retry shows the reveal (AC 5)', async () => {
    let resultCalls = 0
    fetchMock.mockImplementation((url: string) => {
      if (url.endsWith('/result')) return ++resultCalls === 1 ? json(503) : json(200, result())
      return json(200, session({ completed: true, guessesRemaining: 0 }))
    })
    render(<Game />)

    await userEvent.click(await screen.findByRole('button', { name: /load result/i }))

    expect(await screen.findByText('globe reveal: Kinshasa, Paris')).toBeInTheDocument()
    expect(screen.getByText('Total 100')).toBeInTheDocument()
  })

  test('a reload after the round shows the reveal again (AC 8)', async () => {
    fetchMock.mockImplementation((url: string) =>
      url.endsWith('/result') ? json(200, result()) : json(200, session({ completed: true, guessesRemaining: 0 })))

    render(<Game />)

    expect(await screen.findByText('globe reveal: Kinshasa, Paris')).toBeInTheDocument()
    expect(screen.getByRole('dialog', { name: /result/i })).toBeInTheDocument()
  })

  test('the result dialog closes and reopens; the reveal stays on the globe (AC 5a)', async () => {
    fetchMock.mockImplementation((url: string) =>
      url.endsWith('/result') ? json(200, result()) : json(200, session({ completed: true, guessesRemaining: 0 })))
    render(<Game />)
    await screen.findByRole('dialog', { name: /result/i })
    // stays in place while the dialog is open, so the line above the globe never jumps
    expect(screen.getByRole('button', { name: /show result/i })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /close/i }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('globe reveal: Kinshasa, Paris')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /show result/i }))
    expect(screen.getByRole('dialog', { name: /result/i })).toHaveTextContent('Total 100')

    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
