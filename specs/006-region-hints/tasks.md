# 006 — Region hints instead of miss distance: Tasks

**Status:** approved 2026-12-19; T1–T16 done 2026-12-19, T17 waits for push + CI · **Spec:** [spec.md](spec.md) ·
**Plan:** [plan.md](plan.md)

Each task starts with failing tests for the acceptance criteria it names, then the
implementation, then one conventional commit. Backend tasks keep `./mvnw verify` green,
frontend tasks keep typecheck + lint + tests + build green.

| # | Task | AC | Done when |
|---|---|---|---|
| T1 | **M49 data:** download the UN M49 CSV (needs Lukas's yes), commit to `backend/src/main/resources/geography/` with `SOURCES.md`; small mapping file for the five border features without a code | 2, 3 | files committed, source and date noted |
| T2 | **Build wiring:** `jts-core` dependency; Maven resources plugin copies `frontend/public/globe/countries-50m.json` to `geography/` on the classpath; Dockerfile backend stage copies the file | — | `./mvnw verify` green; `docker build` succeeds |
| T3 | **`geography` value objects + `M49`:** `CountryCode`, `Area`, `Place`; loader for country → region → continent, names, members; test that every coded border feature is in M49 | 2, 3 | unit tests: Senegal / France / Mexico / Kosovo cases from the plan |
| T4 | **`Borders`:** TopoJSON decoder → JTS polygons → `STRtree`; point-in-country | 1, 8 | unit tests: Paris, Dakar, Mali, Moscow, eastern Russia (antimeridian), Lesotho (hole), mid-Atlantic → none |
| T5 | **`Atlas` + `GeographyConfig`:** `placeOf(point)` with coast tolerance (`COAST_TOLERANCE_KM = 25`, Haversine), `placeOf(code)`, names, members; fails fast on missing/broken data | 7 | unit tests: 10 km off Dakar → Senegal, 100 km off → none, Strait of Gibraltar → nearer country |
| T6 | **Migration V4:** `target.country_code` (back-fill by sample name, then not null), `guess.tap_country`, `hint_level`, `hint_area_code`, hint-iff-miss constraints, old misses → NONE | 9, 21 | Testcontainers: V3 database with sample puzzle + old misses migrates; constraints reject a hit with a hint and a miss without one |
| T7 | **Content:** `countryCode` on `TargetEntity` / `PublishedPuzzle.Target`; `SamplePuzzle` sets the five codes | 21 | integration test: seeded targets carry their codes |
| T8 | **Hint rule in `PlaySession`:** `Target.place`, `Hint`/`HintLevel`, `Guess` with hint + tap country, `submitGuess(GeoPoint, Place)` | 1–6, 8 | unit tests: one per row of the spec's example table; hit across a border unchanged |
| T9 | **Partial points:** `Score.COUNTRY_PARTIAL_POINTS`, `ScoreBreakdown.targetsInRightCountry`, `RevealedTarget.rightCountry` | 18, 20 | unit tests: once / twice / two targets in one country / found target gets none / order irrelevant / max 575 |
| T10 | **Wiring:** `PlaySessionFactory` and `GuessService` resolve places via `Atlas`; `PlaySessionStore` reads/writes the new columns; `restore` with stored hints | 9, 10 | integration test: guess → reload → same hints; score stored with partial points |
| T11 | **API:** `hint` object replaces `distanceKm` in guess and history responses; result gains `rightCountry`, `targetsInRightCountry`, `pointsForRightCountry` | 10, 11, 12, 19 | MockMvc: field set per hint level pinned; no `distanceKm` in any response |
| T12 | **Frontend contract + play scene:** `types.ts`/`api.ts`; distance ring removed, bullseye ring stays; cold tap colour | 15, 16 | Vitest: scene has no distance ring; cold miss marker |
| T13 | **Guess list wording:** "Senegal is right", "Western Africa is right", "Africa is right", "Cold" | 13 | Vitest on `GamePanel` |
| T14 | **Hint fills on the globe:** `hintFills` (hottest wins, history kept), fills in `Globe.tsx`, hidden in the reveal; measure draw calls/fps, fall back to a merged mesh if needed | 14, 17 | Vitest on `hintFills` + reveal; hand check in the production build with numbers |
| T15 | **Reveal:** "Paris — not found, right country +25", score line for right-country points | 19 | Vitest on `RevealPanel` |
| T16 | **Docs:** SPEC §2 (miss rule, scoring, content note), §7; 004 AC 7b marked superseded; author note on single-country puzzles | 22 | docs committed |
| T17 | **Finish:** all gates, hand check with screenshot, push (Lukas's yes), CI green, tasks status, agentic log, issues (#11 closed with commit ref, #20 updated to "numbers only") | all | CI green on the pushed commit |

T1 is the only task that waits for a yes before it starts; T17's push waits for another.
