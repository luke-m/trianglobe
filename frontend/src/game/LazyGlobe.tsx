'use client'

import dynamic from 'next/dynamic'

/**
 * The globe needs WebGL and window, which do not exist when the static export is
 * built (ADR-004). It is loaded in the browser only, in its own chunk with three.js.
 */
export const LazyGlobe = dynamic(() => import('./Globe').then((m) => m.Globe), {
  ssr: false,
  loading: () => <p className="py-24 text-center text-slate-400">Loading globe…</p>,
})
