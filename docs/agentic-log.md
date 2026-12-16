# Agentic log

One entry per feature built with the spec-driven workflow (CLAUDE.md). Real incidents only:
where the agent was wrong, what the human corrected, where the spec was unclear, what
worked. Written by Claude, checked by Lukas.

---

## 001 — Start today's session (2026-12-16)

**Outcome:** `POST /api/sessions` built in one pass through Specify → Clarify → Plan →
Tasks → Implement. 56 new backend tests (44 → 100), all gates green locally; manual check
against the Docker Compose stack.

### Where the agent was wrong

- **Reported a red baseline as green.** Before starting, Claude ran the full test suite in
  the background and read the exit code of the shell pipe (`… | tail; echo $?`), which was
  the exit code of `tail`, not of Maven. Docker wasn't running, so the integration test had
  actually failed. It came out only when the next database test failed. Fix in practice:
  gates are now run with the exit code captured directly from the build command.
- **Deviated from the approved plan without asking.** The plan listed JPA entities for
  player, session and guess. During implementation Claude used plain SQL (`JdbcClient`)
  for those instead, because the race-safe "insert if absent" has no JPA equivalent and the
  aggregate is rebuilt from rows anyway. The reasoning holds up, but it is a plan change and
  should have been raised before, not reported afterwards.
- **First status report was too dense.** After reading the project state, Claude answered
  with spec, ADR, infra, workflow and feature options in one message. Lukas said he felt
  unable to decide. Reports since then: one decision at a time, recommendation first.

### What Lukas corrected or sharpened

- **"Needs human review" was too abstract.** The plan said "data integrity: creating player
  and session" — Lukas couldn't tell what he was supposed to check. Reframed: for each
  risky area he gets the tested scenarios in plain language and asks "is a case missing?".
  That is now how review works in this project.
- Confirmed the resume behaviour (same player, same day → same session) and the five
  Clarify decisions, all as recommended.

### Where the spec was unclear or wrong

- **AC 9** first allowed any device id up to 64 characters (copied from the column size).
  Clarify tightened it to "must be a UUID", which is what the browser generates anyway.
- **AC 12** promised "playable via Swagger", but Swagger UI wasn't installed and its
  Spring Boot 4 support is unverified. Caught in the Plan step; the spec now says "over
  HTTP", Swagger becomes its own chore.
- **Found an inconsistency in existing game logic:** AC 11 defines "finished → 0 guesses
  remaining". The existing hit result, however, reports the leftover budget (e.g. 3) on the
  hit that finishes the game. Not touched in 001, since guessing is feature 002 — must be
  decided in 002's spec.

### Pre-existing defects surfaced

- **Test infrastructure bug from August:** the shared Postgres test container was declared
  so that JUnit stopped it after the first test class, while Spring reused the cached
  connection for the next one. Invisible while there was only one database test class; the
  comment claimed singleton behaviour the code didn't have. Fixed in its own commit.

### What worked

- **Mutation checks on the two risky tests.** The concurrency test was run against a naive
  "check, then insert" version (fails 5 of 5 runs with a duplicate-key error); the leak test
  against a response with an added `hints` field listing target names (fails). Both tests
  demonstrably catch the bug they exist for.
- **Clarify with recommendations** settled five edge cases in one round trip.
- **Exact field whitelist in the leak test:** any new response field fails the test with
  "needs a spec change", which turns "server-authoritative" into a mechanical check.
