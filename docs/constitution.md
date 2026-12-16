# Trianglobe Constitution

The non-negotiable principles every spec, plan and change is checked against. Derived from
`docs/SPEC.md`, `CLAUDE.md` and `docs/adr/`; it adds no new rules. When a spec or plan
conflicts with this file, the conflict is raised, not silently resolved.

## I. Server-authoritative game

The server is the only place that knows the answers. Target coordinates, names and ranks
never reach the client — not in a response, not in the bundle — until that target is
confirmed by a hit or the session is finished. Every endpoint and DTO is checked against
this.

## II. Rules live in the aggregate

`PlaySession` enforces every game invariant: guess budget, no guesses after completion,
matching only against unfound targets, scoring. Application services load, delegate, save —
a service containing an `if` about game rules is a defect. The domain package has no
framework or database dependencies.

## III. Data integrity is enforced by the database too

Invariants that protect data (one attempt per player per puzzle, hit-xor-miss, score iff
completed) exist as constraints in Postgres, not only in Java. Every schema change is a new
Flyway migration; applied migrations are never edited.

## IV. Behaviour is specified, then tested, then built

Every feature starts as a spec with testable acceptance criteria. Each criterion becomes a
failing test before implementation. Tests assert observable behaviour, not internals.
Integration tests run against real Postgres via Testcontainers, never H2. Changes start in
the spec, never in the code.

## V. Green gates or not done

Backend build and tests, frontend typecheck, lint, tests and build, and CI on the pushed
commit must all pass. Nothing is reported as done before that.

## VI. Boring over clever

No new dependency or infrastructure without explicit justification and approval.
Deliberately excluded: PostGIS, Redis, CQRS, event sourcing, Fargate/ALB for v1 (ADR 001).
Cost matters more than availability for v1.

## VII. Structure

Packages by domain (`game`, `content`, `player`, `stats`), never by layer. Value objects are
immutable. Every tunable is a named constant or config property.

## Roles

Claude writes all code and tests. Lukas owns spec, architecture and product decisions, QA,
and review of changes touching security, authorization, data integrity, migrations or
server-authoritative logic. Architecture decisions are proposed by Claude, decided by Lukas,
and recorded as ADRs.
