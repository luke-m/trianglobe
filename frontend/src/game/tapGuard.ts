/**
 * Decides which pointer gestures on the globe count as a tap, i.e. a guess (spec 004
 * AC 13, issue #13). globe.gl's own click handling let a pinch or drag on phones through
 * and, with the render loop paused (#12), sometimes dropped a real mouse click, so the
 * globe asks this guard instead. Pure: the caller feeds it pointer samples with their
 * time stamps, which keeps it testable without a browser or WebGL.
 */

export type PointerKind = 'mouse' | 'pen' | 'touch'

export interface PointerSample {
  pointerId: number
  pointerType: string
  /** 0 = primary (left mouse button, finger, pen tip). */
  button: number
  /** Position in CSS pixels; any origin, as long as it stays the same. */
  x: number
  y: number
  /** Milliseconds, e.g. PointerEvent.timeStamp. */
  time: number
}

/** How far a pointer may travel between press and release and still be a tap. A finger jitters more than a mouse. */
export const TAP_MAX_MOVE_PX: Record<PointerKind, number> = { mouse: 5, pen: 8, touch: 12 }

/** A press held longer than this is a hold to look, not a tap. */
export const TAP_MAX_DURATION_MS = 500

/**
 * After a pinch ends, fingers often land again within a moment to keep zooming; a
 * touch starting this soon after the last finger of a multi-touch lifted is no tap.
 */
export const AFTER_MULTI_TOUCH_COOLDOWN_MS = 300

interface Press {
  startX: number
  startY: number
  startTime: number
  kind: PointerKind
  /** False once it moved too far, or another pointer joined. */
  stillTap: boolean
}

export interface TapGuard {
  down(p: PointerSample): void
  move(p: PointerSample): void
  /** The tap position if this release completes a tap, otherwise null. */
  up(p: PointerSample): { x: number; y: number } | null
  cancel(pointerId: number, time: number): void
}

export function createTapGuard(): TapGuard {
  const presses = new Map<number, Press>()
  let multiTouch = false
  let multiTouchEndedAt = Number.NEGATIVE_INFINITY

  const movedTooFar = (press: Press, p: PointerSample) =>
    Math.hypot(p.x - press.startX, p.y - press.startY) > TAP_MAX_MOVE_PX[press.kind]

  const release = (pointerId: number, time: number) => {
    presses.delete(pointerId)
    if (multiTouch && presses.size === 0) {
      multiTouch = false
      multiTouchEndedAt = time
    }
  }

  return {
    down(p) {
      const kind = kindOf(p.pointerType)
      const coolingDown = p.time - multiTouchEndedAt < AFTER_MULTI_TOUCH_COOLDOWN_MS
      if (presses.size > 0) {
        multiTouch = true
        presses.forEach((press) => { press.stillTap = false })
      }
      presses.set(p.pointerId, {
        startX: p.x,
        startY: p.y,
        startTime: p.time,
        kind,
        stillTap: p.button === 0 && !multiTouch && !coolingDown,
      })
    },

    move(p) {
      const press = presses.get(p.pointerId)
      if (press?.stillTap && movedTooFar(press, p)) press.stillTap = false
    },

    up(p) {
      const press = presses.get(p.pointerId)
      if (!press) return null
      release(p.pointerId, p.time)
      const isTap = press.stillTap
        && !movedTooFar(press, p)
        && p.time - press.startTime <= TAP_MAX_DURATION_MS
      return isTap ? { x: p.x, y: p.y } : null
    },

    cancel(pointerId, time) {
      if (presses.has(pointerId)) release(pointerId, time)
    },
  }
}

function kindOf(pointerType: string): PointerKind {
  return pointerType === 'touch' || pointerType === 'pen' ? pointerType : 'mouse'
}
