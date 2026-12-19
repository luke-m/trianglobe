# Trianglobe

Daily geography puzzle — find 5 cities on a 3D globe from one trivia question.
Spring Boot 4 / Java 21 backend, React + TypeScript + Next.js (static export, ADR-004) frontend.
The full spec is in `docs/SPEC.md`, the project principles in `docs/constitution.md`,
architecture decisions in `docs/adr/`. Read them before planning any feature work.
This is a portfolio project: backend quality is the point, not feature count.

## Roles

- **Claude writes all code and all tests.**
- **Lukas owns spec, architecture and product decisions, quality assurance, and review of
  risky changes.** He reads code only by exception.
- **New architecture decisions:** Claude proposes (options, trade-offs, a recommendation),
  Lukas decides, Claude records it as `docs/adr/NNN-title.md` — context, decision, why,
  what was rejected. Existing ADRs stay binding.

## Feature workflow (Spec Driven Development)

Every feature lives in `specs/NNN-feature-name/` and moves through these steps. Each step
ends with Lukas's approval before the next one starts.

1. **Specify** — `spec.md`: what and why, numbered testable acceptance criteria. Written
   together; Lukas has the last word.
2. **Clarify** — Claude asks all open questions, edge cases and failure cases in one go.
   The answers go into `spec.md`, not just into the chat.
3. **Plan** — `plan.md`: technical approach, affected packages, migrations, API/DTO
   changes, risk spots. Lukas approves.
4. **Tasks** — `tasks.md`: small, independently testable steps, each traced to the
   acceptance criteria it covers.
5. **Implement** — every acceptance criterion becomes a failing test first, then the
   implementation. Work through the tasks without stopping after each one; stop when the
   feature is done or when something contradicts the spec.

- **Changes start in the spec, never in the code.** If implementation shows the spec is
  wrong or incomplete, stop, propose the spec change, continue only after approval.
- **Done means all gates are green:** `./mvnw verify`, frontend typecheck + lint + tests +
  build, and CI on the pushed commit. Nothing is reported as done before that.
  Commits that touch only docs, specs or `.claude/`/`.vscode/` skip CI (`paths-ignore` in
  `ci.yml`) and skip the local build gates too; say so in the report.
- **Small chores outside a feature** (dependency bumps, typo fixes, config) need no spec
  folder, but the same gates.
- **Milestone discipline:** features come from the current milestone (`docs/SPEC.md` §9).
  Out-of-scope ideas are parked in the spec, not implemented.
- **Agentic log:** after each feature, append an entry to `docs/agentic-log.md` — where
  Claude was wrong, what Lukas corrected, where the spec was unclear, what worked. Real
  incidents only, nothing smoothed over.
- **End of feature = end of thread.** Once the feature is pushed with CI green and the log
  entry is written, say so plainly and propose the next step as a new session (a session
  card with a self-contained brief). Specs, log and memory carry the context; the old
  thread is not continued.

## Reporting

Report in behaviour, test results and open decisions — not in code excerpts. Keep the
language plain, but **name the technical term** the first time a concept comes up (e.g.
"race condition", "check-then-act", "isolation level", "upsert"), so Lukas has the
vocabulary for interviews. Every report states:

- what behaves differently now, phrased against the acceptance criteria;
- gate results: which suites ran, pass/fail counts, CI status;
- open decisions and any deviation from spec or plan;
- **Needs human review:** every change touching security, authorization, data integrity,
  migrations or server-authoritative game logic — name the area and give a one-sentence
  reason why it is risky. Write "none" explicitly when there is none.

## Guardrails

- Actions that need Lukas's explicit yes (push, deploy, Terraform, AWS, deleting data or
  volumes, force operations, secrets) follow his global `~/.claude/CLAUDE.md`.
- `.claude/settings.json` is the committed copy of the harness-enforced deny/ask rules for
  this repo. App deploys run only through CI (GitHub OIDC); `terraform apply` in `infra/`
  runs only by Lukas.
- Never work around a denied or asked action — stop and ask instead.

## Architecture rules

- **Server-authoritative.** Target coordinates, names, and ranks must never appear in any client-facing response until the target is confirmed or the session is finished. Check every new endpoint and DTO against this.
- **Game rules live in the aggregate.** `PlaySession` is the aggregate root and enforces all invariants (guess budget, no guesses after completion, matching against unfound targets only). If a service method contains an `if` about game rules, it is in the wrong place — move it into the aggregate.
- **Value objects** (`GeoPoint`, `Distance`, `Score`) are immutable.
- **Packages by domain, not by layer:** `game`, `content`, `player`, `stats`. Never create top-level `controller`/`service`/`repository` packages.
- **Boring over clever.** No new dependencies or infrastructure without explicit justification. Deliberately excluded already: PostGIS, Redis, CQRS, event sourcing.

## Engineering rules

- **Tests verify behaviour, not implementation:** assert on observable outcomes (guess
  results, HTTP responses, persisted state), not on internal calls or private structure.
  Mock only at real boundaries.
- Integration tests use **Testcontainers with real Postgres — never H2**.
- Every schema change is a **new Flyway migration**; never edit an applied migration.
- All tunables (scoring constants, default bullseye radius, guess budget) are **named constants or config properties** — no inline magic numbers.
- **Conventional commits:** `feat:`, `fix:`, `test:`, `refactor:`, `chore:`, `docs:`.

## Commands

- Backend build + all tests: `./mvnw verify`
  - The Docker socket on this Mac belongs to OrbStack and Testcontainers doesn't discover it,
    so the integration test errors out. Until a `~/.testcontainers.properties` fixes it for
    good, prefix with `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock`.
- Frontend dev / tests: `npm run dev` / `npm test`
- Local dev stack in one terminal (Postgres + Spring Boot dev profile + `next dev` on :3000, Ctrl-C stops all): `scripts/dev.sh`
- Local stack in the production image: `docker compose up`
