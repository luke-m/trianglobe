# 002 — Guessing and the end result

**Status:** implemented 2026-12-18 · **Milestone:** M1 · **Owner:** Lukas

## What

A player taps the globe; the server evaluates the tap against today's hidden targets and
answers HIT (which target, its rank, the points) or MISS (distance to the closest target
not yet found). Every guess is stored through the `PlaySession` aggregate. When the session
ends — all five found or all eight guesses spent — the server records the completion and
the score, and a result endpoint reveals everything: all targets, every tap, the score
breakdown. A reloaded page gets the guesses made so far, so it can redraw them.

## Why

This closes the game loop: after 002 a full round can be played over HTTP (Swagger UI in
dev), which is the M1 goal "playable via Swagger UI". It is also the feature where the
core promises are under the most pressure: the guess budget under concurrency, a player
touching only their own session, and nothing about an unfound target leaving the server.

## Actors and context

- **Player:** identified by the `X-Device-Id` header (UUID), as in 001. JWT replaces it in M3.
- **Own session:** a session is the player's own when it was created for their device id.
- **Finished:** all targets found, or the guess budget spent (SPEC §2).

## Acceptance criteria

### Submitting a guess — `POST /api/sessions/{id}/guesses`, body `{lat, lng}`

1. **Hit:** a tap within the bullseye radius of an unfound target is answered with `HIT`,
   the target's name and rank, the points for it (100), guesses remaining, and whether the
   session is now finished. A guess is answered with `200 OK`.
   Both HIT and MISS also carry `seq`, the number of the stored guess, so a client with a
   stale view (second tab) can notice a gap and reload via `POST /api/sessions`.
2. **Miss:** a tap outside every unfound bullseye is answered with `MISS`, the great-circle
   distance to the closest **unfound** target in whole km (rounded; stored exactly), guesses remaining, and whether the
   session is now finished.
3. **No leak on a miss or before the end:** a guess response contains no name, rank,
   coordinate or id of any target that is still unfound — checked against the raw JSON
   with an exact field whitelist, as in 001.
4. **Found targets don't count twice:** a tap on an already found target is evaluated
   against the remaining unfound targets only (a miss, or a hit on another unfound target
   whose bullseye it also falls in).
5. **Stored:** every accepted guess is persisted in order (seq 1, 2, 3 …) with its tap
   position and either the matched target or the miss distance; the session's
   `guesses_used` matches.
6. **Completion is stored:** on the guess that finishes the session, `completed_at` and the
   final score are written in the same transaction as that guess.
7. **Finished on the last hit:** the hit that finds the fifth target reports finished =
   true and the guesses actually left over (e.g. 3 after five straight hits) — not 0.
   "Finished" is its own field; clients never infer it from guesses remaining.
8. **No guesses after the end:** a guess on a finished session is rejected with `409 Conflict` as `application/problem+json`; nothing is stored.
9. **Never more than 8 guesses, never a duplicate seq — even under concurrency:** two
   simultaneous guesses on the same session are both handled correctly one after the
   other; with one guess left, exactly one is accepted and the other is rejected as in
   AC 8. The second request waits for the first
   (row lock) and then sees the updated session.
10. **Only your own session:** a guess with a device id that does not own the session is
    rejected with `404 Not Found` and nothing is stored; the answer must not reveal
    whether the session exists. An unknown session id behaves the same.
11. **Unknown device creates nothing:** a guess with a device id the server has never seen
    does not create a player.
12. **Invalid input:** missing or non-UUID device id, missing `lat`/`lng`, `lat` outside
    −90…90, `lng` outside −180…180, or a non-numeric session id → `400` as
    `application/problem+json`; nothing is stored.

### End result — `GET /api/sessions/{id}/result`

13. **Full reveal once finished:** for a finished own session the response has every
    target (name, rank, lat, lng, found or not, and the guess number that found it), every
    guess in order (position, HIT with target or MISS with distance), and the score
    breakdown (targets found × 100, unused guesses × 25, total). The total equals the
    stored score.
14. **Nothing before the end:** for an unfinished own session the result is rejected with
    `409 Conflict` as `application/problem+json`, and reveals nothing.
15. **Only your own result:** as AC 10 and 12 for this endpoint.

### Resuming — redraw after reload

16. **Earlier guesses come back:** a player resuming today's session gets every guess made
    so far, in order, with its tap position and outcome (HIT with name and rank of the
    found target, MISS with distance), as a `guesses` list in the existing
    `POST /api/sessions` response. Unfound targets still never
    appear (AC 3 applies).

## Out of scope

- Frontend: the globe does not call these endpoints yet (M2).
- JWT identity (M3). Ownership in 002 is checked against the `X-Device-Id` player.
- Emoji share text (M2, built from the result response client-side or in a later spec).
- Global stats ("you beat 78%") (M5).
- **Rate limiting** on the guess endpoint — a deliberate deviation from SPEC §7, moved to
  M3 together with a limit on session creation (Q6).
- **Frontend double-tap guard** (M2): the backend handles it (AC 9), but the globe should
  not send a second guess while one is in flight.
- **Unfinished sessions from earlier days** (parked idea, Lukas): stay playable; later a
  hint "you didn't finish yesterday's puzzle — continue now or later?". In 002 nothing
  expires (Q7).

## Clarifications (2026-12-16, decided by Lukas)

- **Q1 Guesses remaining after the end:** the leftover budget is kept and reported, also
  on the finishing hit (AC 7). "Finished" means all targets found *or* the budget spent;
  "won" means all targets found. Both are derived from the guesses. **Amends spec 001
  AC 11**: a finished session reports its leftover guesses (0 only if the budget ran out),
  not always 0.
- **Q2 Concurrency:** pessimistic row lock (`SELECT … FOR UPDATE`) on the session; a
  simultaneous second guess waits a few milliseconds and is then evaluated against the new
  state. The optimistic alternative (fail on the unique seq, client retries) was rejected:
  more error cases for the client, no benefit.
- **Q3:** guessing after the end and asking for the result before it → `409 Conflict`.
- **Q4:** someone else's session → `404`, same as a non-existent one: session ids are
  sequential numbers, a `403` would confirm which ones exist (enumeration).
- **Q5:** earlier guesses come with the `POST /api/sessions` response, no extra endpoint.
- **Q6:** rate limiting moves to M3 (see Out of scope).
- **Q7:** no expiry in 002; Lukas's "finish later" idea is parked.
- **Q8:** miss distance shown in whole km, stored exactly.
- A guess is answered with `200 OK` (an evaluation, not a resource the client fetches later).
- **Plan review (2026-12-17):** no automatic GET after each guess — the guess response is
  the state right after that guess, computed under the lock. Instead it carries `seq`;
  the client reloads on a gap, on `409`, and (M2, optional) when the tab regains focus.
  When a guess reports finished, the client fetches the result endpoint.
