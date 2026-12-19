# 005 — End reveal and score breakdown: Plan

**Status:** approved 2026-12-19, amended 2026-12-19 (decision 6) · **Spec:** [spec.md](spec.md)

## Approach in one paragraph

A frontend-only feature: no backend change, no migration, no API change, no new
dependency. The result is already fetched and kept in the reducer's `finished` state
(004). 005 adds two things on top: a **pure scene function** that turns either the
running round or the finished result into what the globe draws (rings, labels, markers),
and a **reveal panel** with the per-target list and the score breakdown. The globe stays
a dumb renderer: it draws the scene it is given through its existing layers, and the
render loop wakes for the new data as it does today. Tests cover the scene function and
the panel; the globe is checked by hand on desktop in the production build.

## Backend check (confirmed)

`GET /api/sessions/{id}/result` (`ResultResponse`) already carries everything the spec
needs: each target's name, rank, lat/lng, `found` and `foundByGuess`; every guess; and the
score breakdown (targets found, unused guesses, points for each, total). It answers only
for the player's own finished session (409 while running, 404 for someone else's;
`ResultEndpointTest`). Q2 dropped the maximum score, so nothing new is needed.

## Components (all in `frontend/src/game/`)

| File / module | Change | Why there |
|---|---|---|
| `globeScene.ts` (new) | `playScene(guesses, pendingTap, radius, targetCount)` — today's drawing logic moved out of `Globe.tsx` unchanged; `revealScene(result, radius)` — targets green/red with label and bullseye ring, taps as small unlabelled markers, no distance rings | Pure functions: the reveal look is testable without WebGL, and the "only server data" rule is checked in one place |
| `globeProps.ts` | new optional prop `reveal?: Result` | When set, the globe draws `revealScene` instead of `playScene` |
| `Globe.tsx` | picks the scene; draws its rings (paths layer) and labels (labels layer) as before; tap markers as labels with empty text (just the dot) | Existing layers only, no new globe.gl layer, so no extra draw-call cost (#12) |
| `Game.tsx` | passes `state.result` as `reveal` when the phase is `finished` | The only place that decides when the reveal appears (AC 4, 5) |
| `RevealPanel.tsx` (new) | per-target list in rank order ("found with guess 3" / "not found") and the score breakdown | Plain React, testable in jsdom |
| `GamePanel.tsx` | renders `RevealPanel` under the "round is over" line once the result is there | Keeps the existing "Load result" retry (AC 5) |

## Key decisions

1. **No reducer change.** The `finished` state already holds `result` and survives a
   reload of the same session (004). The reveal is a view of that state (AC 8).
2. **The reveal replaces the play drawing, it does not add to it.** In the reveal the
   tap rings and tap labels go away (Q1); drawing both would double the labels and the
   clutter. One scene at a time also keeps the object count flat.
3. **Score text without computing.** The spec's example "4 cities × 100 = 400" would
   need the points per city, which the server does not send; dividing would be the
   frontend computing scores (004 AC 8). The panel shows what is sent:
   "4 cities found — 400 points · 1 unused guess — 25 points · Total 425".
   A small wording deviation from the spec's example, flagged here for approval.
4. **Tap markers as empty labels.** globe.gl's label layer already draws a dot per
   label; an empty text gives a small marker without adding the points layer. If it
   looks wrong in the hand check, fall back to `pointsData` with `pointsMerge` (one
   mesh, one draw call) — still within this plan.
5. **Bullseye radius from the session.** The result response has no radius; the
   finished session view (start response) has it, as during play.

6. **Amended 2026-12-19 (spec AC 5a, 8a): result dialog and full-screen layout.**
   - `ResultDialog.tsx` (new): a plain overlay with `role="dialog"` and `aria-modal`,
     a close button and Escape to close; it wraps `RevealPanel`. Not the native
     `<dialog>` element, because jsdom does not implement `showModal()`, so the tests
     could not open it. Whether it is open lives in `Game.tsx` as UI state (not game
     state, so not in the reducer): open when a result arrives, closed by the player,
     reopened by a "Show result" button in the panel's "round is over" line.
   - Layout: `main` is exactly the window height (`h-dvh`, `overflow-hidden`), header
     and panel take what they need, the globe area gets the rest (`flex-1 min-h-0`).
     The globe measures its own container's height instead of 72 % of the window, so
     it always fits and never pushes a scrollbar.

## Tests (Vitest, jsdom)

- `globeScene`: `playScene` gives exactly today's rings and labels (guards the move out
  of `Globe.tsx`); `revealScene` gives one label and one bullseye ring per target, green
  for found and red for unfound, "Name — place N of M" labels, one unlabelled marker per
  tap, and no distance rings.
- `RevealPanel`: rank order, found/not-found wording, "found with guess N", score lines
  with singular/plural, total — all from a fixed result.
- Page flow (`Game.test.tsx`, globe stub extended to show whether it got a reveal):
  during play the stub gets no reveal and no target name appears that the server has not
  confirmed (AC 4); after the round the reveal reaches the globe and the panel (AC 1, 6,
  7); result fetch fails → retry → reveal appears (AC 5); already finished session on
  load → reveal (AC 8).
- By hand, desktop, production build (`prod-build`, :8081): full round won and lost,
  colours and labels, taps next to targets; render loop pauses when idle (CPU drops)
  and rotation stays smooth with the reveal drawn (#12). Screenshot in the report.

## Risk spots

- **Label overlap:** a tap marker sits right next to the target it found, and targets
  can be close (e.g. Rhine-Ruhr). Acceptable for now; the look gets reworked later
  (Lukas, Q1; issue #10).
- **Moving the drawing logic** out of `Globe.tsx` could change the play view by
  accident; the `playScene` tests pin today's behaviour first, then the code moves.

## Needs human review

- **Server-authoritative rule on the client (AC 4):** the reveal must draw only from
  `state.result`, which exists only after the server has finished the session. Covered
  by the scene and page-flow tests; worth a look because a mistake here leaks answers.
