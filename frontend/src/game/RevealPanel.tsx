import type { Result } from './types'

/**
 * The end reveal below the globe (spec 005 AC 6, 7): every city in rank order, found or
 * not (and whether its country was tapped, spec 006), and the score breakdown exactly as the
 * server sent it. Computes no points.
 */
export function RevealPanel({ result }: { result: Result }) {
  const targets = [...result.targets].sort((a, b) => a.rank - b.rank)
  const { score } = result
  return (
    <div className="flex w-full flex-col items-center gap-3 pt-2">
      <ol aria-label="Today's cities" className="flex flex-col gap-1 text-sm">
        {targets.map((t) => (
          <li key={t.rank} className={t.found ? 'text-green-200' : 'text-red-300'}>
            <span className="text-slate-400">{t.rank}.</span> {t.name}
            <span className="text-slate-400"> — {t.found
              ? `found with guess ${t.foundByGuess}`
              : t.rightCountry ? 'not found, right country' : 'not found'}</span>
          </li>
        ))}
      </ol>
      <div aria-label="Score" className="flex flex-col items-center text-sm text-slate-300">
        <span>{plural(score.targetsFound, 'city', 'cities')} found — {plural(score.pointsForTargets, 'point', 'points')}</span>
        <span>{plural(score.targetsInRightCountry, 'city', 'cities')} in the right country — {plural(score.pointsForRightCountry, 'point', 'points')}</span>
        <span>{plural(score.unusedGuesses, 'unused guess', 'unused guesses')} — {plural(score.pointsForUnusedGuesses, 'point', 'points')}</span>
        <span className="mt-1 text-lg font-semibold text-slate-100">Total {score.total}</span>
      </div>
    </div>
  )
}

function plural(n: number, one: string, many: string): string {
  return `${n} ${n === 1 ? one : many}`
}
