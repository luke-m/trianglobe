# 001 — Start today's session: Tasks

**Status:** implemented 2026-12-16 · **Spec:** [spec.md](spec.md) · **Plan:** [plan.md](plan.md)

Each task starts with its failing tests, ends green, and is committed on its own
(conventional commit). ⚠ marks the tasks containing a "needs human review" area.

| # | Task | Tests first (in plain words) | ACs |
|---|---|---|---|
| T1 | **ADR-003:** domain and persistence are separate classes; the session gets a snapshot of the targets, no database link to them | — (document) | — |
| T2 ⚠ | **Domain:** rebuild a `PlaySession` from stored guesses; ask it how many guesses remain | A rebuilt session behaves exactly like the original — fresh; half played; finished by using all 8 guesses; finished by finding all 5. A rebuilt finished session refuses further guesses. Guesses remaining: 8 → 5 → 0. | 1, 5, 11 |
| T3 | **"Today" in Berlin:** clock bean, zone as a config property | At 23:59 Berlin it is still yesterday, at 00:00 it is today — with the JVM running in UTC. | 7 |
| T4 | **Content persistence:** puzzle and target entities, "published puzzle for date X" | Finds the published puzzle for the date; ignores DRAFT and SCHEDULED; ignores other dates; returns the targets in rank order. Startup schema validation passes against the V1 tables. | 8, 10 |
| T5 ⚠ | **Player persistence:** create-if-missing by device id | Unknown device → one new player. Known device → the same player, nothing new. Two simultaneous calls for a new device → exactly one player, both get its id. | 4, 6 |
| T6 ⚠ | **Session persistence:** session and guess entities, create-if-missing session, mapping to and from the aggregate | First call → one session row, 0 guesses, not completed. Second call → same row. Two simultaneous calls → exactly one row, same id for both. Stored guesses come back as a session that behaves like the original (the four T2 cases, now through the database). | 2, 5, 6, 11 |
| T7 | **Use case:** check the device id, find today's puzzle, and only then write — all in one transaction | No puzzle today → no player and no session written, even for a new device. | 8 |
| T8 ⚠ | **Endpoint:** `POST /api/sessions`, response type, errors as problem+json | New player → 201 with question, budget 8, remaining 8, 5 targets, radius. Same player again → 200, same session. Finished today → 200, marked completed, 0 remaining. No puzzle / draft / scheduled → 404 problem+json. Missing or non-UUID device id → 400 problem+json. **Leak test:** the raw JSON contains none of the target names, ranks or coordinates. Day boundary end-to-end with a fixed clock. | 1, 3, 4, 5, 7, 8, 9, 10, 11 |
| T9 ⚠ | **Local sample puzzle:** seeder under the `dev` profile; Docker Compose runs with `dev` | Without `dev`: startup creates no puzzle. With `dev` and no puzzle today: exactly one published puzzle for today. With `dev` and a puzzle already there: nothing added. Manual check: start the stack and play the endpoint with curl. | 12 |
| T10 | **Gates and wrap-up:** full backend suite, frontend gates, push, CI green; entry in `docs/agentic-log.md`; final report | — | all |

## Order and stopping points

T1 → T10 in order; each builds on the one before. Implementation runs through without
stopping per task. It stops early only if something contradicts the spec or plan — then the
spec changes first.

Pushing (T10) waits for your go, so you see the final report before anything reaches
GitHub.
