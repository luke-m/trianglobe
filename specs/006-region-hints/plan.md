# 006 — Region hints instead of miss distance: Plan

**Status:** approved 2026-12-19 · **Spec:** [spec.md](spec.md) ·
**ADR:** [005 — JTS for point-in-country](../../docs/adr/005-jts-point-in-country.md)

## Approach in one paragraph

A new domain package **`geography`** knows the world: which country a point lies in
(country borders + JTS) and which M49 region and continent a country belongs to. It knows
nothing about the game. The application service asks it where a tap landed and hands the
answer, a **`Place`** (country, region, continent — all empty at open sea), to the
aggregate together with the tap. Targets get their `Place` the same way when the session
is built. **`PlaySession`** alone decides the hint (most specific level shared with any
unfound target) and the partial points at the end, so the game rules stay in the aggregate
and the aggregate stays free of geometry and files. Each miss stores its hint and the tap's
country (new migration). The API sends the hint instead of the distance; the frontend
names the area in the guess list and fills its countries on the globe from cold to hot.

## Backend

### Package `geography` (new, no Spring inside the domain classes)

| Class | Role |
|---|---|
| `CountryCode` | value object, ISO 3166-1 numeric as 3 digits ("250"), validated |
| `Area` | value object: M49 code, English name, level (REGION / CONTINENT) |
| `Place` | value object: `Optional` country, region, continent of a point |
| `M49` | loads the UN M49 table (CSV in `resources/geography/`): country → region → continent, area names, the member countries of each area |
| `Borders` | decodes the globe's TopoJSON into JTS polygons, one per country, indexed in an `STRtree` (a spatial index: a bounding-box pre-filter so a lookup checks a handful of countries, not 241) |
| `Atlas` | the one entry point: `placeOf(GeoPoint)`, `placeOf(CountryCode)`, `countryName(code)`, `members(area)`. Applies the coast tolerance |
| `GeographyConfig` | Spring `@Configuration`: builds one `Atlas` at startup (fails fast if a data file is missing or broken) |

**Point in country:** JTS `contains` on the indexed polygons. **Coast tolerance**
(spec AC 7): no polygon contains the point → candidate countries whose box, widened by the
tolerance, holds it → JTS gives the nearest point on each → the existing Haversine
(`GeoPoint.distanceTo`) measures it in km → nearest within `COAST_TOLERANCE_KM = 25` wins,
otherwise no country. Measuring in km rather than degrees keeps the tolerance honest near
the poles.

**Data files, one source each:**
- **Borders:** the backend reads the *same* `frontend/public/globe/countries-50m.json` the
  globe ships, copied onto the classpath by the Maven resources plugin (`geography/`).
  No second copy that could drift. The Dockerfile's backend stage gets one extra `COPY`
  for that file.
- **TopoJSON decoding:** own small decoder (quantised, delta-coded arcs → rings). TopoJSON
  is a short format and no maintained Java library reads it; JTS does the geometry from
  there. Tested against known points.
- **M49:** the UN Statistics Division's official CSV ("Standard country or area codes"),
  committed to `resources/geography/` with a source note. **Downloading it needs your yes**
  (source: unstats.un.org, a small CSV, a few dozen KB).
- **Countries without a code** in the border data (Somaliland, Kosovo, N. Cyprus,
  Indian Ocean Ter., Siachen Glacier): they have no ISO number, so a tap there gets
  **no country hint**, but region and continent from a small explicit mapping file
  (e.g. Kosovo → Southern Europe). Australia's code appears on two features (mainland +
  Ashmore); both count as Australia. Linked to #30 (disputed borders).

### Package `game`

| Change | Detail |
|---|---|
| `Target` | gains `Place place` (resolved from the stored country code via `Atlas`) |
| `Hint` (new) | value object: `HintLevel` (COUNTRY, REGION, CONTINENT, NONE) + area code (country code or M49 code; none for NONE) |
| `Guess` | gains `Hint hint` (misses only) and `CountryCode tapCountry` (optional, every guess). Hit-XOR-miss invariant extended: a miss has a hint, a hit has none |
| `PlaySession.submitGuess(GeoPoint, Place)` | hit check unchanged; on a miss computes the hint against **unfound** targets only (AC 1–5). Distance to the closest unfound target is still computed and stored (DB constraint), never sent |
| `ScoreBreakdown` | gains `targetsInRightCountry`; `forRightCountry()` = count × `Score.COUNTRY_PARTIAL_POINTS` (25). Computed in `PlaySession` at the end: unfound targets whose country equals the `tapCountry` of any miss (AC 18, Q13) |
| `Reveal.RevealedTarget` | gains `rightCountry` (unfound, but a miss landed in its country) |
| `PlaySessionFactory` | resolves the targets' `Place` via `Atlas` |
| `GuessService` | resolves the tap's `Place` via `Atlas`, passes it in — a lookup, no rule |
| `PlaySessionStore` | reads and writes the new guess columns |
| `GuessResponse`, `PlayedGuessResponse` | MISS: `distanceKm` → `hint` object (below) |
| `ResultResponse` | per target `rightCountry`; score gains `targetsInRightCountry`, `pointsForRightCountry` |

**Hint in JSON** (MISS only; fields per level pinned by the endpoint test):

```
"hint": { "level": "REGION", "areaName": "Western Africa", "countryCodes": ["204", "854", …] }
"hint": { "level": "COUNTRY", "areaName": "Senegal", "countryCodes": ["686"] }
"hint": { "level": "NONE" }
```

Names and member lists are looked up when the response is built, from the stored level
+ area code (spec AC 9). They are public geography, never target data (AC 10, 12).

### Package `content`

`TargetEntity` and `PublishedPuzzle.Target` gain `countryCode`. `SamplePuzzle` sets it per
city (Kinshasa 180, Paris 250, Abidjan 384, Montreal 124, Dakar 686). Whether a target's
coordinates actually lie in its stated country is **not** checked now — that is an
authoring check for the admin area (M4), noted there.

### Migration `V4__region_hints.sql`

- `target.country_code char(3)`, check `^[0-9]{3}$`. Existing rows (only the sample puzzle
  exists anywhere) are back-filled **by name** for the five sample cities, then the column
  becomes `not null`. Any other row makes the migration fail loudly instead of guessing.
- `guess.tap_country char(3)` (nullable: open sea), `guess.hint_level varchar(16)` with
  check in (COUNTRY, REGION, CONTINENT, NONE), `guess.hint_area_code varchar(8)`.
- New constraint: a guess has a hint level exactly when it is a miss; hint area code
  exactly when the level is not NONE.
- Existing misses (local/dev data only — production is wiped on deploy, Q10) are
  back-filled as level NONE, tap country unknown. No rows are deleted.
- `distance_km` and `guess_hit_xor_miss` stay unchanged.

### New dependency

`org.locationtech.jts:jts-core` (about 1 MB, no transitive dependencies). Justified in
ADR-005.

## Frontend (`frontend/src/game/`)

| File | Change |
|---|---|
| `types.ts` | `Hint` type; MISS carries `hint` instead of `distanceKm`; result fields for right-country points |
| `globeScene.ts` | `playScene`: distance ring removed (AC 15), bullseye ring stays; cold misses get a cold tap colour; new `hintFills(guesses)` → country code → hottest level (AC 14, Q14: history kept) |
| `Globe.tsx` | draws the fills: the hinted countries' polygons, translucent, one colour per level |
| `GamePanel.tsx` | guess list: "Senegal is right", "Western Africa is right", "Africa is right", "Cold" (AC 13) |
| `RevealPanel.tsx` | "Paris — not found, right country +25"; score line for right-country points (AC 19). Hint fills hidden in the reveal (AC 17) |

**Colours (amended 2026-12-19 after Lukas's playtest):** NONE blue tap marker, no fill;
CONTINENT yellow stripes; REGION light orange stripes; COUNTRY solid orange (red, and then
a dark red-orange, both read as "wrong guess"). Stripes come from a small shader: the
pattern is computed from the surface position, so it needs no texture and turns with the
globe. Each hinted area has its own material whose stripe planes are perpendicular to the
area's centre (stripe "pole" 90° away), so stripes run straight through the area; one
global direction visibly fanned out from a point near Iraq. Fills keep their identity
while the hints are unchanged, so the session reload on tab return rebuilds nothing.
Stripe position is the arc length from the stripe system's equator (asin of the dot
product, not the plane distance), so stripes keep their width to the area's edge. Their
period is about 60 km (1 globe unit); where that would be finer than ~6 screen pixels the
shader switches to doubled periods, cross-fading between neighbouring octaves (the way a
mipmap picks a texture level), so zoomed out the stripes stay visible instead of mush.
Hover (AC 14b): globe.gl's onPolygonHover/onLabelHover name the area; that area's
material opacity and its labels' alpha drop to 0.1. Pointer moves wake the paused render
loop, since globe.gl only updates hover while it draws (the #13 lesson). All fill materials draw with a
depth offset and without writing depth, and caps are triangulated finer
(`polygonCapCurvatureResolution`), so large areas no longer sink into the globe surface —
the first version flickered (z-fighting) over Russia and East Africa. Globe labels drop
accents: the label font has no accented Latin glyphs.

**Drawing the fills — performance (#12):** globe.gl's polygon layer cost ~8,000 draw calls
for all borders. Fills only ever cover the hinted countries (at most a continent, ~60), so
the first try is the polygon layer for just those; the hand check measures draw calls and
fps in the production build as in #12. If it stutters, the fallback is one merged mesh
(like the borders) — still within this plan.

## Docs

- `docs/SPEC.md` §2: miss rule and scoring as in the spec's amendment box; content note
  "avoid puzzles inside one country"; §7 MISS feedback = hint.
- `docs/adr/005-jts-point-in-country.md` (written with this plan).
- `specs/004-globe-play-flow/spec.md`: AC 7b marked superseded by 006.

## Tests

- **`geography` unit tests:** known points → country (Paris → 250, Dakar → 686, a point in
  Mali → 466, Moscow and a point in eastern Russia across the antimeridian, a point in
  Lesotho (a hole in South Africa) → Lesotho); sea point 10 km off Dakar → Senegal; 100 km
  off → none; Strait of Gibraltar → the nearer of Spain/Morocco; mid-Atlantic → none;
  M49: Senegal → Western Africa → Africa, France → Western Europe → Europe, Mexico →
  Central America → Americas; Kosovo → no country, Southern Europe.
- **`PlaySession` unit tests (the bulk):** one test per hint rule in the spec's example
  table (country, region, continent, cold, found target no longer counts); hit unchanged
  across a border; partial points: right country once / twice / two targets in one
  country / found target gets no partial / order does not matter (Q13); max stays 575;
  restore with stored hints.
- **Integration (Testcontainers):** V4 migrates an existing V3 database with the sample
  puzzle and old misses; new guess columns round-trip; constraints reject a hit with a
  hint and a miss without one.
- **API (MockMvc):** MISS field set per hint level, no `distanceKm` anywhere (guess,
  history, result) (AC 11); result shows right-country points.
- **Frontend (Vitest):** `hintFills` hottest-wins and history kept; distance ring gone;
  guess list wording; reveal wording and no fills in the reveal.
- **By hand, production build:** a full round with each hint level, colours, fills,
  fps/draw calls; screenshot in the report.

## Risk spots

- **Border precision at 1:50m:** a tap a few km inside a real border can land on the
  wrong side. Accepted — the server judges by the same lines the player sees.
- **Dockerfile:** the backend stage needs the border file; a missing `COPY` would only
  show in the image build. `GeographyConfig` fails fast at startup, and the CI image
  build (if it runs) or the smoke test catches it.
- **Hint fill performance** on the globe (above).
- **M49 vs. border data mismatch:** a border feature whose code M49 does not list gets
  no region; a test asserts every coded feature in the border file is found in M49.
- **Back-fill in V4** relies on the sample puzzle being the only content; it fails
  loudly otherwise.

## Needs human review

- **Hint and partial-point rules in `PlaySession`** — server-authoritative game logic; a
  mistake leaks or misjudges.
- **Migration V4** — back-fills and new constraints on existing tables.
- **New dependency JTS** — ADR-005.
- **Hint payload** — must never carry a target's name, rank or coordinates; pinned by the
  endpoint field-set test.
