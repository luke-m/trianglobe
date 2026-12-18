'use client'

import { forgetDeviceId } from './deviceId'

/**
 * Testing aid for the dev server only (spec 004 AC 14a): start today's puzzle again as
 * a new player. Next.js replaces process.env.NODE_ENV at build time, so the production
 * build drops this component's content entirely. Nothing is deleted on the server.
 */
export function NewPlayerLink() {
  if (process.env.NODE_ENV !== 'development') return null
  return (
    <button
      onClick={() => {
        forgetDeviceId()
        location.reload()
      }}
      className="text-xs text-slate-500 underline hover:text-slate-300"
    >
      New player (dev only)
    </button>
  )
}
