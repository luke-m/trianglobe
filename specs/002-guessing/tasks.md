# 002 — Guessing and the end result: Tasks

**Status:** implemented 2026-12-18 · **Spec:** [spec.md](spec.md) · **Plan:** [plan.md](plan.md)

Each task starts with its failing tests, ends green, and is committed on its own
(conventional commit). ⚠ marks the tasks containing a "needs human review" area.

| # | Task | Tests first (in plain words) | ACs |
|---|---|---|---|
| T1 ⚠ | **Domain: remaining guesses (Q1), named exceptions** | Five straight hits → finished with 3 left. Eight misses → finished with 0 left. A guess on a finished session fails with "session finished". The start response for a session finished early now reports its leftover guesses (001 AC 11 test updated). | 7, 8 |
| T2 ⚠ | **Domain: score breakdown, reveal, history** | Breakdown for all found with 3 left (500 + 75 = 575), budget spent with 2 found (200 + 0), all found on guess 8 (500 + 0). Reveal before the end fails with "not finished"; after it lists all five targets, which guess found each, every guess, the breakdown. History lists each guess with its outcome; a hit names only the target it found. | 13, 14, 16 |
| T3 | **Content and player lookups:** puzzle by id with targets; player id for a device without creating one | Finds the puzzle of a session by id, targets in rank order. Unknown device → nothing found, no row written. | 11 |
| T4 ⚠ | **Session store:** lock own session, append guess, mark completed | Own session is found and locked; someone else's and a non-existent one are not. Appended guesses come back in order with their outcome; `guesses_used` follows. Completing writes `completed_at` and score together. | 5, 6, 10 |
| T5 ⚠ | **Use case "guess"** in one transaction | Hit and miss are stored; the finishing guess also stores completion; a guess on a finished session stores nothing. **Concurrency:** 8 simultaneous guesses on a fresh session → exactly 8 stored, seq 1–8, finished; 2 simultaneous guesses with 1 left → one accepted, one rejected, 8 stored. **Mutation check** without the row lock (must fail). | 5, 6, 8, 9 |
| T6 ⚠ | **Endpoint `POST /api/sessions/{id}/guesses`** + problem+json for 404/409 | HIT → 200 with name, rank, 100 points, seq, remaining, finished. MISS → 200 with whole-km distance, seq, remaining, finished. Repeat tap on a found target. 409 after the end. 404 for someone else's and for an unknown session, identical bodies. Unknown device → 404, no player created. 400 for missing/non-UUID device id, missing or out-of-range lat/lng, non-numeric session id. **Leak tests:** exact field whitelist per outcome and for error bodies; raw JSON contains no unfound target's name or coordinates. | 1–4, 8, 10–12 |
| T7 ⚠ | **Endpoint `GET /api/sessions/{id}/result`** | Finished → full reveal, total equals the stored score. Unfinished → 409, no target data in the body. Someone else's / unknown → 404. 400 cases as in T6. | 13–15 |
| T8 ⚠ | **History in `POST /api/sessions`** | Resume after three guesses → `guesses` with three entries in order, outcomes as played. Leak test: field whitelist updated (spec change from 002), raw JSON still has no unfound target. | 16 |
| T9 | **Manual check** against the Docker Compose stack: play a full round with curl / Swagger UI | — | all |
| T10 | **Gates and wrap-up:** full backend suite, frontend gates, push after your go, CI green; agentic log; final report; next session proposed | — | all |

## Order and stopping points

T1 → T10 in order. Implementation runs through without stopping per task; it stops early
only if something contradicts the spec or plan.

**Before T10 a decision from you is needed:** CI on main is red because GitHub's runner
hits Docker Hub's pull limit (429) on the Testcontainers images. I'll bring a proposal
with a recommendation once the code is done; pushing waits for your go anyway.
