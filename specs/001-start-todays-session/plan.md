# 001 — Start today's session: Plan

**Status:** approved 2026-12-16 · **Spec:** [spec.md](spec.md)

## Approach in one paragraph

A thin `POST /api/sessions` endpoint in the `game` package. It reads `X-Device-Id`, asks a
Berlin-time clock for today's date, loads today's published puzzle, upserts the player and
the session in one transaction, rebuilds the `PlaySession` aggregate from what is stored,
and answers with a response type that has no field capable of carrying target data. The
domain stays free of JPA: persistence uses separate entity classes plus a small mapper.

## Components

| Package | What gets added | Why there |
|---|---|---|
| `content` | `PuzzleEntity`, `TargetEntity`, read-only repository: "published puzzle for date X with its targets" | Puzzles are content; `game` only receives a snapshot (ADR-003) |
| `player` | `PlayerEntity`, repository with an upsert by device id | Identity is its own domain |
| `game` | `PlaySessionEntity`, `GuessEntity`, repository; `StartSessionService`; `SessionController`; `StartSessionResponse` | The use case and its HTTP surface |
| `game` (domain) | `PlaySession.restore(...)` and `guessesRemaining()` | Rebuild the aggregate from storage; game numbers still come from the aggregate |
| config | `Clock` bean, zone `Europe/Berlin` as a named config property | AC 7 testable with a fixed clock |
| `content` (dev only) | Sample-puzzle seeder, active only under the `dev` profile | AC 12 |

No new Flyway migration: the V1–V3 tables already hold everything this feature stores.
`ddl-auto=validate` will check every new entity against them at startup.

## Key decisions

1. **Domain and persistence stay separate classes.** `PlaySession` gets no JPA annotations;
   a mapper converts between entity rows and the aggregate. That costs one mapping class,
   and in return the 44 domain tests keep running without Spring or a database. This is
   the August decision that was never written down; it becomes **ADR-003** in this
   feature.
2. **Concurrency via Postgres `INSERT … ON CONFLICT DO NOTHING`, then re-read.** Used for
   both the player (unique `device_id`) and the session (unique `player_id, puzzle_id`).
   The database decides who wins; nobody gets an error, and both callers read the same
   row (AC 6). The alternative — catch the constraint violation and retry in a new
   transaction — is more code and harder to test. The price is two native SQL statements,
   which is fine because Postgres is the only database we will ever run.
3. **Order of operations protects AC 8.** Validate the header, then look up the puzzle,
   and only then write anything. No puzzle means no transaction ever writes.
4. **Leak protection by construction plus a test.** `StartSessionResponse` is a record with
   no target fields at all. The leak test seeds a puzzle with distinctive names and
   coordinates, calls the real endpoint, and searches the raw JSON for them (AC 3).
5. **Errors as problem+json** through Spring's built-in Problem Details support (switched
   on by one property); a typed `UUID` header gives AC 9's validation for free.
6. **"Today" comes from an injected clock**, never `LocalDate.now()`, so the day-boundary
   test (AC 7) sets 23:59 and 00:00 Berlin explicitly while the container runs in UTC.

## Tests (each AC becomes a failing test first)

- **Domain unit tests:** `restore` rebuilds a session that behaves identically to one
  played live; `guessesRemaining` for fresh, partial and finished sessions.
- **Integration tests (Testcontainers Postgres, full HTTP via MockMvc):** AC 1–5 and 7–11,
  one test per criterion.
- **Concurrency test:** two threads start the same player's session at the same moment;
  exactly one row exists and both got its id (AC 6).
- **Profile test:** without `dev`, startup creates no puzzle; with `dev`, exactly one for
  today (AC 12).

## Deviations from the spec — needs your OK

- **Approved and applied to the spec:** AC 12 now says "over HTTP".
  Original note: **AC 12 said "playable via Swagger", but Swagger UI isn't installed yet.** springdoc is
  in SPEC §4's stack, but its Spring Boot 4 compatibility is unverified (parked in August).
  Proposal: AC 12 says "playable over HTTP (curl)", and springdoc comes as a separate small
  chore right after this feature.

## Needs human review

- **Data integrity:** the two `ON CONFLICT` upserts and the transaction boundary — this is
  where "one attempt per day" is either guaranteed or not.
- **Server-authoritative:** `StartSessionResponse` and the leak test — the only thing
  between the answers and the client.
- **Game logic:** `PlaySession.restore` — a wrongly rebuilt aggregate would let a finished
  session accept guesses in feature 002.
- **Production data:** the dev seeder's profile guard — if it ran in prod, it would publish
  a fake puzzle.

No migration, no security or authorization change in this feature.

## Not touched

- Deployment. Production still can't run this code (no Postgres on the EC2, ADR-002
  pending), so nothing is deployed until that separate feature lands. CI keeps building the
  image, as before.
