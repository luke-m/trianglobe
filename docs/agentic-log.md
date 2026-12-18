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

## Chore — Swagger UI / OpenAPI docs (2026-12-16)

- **Compatibility checked at the source, not from memory:** springdoc's FAQ matrix maps
  Spring Boot 4.1.x to springdoc 3.1–3.2; cross-checked against the parent POMs on Maven
  Central (3.2.0 is built on Boot 4.1.2, 3.2.1+ already on 4.2). A web summary alone had
  given the matrix only as a paraphrase.
- **Lukas corrected the agent's recommendation:** the agent recommended exposing Swagger UI
  in production ("the API is public anyway"). Lukas pushed back: a click-to-write console on
  an API without auth or rate limiting invites abuse. Now dev-profile only, with a test that
  production serves neither the document nor the UI. The underlying gap (no rate limit on
  session creation) belongs in the M3 spec.
- **Report UI mismatch:** the agent pointed to a question "in the box"; Lukas didn't see any
  box. Open questions now go into the message text itself.

## 002 — Guessing and the end result (2026-12-18)

**Outcome:** `POST /api/sessions/{id}/guesses`, `GET /api/sessions/{id}/result` and the
guess history in `POST /api/sessions`, through Specify → Clarify → Plan → Tasks →
Implement. 62 new backend tests (104 → 166), all gates green locally, a full round played
by hand against the Docker Compose stack. CI fixed on the way (Docker Hub rate limit).

### Where the agent was wrong

- **Over-engineered recommendation (Q1).** The agent recommended that a finished session
  always report 0 guesses remaining, for "one single truth". Lukas pointed out this needs
  an extra special case for no benefit: leftover guesses stay leftover, and "finished" is
  its own fact derived from the guesses. His version removed code (a special case in
  `guessesRemaining()`); the agent's would have added one to the hit result, which
  already reported the leftover budget.
- **"Needs human review" without anything to review.** The final report named the risky
  areas and pointed to the plan. Lukas asked what exactly he was supposed to check — the
  agreed format from 001 (scenarios in plain words, "is a case missing?") had been skipped.
  Delivered afterwards.
- **Lernbuch filled with the wrong things.** Asked to record Defense in Depth, the agent
  also added general web topics (404 vs 403, API design). Lukas: the Lernbuch is about
  developing with an AI assistant; web topics only when he asked. Restructured.
- **Small test-side slips, caught by the tests themselves:** a helper that couldn't read
  NULL columns, and a problem+json whitelist that expected a `type` field Spring omits by
  default.

### What Lukas corrected or sharpened

- Q1 as above. Q2 (row lock) confirmed after he restated it in his own words.
- **Plan review: "GET after PUT?"** Lukas asked whether the client should reload the
  session after each guess, his usual pattern for interactive apps, because of two tabs.
  Outcome: the guess response already is the post-guess state, computed under the lock;
  it now also carries `seq`, so a stale tab can detect a gap and reload. Spec changed
  before code.
- Parked his idea: unfinished sessions from earlier days stay playable, with a "continue
  yesterday's puzzle?" hint later.
- Raised AI safety mid-feature (agent working unattended in auto mode). Outcome: technical
  guardrails (deny rules, least privilege) as a separate chore, not only text rules.

### Where the spec was unclear or wrong

- The 001 inconsistency (finished = 0 remaining vs. leftover budget) was decided here and
  001 AC 11 amended.
- Rate limiting is required by SPEC §7 for the guess endpoint; consciously moved to M3 and
  recorded as a deviation.

### What worked

- **Mutation check on the row lock:** without `FOR UPDATE` the concurrency tests failed
  10 of 10 runs with a duplicate seq.
- **Ownership inside the lock query** (`WHERE id = ? AND player_id = ?`): "foreign" and
  "missing" cannot be answered differently; a test compares both 404 bodies.
- **CI 429:** log read first, then a fix without a new secret (Postgres from the AWS public
  mirror, Ryuk off on the throwaway runner) instead of rerunning.

## Chore — Guardrails for AI agents (2026-12-18)

Defense in depth for an agent working in auto mode: least privilege first, then
harness-enforced deny/ask rules (user level + committed copy in `.claude/settings.json`),
then GitHub branch protection on `main`, with `CLAUDE.md` text rules as the soft last layer.

- **The agent opened the hole it was meant to close.** It turned on branch protection via
  `gh api` with Lukas's admin login. Lukas asked: if you can turn it on, can you turn it
  off? Yes — without any prompt. Checking that, the agent found a second gap: `git push
  origin +main` is a force push the deny patterns did not match. Together they would have
  defeated the protection. Fixed: `gh api` and `gh repo edit` on ask, `gh repo delete` and
  `git push * +*` on deny. The real fix (an agent token without the Administration
  permission) is parked. Lesson: check whether the agent can remove a guardrail with its
  own rights.
- **Rules too strict at first.** The first draft denied `rm -rf`, volume deletion and
  `git reset --hard`. Lukas pushed back: sometimes needed, a prompt is enough. Right — a
  hard deny pushes an agent to less visible workarounds (`find -delete`). Now deny only for
  what an agent never needs (force push, `terraform destroy`, `aws` CLI, reading secrets).
- **Project vs. person.** The agent proposed the agents' AWS roles as Terraform in this
  repo. Lukas: guardrails are not project-specific. Rules moved to his user settings,
  AWS roles belong to the account, not to Trianglobe's infrastructure code.
- **AWS check (read-only, no secrets printed):** found a long-lived access key of the admin
  user in a plaintext backup file, unused for 152 days since the switch to `aws login`.
  Lukas first questioned deleting it (the user has MFA). Point that settled it: MFA guards
  the sign-in, not the key. Deactivated by Lukas, then deleted by him.
- **Reporting:** the agent first only listed rules; Lukas needed the "why" for AWS options
  and the access key before deciding. Every rule was approved line by line before it took
  effect. The ask prompt was confirmed to fire in auto mode on the real push.
- **CI skips docs-only commits** (`paths-ignore`), Lukas's suggestion; this entry's commit
  is the first test of it.

## 003 — Production database (2026-12-18)

Postgres as a container on the EC2 instance (ADR-002), sample puzzle in production, live
site playable end to end. Lukas ran `terraform apply` and the manual smoke test himself.

- **ADR-002 was "decided" for four months but never written.** It was agreed in M1
  planning (2026-08) and lived only in memory notes. Recorded now, together with the
  options that were rejected.
- **The agent over-built at first.** It presented a separate EBS volume as required
  ("every deploy wipes the data"). Lukas asked whether it was needed at all: there is no
  data worth keeping. Right: the volume is parked, due before M3, and the data loss on
  deploy is documented as a known limitation.
- **Lukas's "data as code" idea shaped the seed.** Refined together: a seeder in code, not
  a Flyway migration (puzzles are date-bound; migrations run once and land in test
  databases). Thinking it through turned up a gap in the 001 seeder: it ran only at
  startup, so a server running past midnight would have had no puzzle. Fixed by seeding
  today **and** tomorrow, plus a daily `@Scheduled` top-up.
- **"Cron jobs feel like overhead."** Lukas weighed a cron job against switching off the
  day boundary. Clarified: `@Scheduled` is a timer thread in the running app, not a
  process or a machine. The alternative (fall back to the newest puzzle) would have
  changed the game's read path and needed undoing in M4.
- **Manual acceptance as an AC was Lukas's idea** (AC 17, user acceptance test): he runs
  the smoke test himself, and the feature is done only with his sign-off.
- **Mental model corrected:** Lukas pictured the database creating the password and
  reporting it to the app. Actually the boot script generates it and hands it to both.
  His core point held: it never leaves the instance, so no Parameter Store is needed.
- **The smoke guide nearly shipped two bad checks.** `grep -ci password` on the boot log
  would have failed, because `docker login` prints a warning containing "password". And
  "cat app.env" for debugging would have printed the secret. Both were caught in
  self-review before handover. The guide also used `curl -i`, which does not combine with
  `jq`: Lukas found the raw JSON hard to read.
- **Jargon in the report:** "prod-like start" was unclear to Lukas and needed a follow-up
  explanation (same image, no profile, env file only, empty database). Lesson: say what
  was simulated and why, not just the label.
- **Someone else's running stack:** a local Compose stack the agent had not started was
  already running. The agent ran its checks in a separate Compose project on other ports
  instead of recreating it. Leftover test volumes wait for Lukas's yes to delete.
- **Not verified live:** Lukas skipped the optional step 7 (looking inside the instance).
  "No host port", "password only in root-only files" and "no OOM kill" were verified
  only by running the boot script locally, not on the real instance. Also, unlike 002,
  no mutation check: the race test went green straight away and was never seen failing
  against a check-then-act version.
- **Session hygiene:** this session first nested under the guardrails session. Lukas
  objected to ever-deeper nesting, so it was moved to top level. New features start as
  top-level sessions.
- **`terraform plan` failed** on an expired `aws login` session, not on the code.
  Re-login fixed it.
