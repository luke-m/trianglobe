# 002 — Guessing and the end result: Plan

**Status:** approved 2026-12-17 · **Spec:** [spec.md](spec.md)

## Approach in one paragraph

Two new endpoints in the `game` package and one extra field on the start response. A guess
runs in one transaction: find the player for the device id (read only, never create), lock
the session row **if it belongs to that player**, rebuild the `PlaySession` aggregate from
the stored guesses, let the aggregate evaluate the tap, store the new guess, and — if the
aggregate now says the session is finished — store `completed_at` and the score. The
result endpoint rebuilds the aggregate and asks it for the reveal; the aggregate refuses
while the session is unfinished. No new table, no migration, no new dependency.

## Components

| Package | What changes | Why there |
|---|---|---|
| `game` (domain) | `guessesRemaining()` drops its "finished → 0" special case (Q1). New `reveal()`: all targets with "found by guess N", all guesses, score breakdown — throws unless finished. New `history()`: guesses so far with their outcome (hit → the found target, miss → distance). Two domain exceptions: "session finished" and "session not finished yet" | Rules live in the aggregate: *when* answers may be revealed is a game rule, so the aggregate guards it, not the controller |
| `game` (domain) | `ScoreBreakdown` value object: targets found, unused guesses, points for each, total | One place for the arithmetic; `score()` returns its total |
| `game` | `PlaySessionStore`: `lockOwned(sessionId, playerId)`, `append(sessionId, guess)` (also bumps `guesses_used`), `complete(sessionId, at, score)` | Plain SQL like the rest of the store (JdbcClient) |
| `player` | `Players.findIdForDevice(deviceId)` — lookup only, no insert | AC 11: guessing never creates a player |
| `content` | `PublishedPuzzles.byId(puzzleId)` — the puzzle a session belongs to, with its targets | Today's date is irrelevant once a session exists (Q7: yesterday's session stays playable) |
| `game` | `GuessService`, `ResultService`; `GuessRequest`, `GuessResponse`, `ResultResponse`; `StartSessionResponse` gets `guesses`; two endpoints on `SessionController`; problem+json for 404 and 409 | Use cases and HTTP surface |

## Key decisions

1. **Ownership is part of the lock query.** `SELECT … FROM play_session WHERE id = ? AND
   player_id = ? FOR UPDATE`. Someone else's session and a non-existent one produce the
   same empty result, so both become the same `404` by construction — there is no code
   path that could answer differently (Q4, AC 10).
2. **Pessimistic row lock** (`FOR UPDATE`) at the start of the guess transaction (Q2).
   A second request on the same session blocks on that line until the first commits, then
   reads the guesses *after* the lock, so it sees the first guess. This works under
   Postgres' default **isolation level** (READ COMMITTED): each statement sees what was
   committed before it started, and the guess read starts after the lock is granted. The
   unique `(session_id, seq)` constraint stays as the database's last line of defence.
3. **Completion in the same transaction as the guess** (AC 6). The service asks the
   aggregate `isCompleted()` after the guess and writes `completed_at` (from the injected
   clock) and `score`. The `session_score_iff_completed` constraint rejects a half-write.
4. **The reveal guard sits in the aggregate.** `reveal()` throws "not finished" before any
   target is touched; the controller maps it to `409`. Same for `submitGuess` on a finished
   session (existing check, now a named exception instead of `IllegalStateException`).
5. **One flat `GuessResponse` with a `result` field `HIT` | `MISS`.** HIT carries
   `targetName`, `rank`, `points`; MISS carries `distanceKm` (whole km, Q8); both carry
   `seq`, `guessesRemaining` and `completed`. Fields that don't apply are left out of the JSON,
   not sent as `null`. The leak test has one exact whitelist per outcome.
6. **History in the start response** (Q5): `guesses: [{seq, lat, lng, result, targetName?,
   rank?, distanceKm?}]` — same per-outcome shapes as a guess response. Hits only ever
   name targets that were found, so this cannot leak an unfound one.
7. **Validation** with Bean Validation on `GuessRequest` (`@NotNull`, range on lat/lng);
   the starter is already a dependency. A non-numeric session id fails type conversion →
   `400`, as the device id does in 001.

## Tests (each AC becomes a failing test first)

- **Domain unit tests:** remaining guesses after a finishing hit = leftover budget (AC 7);
  `reveal()` refuses before the end and is complete after it, with correct breakdown for
  "all found with 3 left" (500 + 75), "budget spent with 2 found" (200 + 0) and "all
  found on guess 8" (500 + 0); `history()` matches the guesses played; guess on a
  finished session throws the named exception.
- **Store tests (Testcontainers):** append and reload keeps order and outcome;
  `lockOwned` finds own session, not someone else's; `complete` writes both columns.
- **Endpoint tests (MockMvc, real Postgres), one per AC:** hit, miss, repeat tap on a found
  target, persisted rows, completion row, 409 after the end, 404 for foreign and unknown
  sessions (with the response bodies compared to make sure they are identical), unknown
  device creates no player, all 400 cases, result before/after the end, resume with
  history.
- **Leak tests:** exact field whitelist for HIT, MISS, the start response with history,
  and the 404/409 bodies; plus a raw-JSON search for every *unfound* target's name and
  coordinates after a partial game.
- **Concurrency tests:** (a) eight simultaneous guesses on a fresh session → exactly
  eight stored, seq 1–8, session finished; (b) two simultaneous guesses with one left →
  one `200`, one `409`, eight stored. **Mutation check:** run both without `FOR UPDATE`
  and confirm they fail, as with 001's concurrency test.

## Deviations from the spec

None. (Q6 already records rate limiting as a deviation from SPEC §7.)

## Needs human review

- **Authorization** — `lockOwned`: the only thing that keeps player A out of player B's
  session. Tested: own session works; someone else's → 404; unknown id → 404; the two
  404 bodies are identical; unknown device → 404 and no player created.
- **Data integrity** — the row lock and the completion write. Tested: the two concurrency
  scenarios above; completion columns written together with the last guess; a finished
  session rejects further guesses and nothing is stored.
- **Server-authoritative game logic** — `reveal()`, `history()` and the three response
  types. Tested: leak tests listed above; result before the end → 409 with no target data.
- **Changed game rule** — `guessesRemaining()` (Q1) also changes what `POST /api/sessions`
  reports for a finished session; 001's AC 11 test is updated accordingly.

No migration, no new dependency.

## Not touched

Deployment (production still has no database), frontend, rate limiting (M3).
