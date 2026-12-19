import { useEffect } from 'react'
import { RevealPanel } from './RevealPanel'
import type { Result } from './types'

/**
 * The round's result over the globe (spec 005 AC 5a): opens with the result, closes with
 * the button or Escape, reopened from the panel. A plain overlay, not the native
 * <dialog>: jsdom has no showModal(), so tests could not open that one.
 */
export function ResultDialog({ result, onClose }: { result: Result; onClose: () => void }) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose() }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-slate-950/60 p-4" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="result-title"
        className="relative w-full max-w-sm rounded-xl border border-slate-700 bg-slate-900 px-6 py-5 shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 id="result-title" className="text-center text-lg font-semibold text-slate-100">Today&apos;s result</h2>
        <button
          onClick={onClose}
          aria-label="Close"
          className="absolute top-3 right-3 rounded px-2 text-xl leading-none text-slate-400 hover:bg-slate-800 hover:text-slate-100"
          autoFocus
        >
          ×
        </button>
        <RevealPanel result={result} />
      </div>
    </div>
  )
}
