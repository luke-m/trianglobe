import { hintText, hitLabel } from './globeProps'
import { COLOR } from './globeScene'
import { found, type PlayState } from './playReducer'

interface Props {
  state: PlayState
  onRetry: () => void
  onRetryResult: () => void
  /** Set once the result is in: (re)opens the result dialog. Always shown then, so the line never jumps (spec 005 AC 5a). */
  onShowResult?: () => void
}

/** Question, progress and every status message of the play flow (spec 004). */
export function GamePanel({ state, onRetry, onRetryResult, onShowResult }: Props) {
  if (state.phase === 'loading') return <Message>Loading today&apos;s puzzle…</Message>
  if (state.phase === 'noPuzzle') {
    return <Message>There is no puzzle today. Come back tomorrow!</Message>
  }
  if (state.phase === 'error') {
    return (
      <Message>
        <span className="text-red-300">We can&apos;t reach the server right now.</span>{' '}
        <button onClick={onRetry} className="ml-2 rounded bg-slate-700 px-3 py-1 text-slate-100 hover:bg-slate-600">
          Try again
        </button>
      </Message>
    )
  }

  const { session } = state
  const foundCount = found(session)
  const left = session.guessesRemaining
  const last = session.guesses.at(-1)
  return (
    <section className="flex w-full max-w-2xl flex-col items-center gap-2 px-4 text-center">
      <h2 className="text-xl font-semibold text-slate-100 sm:text-2xl">{session.questionText}</h2>
      <p className="text-slate-300">
        <span>{foundCount} of {session.targetCount} found</span>
        <span className="mx-2 text-slate-500">·</span>
        <span>{left} {left === 1 ? 'guess' : 'guesses'} left</span>
      </p>
      {foundCount > 0 && (
        <ul aria-label="Found cities" className="flex flex-wrap justify-center gap-2 text-sm">
          {session.guesses
            .filter((g) => g.result === 'HIT')
            .map((g) => (
              <li key={g.seq} className="rounded-full bg-green-900/60 px-3 py-0.5 text-green-200">
                {hitLabel(g, session.targetCount)}
              </li>
            ))}
        </ul>
      )}
      {last?.result === 'MISS' && (
        <p className="text-sm" style={{ color: COLOR.hint[last.hint?.level ?? 'NONE'] }}>
          Last guess: {hintText(last.hint)}
        </p>
      )}
      <p aria-live="polite" className="min-h-6 text-sm">
        {state.phase === 'submitting' && <span className="text-slate-400">Checking your guess…</span>}
        {state.phase === 'playing' && state.guessFailed && (
          <span className="text-red-300">Your guess didn&apos;t go through. Tap again.</span>
        )}
        {state.phase === 'playing' && !state.guessFailed && session.guesses.length === 0 && (
          <span className="text-slate-400">Tap the globe to guess.</span>
        )}
        {state.phase === 'finished' && (
          <span className="text-slate-100">
            The round is over — {foundCount === session.targetCount
              ? `all ${session.targetCount} found!`
              : left === 0 ? `out of guesses. You found ${foundCount} of ${session.targetCount}.` : 'thanks for playing.'}
            {onShowResult && (
              <button onClick={onShowResult} className="ml-2 rounded bg-slate-700 px-2 py-0.5 hover:bg-slate-600">
                Show result
              </button>
            )}
            {state.resultFailed && (
              <button onClick={onRetryResult} className="ml-2 rounded bg-slate-700 px-2 py-0.5 hover:bg-slate-600">
                Load result
              </button>
            )}
          </span>
        )}
      </p>
    </section>
  )
}

function Message({ children }: { children: React.ReactNode }) {
  return <p className="px-4 py-24 text-center text-slate-300">{children}</p>
}
