'use client'

import { GamePanel } from './GamePanel'
import { LazyGlobe } from './LazyGlobe'
import { RevealPanel } from './RevealPanel'
import { usePlaySession } from './usePlaySession'

/** Today's puzzle: panel on top, globe below (spec 004); the result list under the globe once the round's result is in (005). */
export function Game() {
  const { state, tap, retry, retryResult } = usePlaySession()
  const session = 'session' in state ? state.session : null

  return (
    <div className="flex w-full flex-col items-center gap-4">
      <GamePanel state={state} onRetry={retry} onRetryResult={retryResult} />
      {session && (
        <LazyGlobe
          guesses={session.guesses}
          bullseyeRadiusKm={session.bullseyeRadiusKm}
          targetCount={session.targetCount}
          pendingTap={state.phase === 'submitting' ? state.pendingTap : undefined}
          interactive={state.phase === 'playing' && !state.needsReload}
          onTap={(where) => void tap(where)}
          reveal={state.phase === 'finished' ? state.result : undefined}
        />
      )}
      {state.phase === 'finished' && state.result && <RevealPanel result={state.result} />}
    </div>
  )
}
