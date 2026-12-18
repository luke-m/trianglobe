# 001 — Start today's session

**Status:** implemented 2026-12-16 · **Milestone:** M1 · **Owner:** Lukas

## What

A player starts their attempt at today's puzzle. The server finds today's puzzle, creates
the player's session for it (or returns the one they already have), stores it, and answers
with what the client needs to begin: the question and the rules of the round — never the
answers.

## Why

It is the first step of the game loop that touches the database, and everything after it
(guessing, results, stats, streaks) hangs off a stored session. It also puts two core
promises under test for the first time against real Postgres: one attempt per player per
day, and no answer data ever leaving the server.

## Actors and context

- **Player:** identified in M1 by an `X-Device-Id` header (an opaque client-generated id).
  An unknown device id creates a player on first use. JWT replaces this in M3.
- **Today:** the calendar date in Europe/Berlin at the moment the request arrives.
- **Today's puzzle:** the puzzle whose date is today and whose status is `PUBLISHED`.

## Acceptance criteria

1. **Start:** a player with no session for today's puzzle sends `POST /api/sessions` and
   receives `201 Created` with: session id, question text, guess budget (8), guesses
   remaining (8), number of targets (5), bullseye radius in km.
2. **Stored:** after AC 1 the session exists in the database, linked to the player and to
   today's puzzle, with zero guesses used and not completed.
3. **No answers leak:** the response contains no target name, rank, latitude or longitude,
   and no target id — checked against the actual JSON, not only the DTO type.
4. **New player:** an `X-Device-Id` the server has never seen creates exactly one player,
   and that player gets the session.
5. **One attempt per day:** the same player calling `POST /api/sessions` again on the same
   day gets the *same* session back with `200 OK` (same id, current guesses remaining),
   not a new one.
6. **No double start under concurrency:** two simultaneous first calls from the same player
   result in exactly one stored session, and both callers receive its id.
7. **Day boundary:** the puzzle chosen is determined by the Berlin date — at 23:59 Berlin
   time yesterday's puzzle is served, at 00:00 today's, regardless of the server's own time
   zone (the EC2 runs on UTC).
8. **No puzzle today:** if no `PUBLISHED` puzzle exists for today, the response is
   `404` as `application/problem+json`, and nothing is written — no session and no player
   row, even for an unknown device id.
9. **Missing or invalid device id:** a request without `X-Device-Id`, or with one that is
   not a UUID (what the browser's `crypto.randomUUID()` produces), is rejected with `400`
   as `application/problem+json`, and nothing is written.
10. **Draft and scheduled puzzles are invisible:** a puzzle dated today but in status
    `DRAFT` or `SCHEDULED` behaves exactly like AC 8.
11. **Already finished today:** a player whose session for today is completed gets it back
    with `200 OK`, marked as completed, with zero guesses remaining. *(Amended by spec 002
    Q1: a finished session reports its leftover guesses; 0 only when the budget ran out.)* The response still
    reveals nothing about the targets; the reveal and score come from the result endpoint
    (feature 002).
12. **Local test puzzle, never in production:** when the backend runs with the local
    development profile and no puzzle exists for today, one sample `PUBLISHED` puzzle for
    today is created at startup so the flow can be played over HTTP (curl; Swagger UI follows
    as a separate chore). Outside that profile
    no puzzle is ever created automatically — pinned by a test.

## Out of scope

- Submitting guesses and the result endpoint (feature 002).
- JWT / anonymous auth endpoint (M3), admin CRUD and scheduled activation (M4).
- Frontend: the globe does not call this endpoint yet (M2).
- Rate limiting.
- Returning earlier guesses so a reloaded page can redraw them on the globe (feature 002).

## Clarifications (2026-12-16, decided by Lukas)

- Calling again on the same day returns the same session (AC 5); a finished session is
  returned marked as completed, not rejected (AC 11).
- Earlier guesses are not part of this response; they belong to feature 002.
- `X-Device-Id` must be a UUID (AC 9).
- A sample puzzle is seeded only in local development (AC 12).
- On "no puzzle today" nothing is written, not even the player (AC 8).
- AC 12 changed from "via Swagger" to "over HTTP": springdoc's Boot 4 support is
  unverified, so Swagger UI comes as its own chore after this feature (plan review).
