# 004 — Play today's puzzle on the globe: Tasks

**Status:** implemented 2026-12-18 · **Spec:** [spec.md](spec.md) · **Plan:** [plan.md](plan.md)

Each task starts with its failing tests, ends green, and is committed on its own
(conventional commit). ⚠ marks the tasks containing a "needs human review" area.
Open issues checked 2026-12-18: none is covered by 004 (#9 and #10 are parked from it).

| # | Task | Tests first (in plain words) | ACs |
|---|---|---|---|
| T1 ⚠ | **Device id** (`deviceId.ts`) | First call creates and stores a UUID v4; second call returns the same id; the id is built without `crypto.randomUUID` (works over plain HTTP). | 1 |
| T2 | **API types and client** (`types.ts`, `api.ts`) | Every call sends `X-Device-Id`. Start: 200 → session, 404 → no puzzle, 5xx/network → failed. Guess: 200 HIT/MISS parsed, 409 and 404 → stale, 5xx/network → failed. Result: 200 parsed. `fetch` mocked. | 1, 2, 4, 5, 6, 7, 10, 11 |
| T3 ⚠ | **Play reducer** (`playReducer.ts`) | Loaded session → playing with server counters; resumed session → guesses drawn; HIT → marker with name and rank, found +1; MISS → marker with distance; tap while submitting or finished → ignored; seq gap → stale; failed guess → nothing drawn, counters unchanged, error shown; `completed` → finished; result kept. State only ever holds server data. | 2, 3, 6–9, 10, 11, 12 |
| T4 | **Ring geometry** (`circle.ts`) | Every point lies at the given radius from the centre (±1 %); the ring is closed; works near a pole and across the antimeridian. | 7a, 7b |
| T5 | **Hook and panel** (`usePlaySession.ts`, `GamePanel.tsx`) with `Globe` as a stub | Page shows question, targets and guesses left; no-puzzle message; server-down message with a working retry; hit → miss → finish flow ends with the result fetched; tab visible again → session reloaded and redrawn; 409 → reloaded. | 2, 4, 5, 9, 10, 10a, 11, 12 |
| T6 | **Globe** (`Globe.tsx`, `public/globe/`, `react-globe.gl`) and **page wiring**; `HealthStatus` and its test deleted | jsdom can't render WebGL, so no unit test; production build must succeed (static export, globe loaded browser-only). | 6, 7, 7a, 7b, 12a, 13 |
| T7 | **Asset size check**: bundle and asset sizes from the build; Spring response compression checked, turned on if off (one config line) | If changed: an integration test that a static asset is served gzip-compressed. | 15 |
| T8 | **Manual check** in the browser preview against the local stack: full round, rings and labels, tap vs. drag, reload redraw, second tab, 375 px width; screenshots for the report | — | 13, 14, all |
| T9 | **Gates and wrap-up:** frontend typecheck + lint + tests + build, `./mvnw verify`, push after your go, CI green; issues reconciled; agentic log; final report; next session (005) proposed | — | all |

## Order and stopping points

T1 → T9 in order. Implementation runs through without stopping per task; it stops early
only if something contradicts the spec or plan (e.g. if globe.gl turns a drag into a tap
and the guard from plan decision 5 is needed — that stays within the plan, no stop).

**⚠ review areas:** T1 identity (the device id is the only thing that says who a player
is until M3); T3 server-authoritative rule on the client side (AC 8: the state holds only
what the server sent).
