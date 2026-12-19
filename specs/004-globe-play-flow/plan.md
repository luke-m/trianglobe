# 004 — Play today's puzzle on the globe: Plan

**Status:** approved 2026-12-18 (HealthStatus is deleted) · **Spec:** [spec.md](spec.md)

## Approach in one paragraph

A frontend-only feature: no backend change, no migration, no API change. The start page
becomes a client component that loads today's session, keeps the play state in one pure
**reducer** (state + event → new state), and draws that state on a `react-globe.gl`
globe. All talk to the server goes through one small API module; all game answers come
from the server (AC 8). The globe is loaded only in the browser (`next/dynamic` with
`ssr: false`), because WebGL does not exist at build time and the static export
(ADR-004) must still build. Tests cover the reducer, the API module and the page flow with
the network and the globe replaced at their boundaries; the globe itself is checked by
hand in the browser preview.

## Components (all in `frontend/src/`)

| File / module | What it does | Why there |
|---|---|---|
| `game/api.ts` | `startSession()`, `submitGuess()`, `fetchResult()`: typed `fetch` calls with `X-Device-Id`; maps answers to `ok` / `noPuzzle` (404 on start) / `stale` (409 or 404 on guess) / `failed` (network, 5xx) | One place for HTTP and error mapping; the only module that touches `fetch` |
| `game/types.ts` | TypeScript types mirroring `StartSessionResponse`, `GuessResponse`, `PlayedGuessResponse`, `ResultResponse` | Contract in one file; a backend field change shows up as a type error |
| `game/deviceId.ts` | reads the id from `localStorage`, creates a UUID v4 on first visit (AC 1) | Identity is its own concern; M3 replaces it |
| `game/playReducer.ts` | pure state machine: `loading → noPuzzle / error / playing → submitting → playing … → finished`; events `loaded`, `guessSent`, `guessAnswered`, `guessFailed`, `stale`, `resultLoaded` | All flow rules in one testable function, no React, no network |
| `game/usePlaySession.ts` | hook that wires reducer + API: start on mount, send guesses, seq check (AC 10), reload on `visibilitychange` (AC 10a), fetch result on finish (AC 12) | Side effects in one place, the reducer stays pure |
| `game/circle.ts` | geodesic circle (list of lat/lng points) of a given radius around a point, for the rings | Pure geometry for drawing, see decision 4 |
| `game/Globe.tsx` | the `react-globe.gl` component: texture, country borders, tap markers with labels, rings; reports taps as `{lat, lng}` | The only WebGL code; replaced by a stub in tests |
| `game/GamePanel.tsx` | question, found counter, guesses left, waiting/error/no-puzzle/finished messages, retry button | Plain React, fully testable in jsdom |
| `app/page.tsx` | renders `GamePanel` + dynamically imported `Globe` | Entry point |
| `public/globe/` | earth texture (NASA Blue Marble 4096×2048, public domain) and country borders (Natural Earth 1:50m as TopoJSON from `world-atlas`, public domain) | Shipped with the app, no hotlinking of third-party URLs |
| `game/NewPlayerLink.tsx` | dev-only link: forget the device id, reload (AC 14a) | Testing aid; rendered only when `NODE_ENV === 'development'` |

## Key decisions

0. **Amended 2026-12-18 after the manual check:** two more dependencies, approved by
   Lukas. `world-atlas` (dev only — the 1:50m border file is copied from it into
   `public/globe/`) and `topojson-client` (runtime, ~67 KB unpacked), which turns the
   compact TopoJSON into the GeoJSON the globe draws. The 1:50m GeoJSON straight from
   Natural Earth would be ~4–5 MB; as TopoJSON it is a fraction of that.

1. **One new dependency: `react-globe.gl`** (pulls in `globe.gl` and `three`). Named in
   SPEC §4/§9, so already justified. No state library, no data-fetching library: one
   reducer and `fetch` are enough for one screen ("boring over clever").
2. **Device id without `crypto.randomUUID()`.** That function only exists in a **secure
   context** (HTTPS or localhost). The live site runs on plain HTTP via its IP, so it
   would be `undefined` there. The id is built from `crypto.getRandomValues()` instead,
   which works everywhere. Tested with a fixed random source.
3. **Stale view in one rule.** The client expects the next guess to have
   `seq = guesses drawn + 1`. A gap, a `409`, or a `404` on a guess (e.g. the session is
   gone because a redeploy wiped the prod DB, ADR-002) all lead to the same action: reload
   via `POST /api/sessions` and redraw (AC 10). The same reload runs when the tab becomes
   visible again (AC 10a).
4. **Rings are drawn geometry, not game logic.** AC 8 forbids computing hits, distances
   or the score on the client. Turning a server-sent radius into a circle of points is
   rendering, like placing a marker; it decides nothing. Drawn as static paths (globe.gl
   `pathsData`), not with globe.gl's animated `ringsData`, which would already be half of
   the parked radar look (issue #10).
5. **Tap vs. drag** (AC 13): globe.gl's `onGlobeClick` fires only for a click without a
   drag. That is the library's behaviour, so it is checked by hand, not re-implemented.
   If the check fails, a small pointer-distance guard goes into `Globe.tsx`.
   *Superseded by issue #13 (2026-12-19):* the library let a pinch or drag on phones
   through and dropped some desktop clicks while the render loop was paused, so a pure,
   unit-tested tap guard (`tapGuard.ts`) now decides what a tap is, and the tap point is
   ray-cast onto the globe with `toGlobeCoords`.
6. **Result fetched, not shown** (AC 12): the reducer keeps the result response in its
   `finished` state; 005 renders it. A failing result fetch shows a retry, the round
   stays over.
7. **HealthStatus leaves the start page.** It was the walking-skeleton proof; the game
   page now calls the API itself. The component and its test stay in the repo, unused,
   until Lukas decides (see open decision).

8. **Amended 2026-12-18 (issue #12, performance):** borders are no longer globe.gl's
   polygon layer but one `THREE.LineSegments` added to the globe's scene (`three` pinned
   as a direct dependency at the version globe.gl already ships), and the renderer's
   pixel ratio is capped at 1.5. Measured in the production build while rotating:
   ~8,250 → 3 draw calls per frame, 17 → 75 fps.

## Tests (Vitest, jsdom)

- `playReducer`: every transition, incl. stale/seq gap, failed guess (state unchanged,
  error shown), no taps while submitting or finished (AC 9, 12).
- `api`: header sent, status → outcome mapping, response parsing — `fetch` mocked (the
  real boundary).
- `deviceId`: created once, reused, valid UUID v4 format.
- `circle`: radius and closure of the point list, incl. near the poles and across the
  antimeridian (SPEC §8 edge cases).
- Page flow (`GamePanel` + hook, `Globe` replaced by a stub with a "tap" button): start →
  hit → miss → finished → result fetched; no puzzle; server down + retry; reload on
  focus.
- By hand in the browser preview against the local stack: globe renders, tap vs. drag,
  rings, labels, reload redraw, 375 px mobile width (AC 13, 14). Screenshot in the report.

## Risk spots

- **Bundle size:** `three` is large (~600 KB minified). Loaded only with the globe
  chunk, after the panel is visible. Acceptable for M2; measured in the build output.
- **Asset size:** texture ~0.5–1 MB, borders GeoJSON ~0.8 MB. Spring serves them
  uncompressed unless response compression is on — checked, and if off, a one-line
  `server.compression` config change (backend config, flagged in the report).
- **jsdom has no WebGL:** the globe can't run in tests; that is why it sits behind the
  stub and is verified by hand.
- **Deploy:** CI builds the image; the live site changes only after Lukas rolls it out
  (the live site still serves the old Vite build today).

## Open decision

- **HealthStatus:** delete it with its test, or keep it as a small status line under the
  game? Recommendation: delete — the game page shows "server unreachable" itself (AC 5),
  so it has no job left.
