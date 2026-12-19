'use client'

import { useCallback, useState } from 'react'
import { GamePanel } from './GamePanel'
import { LazyGlobe } from './LazyGlobe'
import { ResultDialog } from './ResultDialog'
import { usePlaySession } from './usePlaySession'

/**
 * Today's puzzle: panel on top, the globe in all the height that is left (spec 004,
 * 005 AC 8a); once the round's result is in, the reveal on the globe and the result
 * dialog over it (005 AC 5a).
 */
export function Game() {
  const { state, tap, retry, retryResult } = usePlaySession()
  const session = 'session' in state ? state.session : null
  const result = state.phase === 'finished' ? state.result : undefined
  // UI state, not game state: whether the player has closed the result dialog.
  const [resultClosed, setResultClosed] = useState(false)
  const closeResult = useCallback(() => setResultClosed(true), [])

  return (
    <div className="flex min-h-0 w-full flex-1 flex-col items-center gap-4">
      <GamePanel
        state={state}
        onRetry={retry}
        onRetryResult={retryResult}
        onShowResult={result && resultClosed ? () => setResultClosed(false) : undefined}
      />
      {session && (
        <div className="min-h-0 w-full flex-1">
          <LazyGlobe
            guesses={session.guesses}
            bullseyeRadiusKm={session.bullseyeRadiusKm}
            targetCount={session.targetCount}
            pendingTap={state.phase === 'submitting' ? state.pendingTap : undefined}
            interactive={state.phase === 'playing' && !state.needsReload}
            onTap={(where) => void tap(where)}
            reveal={result}
          />
        </div>
      )}
      {result && !resultClosed && <ResultDialog result={result} onClose={closeResult} />}
    </div>
  )
}
