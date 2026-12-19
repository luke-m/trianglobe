# 004 — Play today's puzzle on the globe

**Status:** implemented 2026-12-18 · **Milestone:** M2 · **Owner:** Lukas

## What

The start page becomes the game. A player opens the site, sees today's question and a 3D
globe, and taps the globe to guess. Each tap is sent to the existing guess endpoint (002);
the answer is shown right away: a hit marks the found city with its name and rank, a miss
marks the tap with its distance to the closest city not yet found. A counter shows found
targets and guesses left. Reloading the page brings back today's session with every tap
drawn again. When the session ends, the page says so and fetches the result — the full
end reveal and the share text are feature 005.

## Why

M2's goal is "playable in the browser, first real playtest" (SPEC §9). The backend loop is
done (001, 002); without a frontend nobody but Swagger users can play. The globe is also
the demo that makes reviewers keep reading (SPEC §10).

## Split of M2 (proposal)

- **004 (this spec):** play flow — identity, start/resume, globe, taps, hit/miss feedback,
  progress, end of session detected.
- **005:** end reveal — all targets on the globe with the taps, score breakdown, emoji
  share text, copy to clipboard.
- **After 005:** Lukas's playtest, then a small chore to tune the scoring constants
  (SPEC §11). Not a feature of its own unless the tuning needs new behaviour.

## Actors and context

- **Player:** a browser. Its identity is a device id (UUID) the frontend creates once and
  keeps in `localStorage`; every API call sends it as `X-Device-Id` (as in 001/002).
  JWT replaces it in M3.
- **Globe:** `react-globe.gl` (named in SPEC §4/§9). New dependency, justified by the spec;
  rendered only in the browser (WebGL), never at build time — the static export (ADR-004)
  ships an empty shell for it.

## Acceptance criteria

### Identity

1. **Device id is created once:** on the first visit the frontend creates a random UUID and
   stores it; later visits in the same browser reuse it. Every API call carries it as
   `X-Device-Id`.

### Start and resume

2. **Today's question appears:** on load the page calls `POST /api/sessions` and shows the
   question text, the number of targets, and the guesses left.
3. **Resume after reload:** if the response carries earlier guesses, each one is drawn on
   the globe as in AC 6/7, and the counters match the server's numbers.
4. **No puzzle today:** if the server has no puzzle for today (`404` from 001), the page
   says so in plain words instead of showing a globe.
5. **Server unreachable:** a network error or `5xx` on start shows an error message with a
   retry button; no globe interaction is possible until a session is loaded.

### Guessing

6. **Hit:** a tap on the globe sends `{lat, lng}` to `POST /api/sessions/{id}/guesses`.
   On `HIT` the tap is marked as found, labelled with the target name and rank
   ("Paris — place 2 of 5"), the found counter goes up and guesses left are updated from
   the response.
7. **Miss:** on `MISS` the tap is marked as a miss, labelled with the distance in km, and
   guesses left are updated from the response.
7a. **Bullseye ring:** every drawn tap (hit or miss) shows a circle of the puzzle's
   bullseye radius (`bullseyeRadiusKm` from the start response) around the tap position.
7b. **(Superseded by spec 006 on 2026-12-19: no distance ring; misses show region hints.)** **Distance ring:** every miss also shows a circle around the tap whose radius is the
   reported miss distance — the closest unfound city lies on it. Hit, miss and their
   rings are visually distinguishable; a simple style is enough (Q2/Q3).
8. **Only server data:** the frontend shows only what the server returned. It never
   computes hits, distances or the score itself, and it holds no target data beyond what
   the responses contain.
9. **One guess at a time:** while a guess is in flight, further taps are ignored (no second
   request is sent) and the page shows that it is waiting.
10. **Stale view:** if a guess response's `seq` is not the next expected number, or the
    server answers `409`, the page reloads the session via `POST /api/sessions` and
    redraws (002 clarification).
10a. **Tab regains focus:** when the browser tab becomes visible again, the page reloads
    the session via `POST /api/sessions` and redraws, so a guess made in another tab
    shows up (Q5).
11. **Guess fails:** on a network error or `5xx` the tap is not drawn, a short error is
    shown, and the player can tap again; guesses left are unchanged.

### End of session

12. **Session ends:** when a guess response reports `completed: true` (or the loaded
    session is already completed), taps are no longer accepted, the page says the round is
    over (all found, or out of guesses) and fetches `GET /api/sessions/{id}/result`.
    Displaying that result is feature 005; 004 only checks that it is fetched.

### Globe usability

12a. **Globe look:** a high-resolution satellite earth texture with country borders at
    Natural Earth 1:50m detail, shipped with the frontend; all UI text in English (Q4, Q6).

13. **Tap vs. drag:** dragging to rotate the globe does not send a guess; only a click/tap
    without movement does.
14. **Mobile:** the play flow works on a 375 px wide touch screen (globe fills the width,
    counters and question stay readable). Checked by hand, not by automated tests.

### Testing aid

14a. **New player in dev:** when the frontend runs as the dev server (`npm run dev`), a
    "New player" link forgets the device id and reloads, so the same browser starts
    today's puzzle again as a new player. The production build has no such link.
    Nothing is deleted on the server.

### Quality

15. **Tests:** the play-flow logic (state after start, hit, miss, stale view, errors, end)
    is covered by Vitest tests against a mocked API; the globe itself is tested by hand
    (SPEC §8). All frontend gates and `./mvnw verify` stay green; the production build
    (static export inside the jar) serves the game page.

## Out of scope

- End reveal, score breakdown, share text (005).
- Animations beyond what `react-globe.gl` gives for free (SPEC "Should").
- JWT / accounts (M3), i18n (parked, Q6).
- **Visual polish (parked, Lukas):** radar-style animation that spreads from a tap out to
  the bullseye radius; distinct visual language for tap, miss and hit. 004 ships simple
  static rings only (issue #10).
- **Hard mode (parked idea, Lukas):** a mode without country borders that earns more
  points (issue #9), because cities are much harder to place without them. Needs a scoring and
  probably a server-side rule (the server must know the mode to score it) — its own spec.

## Clarifications (2026-12-18, decided by Lukas)

- **Q1 Split:** 004 play flow, 005 end reveal + share text, then playtest and a scoring
  chore.
- **Q2 Bullseye ring:** yes, visible around every tap (AC 7a). Simple circle for now; a
  radar animation comes later (parked).
- **Q3 Miss ring:** yes, a circle with the miss distance as radius (AC 7b). How tap, miss
  and hit differ visually is decided later.
- **Q4 Globe look:** satellite texture with country borders; GeoJSON file accepted.
  Hard mode without borders parked as an idea.
- **Q5 Refetch on focus:** yes, now (AC 10a) — cheap and closes the second-tab gap.
- **Q6 Language:** English only; i18n stays parked.
- **Q7 Lost device id:** accepted for M2 — a cleared `localStorage` is a new player; M3's
  JWT work owns identity.
- **Review after the manual check (2026-12-18, Lukas):** higher-resolution texture
  (Blue Marble 4096×2048) and finer borders (1:50m) — AC 12a amended. A quick way to
  replay while testing: dev-only "New player" link (AC 14a), no DB script. The miss
  distance ring makes the answer too easy to triangulate geometrically — kept in 004 as
  specified, redesign parked in issue #11.
