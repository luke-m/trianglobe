# Trianglobe

Daily geography puzzle — find 5 cities on a 3D globe from one trivia question.
Spring Boot 4 / Java 21 backend, React + TypeScript + Vite frontend.
The full spec is in `docs/SPEC.md` — read it before planning any feature work.
This is a portfolio project: backend quality is the point, not feature count.

## Architecture rules

- **Server-authoritative.** Target coordinates, names, and ranks must never appear in any client-facing response until the target is confirmed or the session is finished. Check every new endpoint and DTO against this.
- **Game rules live in the aggregate.** `PlaySession` is the aggregate root and enforces all invariants (guess budget, no guesses after completion, matching against unfound targets only). If a service method contains an `if` about game rules, it is in the wrong place — move it into the aggregate.
- **Value objects** (`GeoPoint`, `Distance`, `Score`) are immutable.
- **Packages by domain, not by layer:** `game`, `content`, `player`, `stats`. Never create top-level `controller`/`service`/`repository` packages.
- **Boring over clever.** No new dependencies or infrastructure without explicit justification. Deliberately excluded already: PostGIS, Redis, CQRS, event sourcing.

## Workflow rules

- **Test-first for game rules:** write the failing JUnit test before implementing any rule in the `game` package. For plumbing — controllers, DTOs, repositories, config — test-after is fine; don't let ceremony stall a slice.
- Integration tests use **Testcontainers with real Postgres — never H2**.
- Every schema change is a **new Flyway migration**; never edit an applied migration.
- All tunables (scoring constants, default bullseye radius, guess budget) are **named constants or config properties** — no inline magic numbers.
- **Conventional commits:** `feat:`, `fix:`, `test:`, `refactor:`, `chore:`.
- **Milestone discipline:** only work on the current milestone (`docs/SPEC.md` §9). Park out-of-scope ideas instead of implementing them.

## Pacing

Recalibrated 2026-10-02 after a two-month standstill. The previous one-unit-per-turn rhythm
solved a real problem in July (too much code at once, not understood) but made every session
long and front-loaded — so sessions stopped happening. Momentum now outranks thoroughness.

- **One coherent slice per turn** — a class plus its test, an endpoint plus its test, one
  migration. Explain it after it exists rather than before each file.
- **Claude implements by default; Lukas reviews.** The goal is that he can defend every
  decision, and reading a diff and interrogating it satisfies that. Code he can't follow is
  still worthless, so the explanation after each slice stays mandatory.
- **TODO(human) on request only.** When Lukas wants a rep in Java he asks, and then gets a
  whole red-green cycle rather than a single branch — not the default working mode.
- **Predict-first on request only** — no longer required before every new concept.
- **An approved plan is a roadmap, not blanket permission** for a whole milestone. Still stop
  at the end of a slice and wait; the slice may just be a vertical one now.

## Learning workflow

This project doubles as interview preparation — Lukas must be able to defend every design decision.

- **Explain-back at milestone boundaries,** not every session: 2–3 "why" questions (not "what")
  about what was built. Mid-milestone, skip it unless he asks.
- **ADRs when a decision is genuinely worth defending in an interview** — 3–5 sentences in
  `docs/adr/NNN-title.md`: context, decision, why, what was rejected. Write one when the
  decision actually comes up; don't maintain a backlog of ADRs to backfill for completeness.

## Commands

- Backend build + all tests: `./mvnw verify`
  - The Docker socket on this Mac belongs to OrbStack and Testcontainers doesn't discover it,
    so the integration test errors out. Until a `~/.testcontainers.properties` fixes it for
    good, prefix with `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock`.
- Frontend dev / tests: `npm run dev` / `npm test`
- Local stack: `docker compose up`
