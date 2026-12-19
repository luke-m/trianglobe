import { describe, expect, it } from 'vitest'
import {
  createTapGuard,
  AFTER_MULTI_TOUCH_COOLDOWN_MS,
  TAP_MAX_DURATION_MS,
  TAP_MAX_MOVE_PX,
  type PointerSample,
} from './tapGuard'

// Spec 004 AC 13 / issue #13: only a tap without movement sends a guess. The guard sees
// pointer events and decides; these tests drive it the way a mouse or fingers would.

const mouse = (overrides: Partial<PointerSample> = {}): PointerSample => ({
  pointerId: 1, pointerType: 'mouse', button: 0, x: 100, y: 100, time: 1000, ...overrides,
})
const finger = (pointerId: number, overrides: Partial<PointerSample> = {}): PointerSample => ({
  pointerId, pointerType: 'touch', button: 0, x: 100, y: 100, time: 1000, ...overrides,
})

describe('tap guard', () => {
  it('counts a short, still click as a tap at the release point', () => {
    const guard = createTapGuard()
    guard.down(mouse())
    expect(guard.up(mouse({ x: 101, time: 1100 }))).toEqual({ x: 101, y: 100 })
  })

  it('counts a click with jitter below the threshold', () => {
    const guard = createTapGuard()
    guard.down(mouse())
    guard.move(mouse({ x: 100 + TAP_MAX_MOVE_PX.mouse - 1, time: 1050 }))
    expect(guard.up(mouse({ time: 1100 }))).not.toBeNull()
  })

  it('does not count a drag, even when the pointer comes back to where it started', () => {
    const guard = createTapGuard()
    guard.down(mouse())
    guard.move(mouse({ x: 100 + TAP_MAX_MOVE_PX.mouse + 1, time: 1050 }))
    expect(guard.up(mouse({ time: 1100 }))).toBeNull()
  })

  it('judges movement on the release point too, without move events', () => {
    const guard = createTapGuard()
    guard.down(mouse())
    expect(guard.up(mouse({ y: 100 + TAP_MAX_MOVE_PX.mouse + 1, time: 1100 }))).toBeNull()
  })

  it('allows a finger more jitter than a mouse', () => {
    expect(TAP_MAX_MOVE_PX.touch).toBeGreaterThan(TAP_MAX_MOVE_PX.mouse)
    const guard = createTapGuard()
    guard.down(finger(7))
    expect(guard.up(finger(7, { x: 100 + TAP_MAX_MOVE_PX.mouse + 1, time: 1100 }))).not.toBeNull()
  })

  it('does not count a long press', () => {
    const guard = createTapGuard()
    guard.down(mouse())
    expect(guard.up(mouse({ time: 1000 + TAP_MAX_DURATION_MS + 1 }))).toBeNull()
  })

  it('ignores the right and middle mouse buttons', () => {
    const guard = createTapGuard()
    guard.down(mouse({ button: 2 }))
    expect(guard.up(mouse({ button: 2, time: 1100 }))).toBeNull()
  })

  it('does not count either finger of a pinch, even if neither moved', () => {
    const guard = createTapGuard()
    guard.down(finger(1))
    guard.down(finger(2, { x: 200, time: 1020 }))
    expect(guard.up(finger(1, { time: 1100 }))).toBeNull()
    expect(guard.up(finger(2, { x: 200, time: 1110 }))).toBeNull()
  })

  it('does not count the finger left over after a pinch', () => {
    const guard = createTapGuard()
    guard.down(finger(1))
    guard.down(finger(2, { x: 200, time: 1020 }))
    guard.up(finger(2, { x: 200, time: 1100 }))
    // the remaining finger lifts later without moving
    expect(guard.up(finger(1, { time: 1150 }))).toBeNull()
  })

  it('does not count a tap that starts right after a pinch ended', () => {
    const guard = createTapGuard()
    guard.down(finger(1))
    guard.down(finger(2, { time: 1010 }))
    guard.up(finger(1, { time: 1100 }))
    guard.up(finger(2, { time: 1120 }))
    guard.down(finger(3, { time: 1120 + AFTER_MULTI_TOUCH_COOLDOWN_MS - 1 }))
    expect(guard.up(finger(3, { time: 1120 + AFTER_MULTI_TOUCH_COOLDOWN_MS + 50 }))).toBeNull()
  })

  it('counts a tap again once the cooldown after a pinch is over', () => {
    const guard = createTapGuard()
    guard.down(finger(1))
    guard.down(finger(2, { time: 1010 }))
    guard.up(finger(1, { time: 1100 }))
    guard.up(finger(2, { time: 1120 }))
    const start = 1120 + AFTER_MULTI_TOUCH_COOLDOWN_MS
    guard.down(finger(3, { time: start }))
    expect(guard.up(finger(3, { time: start + 80 }))).not.toBeNull()
  })

  it('does not count a pointer the browser cancelled', () => {
    const guard = createTapGuard()
    guard.down(finger(1))
    guard.cancel(1, 1050)
    expect(guard.up(finger(1, { time: 1100 }))).toBeNull()
  })

  it('ignores a release it never saw pressed', () => {
    const guard = createTapGuard()
    expect(guard.up(mouse({ time: 1100 }))).toBeNull()
  })

  it('keeps working for the next click after a drag', () => {
    const guard = createTapGuard()
    guard.down(mouse())
    guard.up(mouse({ x: 300, time: 1100 }))
    guard.down(mouse({ time: 1200 }))
    expect(guard.up(mouse({ time: 1250 }))).not.toBeNull()
  })
})
