# 005 — End reveal and score breakdown

**Status:** implemented 2026-12-19 (amended: result dialog, full-screen layout) · **Milestone:** M2 · **Owner:** Lukas

## What

When a round is over, the page shows what the player could not see while playing: all
five cities on the globe, next to the player's own taps, each with its name and rank and
whether it was found. Over the globe, a dialog with a per-city result list and the score
breakdown, which the player can close and open again.

## Why

SPEC §2 locks the end reveal as part of the game loop. Without it, a lost round ends with
no answer, so the player learns nothing and has no reason to come back tomorrow. It
closes M2's "playable in the browser" goal (§9) before Lukas's playtest.

## Context

- **Data:** everything comes from `GET /api/sessions/{id}/result` (spec 002 AC 13).
  Feature 004 already fetches it and keeps it in the `finished` state
  (`state.result`). It holds every target (name, rank, lat/lng, found, `foundByGuess`),
  every guess (seq, lat/lng, HIT/MISS, distance), and the score breakdown (targets
  found, unused guesses, points for each, total). Nothing renders it yet.
- **Backend:** no change expected (Q2: no maximum score). To be confirmed in the plan.
- **Server-authoritative:** target coordinates reach the client only through the result
  endpoint, which answers only for finished sessions. 005 adds no new way to get them.
- **Performance (issue #12):** the reveal adds markers to the existing globe layers
  (labels, paths). Borders stay one line object, the render loop stays paused when idle
  and wakes for new data, and the pixel ratio cap stays.

## Acceptance criteria

### Reveal on the globe

1. **All targets appear:** once the result has loaded, every target in it is drawn on the
   globe at its own coordinates, labelled with its name and rank
   ("Tokyo — place 1 of 5").
2. **Found vs. not found:** found and unfound targets look clearly different (colour and
   label). Found targets are green, unfound targets red, each with its label and a bullseye ring (Q1).
3. **Taps stay visible:** the player's taps from the round stay on the globe next to the
   targets, so each miss can be compared with the real position. In the reveal they are
   small markers without labels; the tap rings (bullseye and distance) are hidden (Q1).
4. **Nothing before the end:** while a round is running, the globe and the panel show no
   target that the server has not confirmed. The reveal draws only from `state.result`.
5. **Result not loaded yet or failed:** until the result arrives, the globe shows the
   round as it ended (004 behaviour). If the fetch fails, the existing "Load result"
   retry stays; the reveal appears once a retry succeeds.

### Per-target result and score

5a. **Result dialog (amended 2026-12-19):** once the result has loaded, the result list
   and the score breakdown (AC 6, 7) open by themselves in a dialog (modal) over the
   globe. A close button (and the Escape key) closes it, and the globe with the reveal
   is fully usable again. A "Show result" button reopens it as often as the player
   likes; it stays visible while the dialog is open, so the line it sits in never
   shifts (Lukas, 2026-12-19). A reload of a finished round opens it again (AC 8).
6. **Result list:** the dialog lists all targets in rank order, each with name, rank and
   whether it was found. Found targets also show which guess found them
   ("found with guess 3").
7. **Score breakdown:** the dialog shows the points for found targets, the points for
   unused guesses and the total, exactly as the server sent them
   (e.g. "4 cities × 100 = 400 · 1 unused guess × 25 = 25 · Total 425"). The frontend
   computes no points (004 AC 8). No maximum score ("out of 575") is shown (Q2).
8. **Reload keeps the reveal:** reloading the page after the round (or refocusing the
   tab) shows the same reveal again, because the finished session fetches its result
   again (004 AC 12).

### Layout

8a. **Full screen, no page scroll (amended 2026-12-19):** the page always fits the
    browser window: header, question panel and globe share the window height, the
    globe takes the space that is left, and no page scrollbar appears, during play or
    in the reveal. So the mouse wheel over the globe always zooms the globe and never
    has to scroll the page. Checked by hand on desktop.

### Quality

9. **Tests:** the result list and the score display, the result dialog (opens with the
   result, closes, reopens), and the reveal data handed to the
   globe (which targets, found or not, drawn only from the result) are covered by Vitest
   tests. The globe reveal is checked by hand on desktop in the production build
   (`prod-build` launch config, :8081), including a check that the render loop still
   pauses when idle and that rotation stays smooth with the reveal drawn (#12). All
   frontend gates and `./mvnw verify` stay green.

## Out of scope

- **Share text and copy to clipboard (decided by Lukas, 2026-12-19):** moved out of M2
  to just before the public launch (SPEC §9, M5). Low complexity, no risk, no
  dependency, and of no use before there are players. Issue #14.
- **Mobile tuning:** the reveal must not break the 375 px layout from 004, but touch
  usability is no gate here; Lukas expects players mostly on desktop. The touch
  gesture bug #13 comes right after 005.
- **HTTPS / domain:** no longer needed for 005 (nothing to copy). Planned soon, so no
  more plain-HTTP workarounds are needed. Issue #15.
- Global stats ("you beat 78% of players", find rates): M5.
- Streaks and history: M3.
- Reveal animation polish, e.g. flying the camera to each target in turn (SPEC §3
  "Should"; issue #10).
- Miss-ring redesign (issue #11) and hard mode (issue #9).

## Clarifications (2026-12-19, decided by Lukas)

- **Scope cut:** share text and copy moved to M5, just before launch (#14); mobile
  touch fix #13 right after 005; HTTPS soon (#15), so no clipboard workaround is needed.
- **Q1 Look of the reveal:** as proposed — found targets green, unfound red, each with
  label and bullseye ring; taps as small markers without labels; distance rings hidden.
  Lukas expects to adjust the look once he has seen it (visual polish: issue #10).
- **Amendment after the hand check (2026-12-19, Lukas):** the list under the globe made
  the page scroll, and scrolling with the cursor over the globe zooms the globe instead.
  The app is full screen without a scrollbar (AC 8a); list and score move into a
  dialog that opens with the result and can be closed and reopened (AC 5a).
- **Q2 Maximum score:** left out for now; may come back later (would need the server
  to send it, since the frontend computes no points).
