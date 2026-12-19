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
- **Verified live after all:** Lukas first skipped the optional step 7 (looking inside the
  instance), then ran it anyway: two containers, no host port for Postgres, the password
  not in the boot log, memory use and swap as expected. Still a gap: unlike 002, no
  mutation check. The race test went green straight away and was never seen failing
  against a check-then-act version.
- **Session hygiene:** this session first nested under the guardrails session. Lukas
  objected to ever-deeper nesting, so it was moved to top level. New features start as
  top-level sessions.
- **`terraform plan` failed** on an expired `aws login` session, not on the code.
  Re-login fixed it.

## 004 — Play today's puzzle on the globe (2026-12-18)

- **The manual check found what no test could.** All 48 frontend tests were green, but
  in the browser the rings were invisible: three-globe draws `pathStroke` in pixels, and
  1.2 px vanishes on a zoomed-out globe. Dashed rings didn't render at all. The 3D
  labels were too small to read. Fixed (2–3 px rings, larger labels), and the panel now
  states the last miss distance in text — a small addition beyond the spec, reported as
  a deviation. Lesson: jsdom can't see WebGL, so the hand check is a real gate, not a
  formality.
- **A hidden browser pane froze the render loop** and briefly looked like a bug; the
  scene graph (inspected via a temporary debug ref, removed again) showed the rings
  existed. Showing the pane fixed the screenshots.
- **Secure-context trap caught in planning:** `crypto.randomUUID()` only exists over
  HTTPS or on localhost; the live site runs on plain HTTP. The device id is built from
  `crypto.getRandomValues()` instead.
- **Agent picked assets for size, Lukas overruled for quality.** The agent swapped the
  1.5 MB Blue Marble texture for a 245 KB one and kept 1:110m borders; Lukas found both
  too coarse. Back to Blue Marble, borders at 1:50m via `world-atlas` + `topojson-client`
  (two new dependencies, approved, spec and plan amended first).
- **Lukas spotted a game-design flaw in the first playtest:** the exact miss-distance
  ring lets you triangulate the answer geometrically (two or three rings, or one ring
  through a suspected city). Kept in 004 as specified, parked as issue #11 — it touches
  SPEC §1's "triangulation hunt" idea and the scoring tuning.
- **Replay without deleting data:** for testing, Lukas asked for a reset script. The
  agent proposed a dev-only "New player" link instead (new device id = new player, no
  DB delete, absent from the production build); accepted.
- **Commit hygiene slips:** T5/T6 were committed in swapped order (the flow needs the
  globe to compile), and the HealthStatus deletion landed in the hook commit instead of
  the page commit because it was already staged. The agent also slid into English chat
  mid-thread; Lukas asked why — now pinned: chat in German, repo in English.
- **Issue list drift:** Lukas noticed #7 was still open although 2f54a76 had done it.
  Closed with a reference; issues are now reconciled at the start and end of every
  piece of work.
- **Lukas found 100 % CPU in Firefox** after the push. globe.gl redraws the WebGL scene
  every frame even when nothing moves. Fixed by pausing the loop when idle and resuming
  on input or new data. Two wrong turns on the way: OrbitControls emits `change` about
  once a second while idle, so listening to it never let the loop pause; and the first
  measurement was skewed by the preview pane's own screenshots. Neither the tests nor the
  manual check had looked at CPU — a performance check belongs in the hand check.
- **Rotation still felt sluggish to Lukas** next to maptap.gg (which turned out to run
  its own three.js tile globe, not globe.gl). Measured in the production build before
  changing anything: 17 fps, ~8,250 draw calls per frame — ten times the agent's own
  estimate of ~700, because globe.gl builds objects per polygon *part* (1,616 at 1:50m),
  not per country. All borders as one merged line object plus a pixel-ratio cap: 3 draw
  calls, 75 fps. The finer borders Lukas asked for had multiplied the cost; nobody had
  measured frame rate before the push.
- **Pre-existing, not from 004:** `npm audit` reports 4 advisories in dev tooling
  (vite, vitest, undici); production dependencies have none.

## 005 — End reveal and score breakdown (2026-12-19)

- **Lukas cut the scope in half at the spec stage.** The agent's first draft bundled
  reveal, score, emoji share text, clipboard copy over plain HTTP and mobile checks,
  with eight open questions. Lukas found it too much for one feature: the share text
  has no value before there are players, so it moved to M5 (#14). Mobile touch is no
  gate (players expected on desktop; #13 right after 005). Without copying, the HTTP
  clipboard workaround fell away, and Lukas asked for HTTPS soon instead of more
  workarounds (#15). Lesson: the SPEC §9 milestone list is a menu, not a bundle;
  propose the smallest feature first.
- **Jargon slipped into the tasks.** "Scene" (the pure data of what the globe draws)
  was used without a plain explanation; Lukas had to ask how T2 and T4 differ.
- **The agent broke its own spec and the hand check caught it.** The result list went
  above the globe, although the spec said below; on a normal window the list pushed
  the globe half off-screen. All tests were green, since none look at layout. Moved
  under the globe in a separate fix commit.
- **Test-first slip in T3:** the panel's test and component were written in the same
  step, so the test was never seen failing. T1, T2 and T4 were red first.
- **Hand check setup:** hitting cities by eye on the globe was unreliable, so two hits
  were sent to the local API from the page console as test data; the round was then
  finished through the UI. Performance measured with the reveal drawn: 0 WebGL draws
  in 3 s idle (loop paused), 76 fps and 29 draw calls per frame while rotating.
- **Found in passing, not fixed:** two of about ten desktop clicks on the globe sent
  no guess. Not investigated; noted on #13, whose own tap guard should cover it.
- **Lukas's own playtest found two things the agent's check missed.** (1) Every guess
  failed with "didn't go through": he played in the preview pane while the agent had
  already stopped the server and the database after its hand check (the console shows
  `ERR_CONNECTION_REFUSED`). Not a bug in the game; he asked for `scripts/dev.sh` to
  start the whole local stack in one go. (2) The result list under the globe made the
  page scroll, and the mouse wheel over the globe zooms instead. Spec amended (AC 5a,
  8a): full-screen layout without a scrollbar, list and score in a dialog over the
  globe that can be closed and reopened. The agent had measured frame rate and idle
  draws, but not how scrolling feels.
- **Testing split, Lukas's proposal:** the agent runs the automated suites and the
  measurable checks (performance, scrollbar at several window sizes, console errors);
  Lukas does the hands-on "how does it feel" testing.


## Chore #13 — Tap vs. pinch/drag on the globe (2026-12-19)

- **A plan decision trusted the library and was wrong.** 004 plan decision 5 relied on
  globe.gl's `onGlobeClick` to tell taps from drags and left it to a hand check. On
  phones a pinch or drag still sent a guess, and on desktop about 2 of 10 clicks sent
  nothing: the library acts on a hover state that only its render loop updates, and
  that loop pauses when idle since #12. Two of our own changes (render on demand,
  library click handling) interacted. Fixed with a pure tap guard, unit-tested first
  (14 tests seen red), plus a direct ray-cast of the tap point.
- **The brief's premise was wrong, caught by checking.** It said `next dev` listens on
  localhost only; `lsof` showed it on all interfaces. `scripts/dev.sh` is now explicitly
  localhost-only, with `--lan` as the opt-in for phone testing.
- **Measurable check:** in the production build, 8 of 8 clicks after the render loop had
  paused sent a guess; a drag and a click into space sent none. Lukas checked pinch,
  rotate and tap on his Android phone over Wi-Fi: works, no remarks.


## Feature 006 — Region hints instead of miss distance (2026-12-19)

- **The product direction changed during Clarify, and that was the right moment.** The
  first draft offered four distance variants for #11 (number only, ring for the latest
  miss, fuzzy band, server-side buckets); the agent recommended the fuzzy band. Lukas
  looked at Worldle and argued that on a visible globe any distance invites a ruler, and
  proposed hierarchical hints (country → region → continent) that reward geography
  knowledge instead. He also raised partial points for "right country" himself, while
  answering an unrelated question (Q7). Nothing had been built, so nothing was thrown
  away.
- **Thinking through one concrete case found a subtle rule.** Lukas's Dakar/Abidjan
  example showed that a hint must count unfound targets only; the agent added the row
  "Senegal after Dakar is found → Western Africa". For stale hint colours (Q14) the
  example showed that fading only the stale ones would leak which regions still hold a
  target; Lukas picked "keep as said" and parked fading/temporary hints as #32.
- **The agent committed with a red test.** A shell chain ran `mvn test | grep` and then
  `git commit`; grep succeeded, so the commit ran although one test (a point in Anadyr's
  estuary that the 1:50m data draws as sea) had failed. Caught in the output, fixed and
  amended before anything was pushed. Afterwards every run wrote its log to a file and
  checked the exit code before committing.
- **Antimeridian and poles: the hand-written TopoJSON decoder was wrong at first, found
  by a cross-check.** Natural Earth rings for Russia's Chukotka jump from 179° to -180°,
  and Antarctica's ring runs around the pole — both fine on a sphere, wrong on JTS's flat
  plane. A unit test caught Chukotka; a one-off comparison of 3,000 random points against
  d3-geo (the frontend's spherical library) caught 13 points deep in Antarctica. After
  unwrapping crossing rings and closing pole rings: 0 mismatches.
- **Plan deviation, small:** `GeoPoint` and `Distance` moved from `game` to `geography`,
  otherwise the two packages would have depended on each other (a package cycle). Not in
  the plan; done as part of the build-wiring commit.
- **Wording deviation, as in 005:** the spec's example "Paris — not found, right country
  +25" would need the frontend to know the 25; the panel says "not found, right country"
  and the score breakdown shows "1 city in the right country — 25 points" as sent.
- **Existing data:** the local database was migrated by V4 before the hand check (52 old
  misses back-filled as cold, sample cities got their countries) — a real run of the
  back-fill against V3 data, beyond the Testcontainers test.
- **Not measured: frame rate with fills.** The Browser pane throttled the page to about
  one frame per second even when shown, so no fps number. Draw calls with a continent, a
  region and a country filled: ~390 per frame (vs. ~8,000 for the old border polygons in
  #12, and 29 in the 005 reveal). Left to Lukas's feel test; the merged-mesh fallback
  from the plan is ready if it stutters.
- **Lukas's playtest after the first "done" changed the hint visuals four times.** Fills
  vanished on desert and flickered over Russia and East Africa (z-fighting); red read as
  "wrong"; one global stripe direction fanned out visibly from Iraq; stripes were too
  coarse; fills and labels hid the relief. See-through on hover was built and withdrawn
  the same day, because touch devices have no hover — the agent had flagged that gap
  only after building it. The concept question is now #33.
- **The page froze for 7 s on load; the agent's first diagnosis was wrong.** It blamed
  the finer triangulation from the flicker fix and measured only 73 ms in its own round
  (Africa only). Lukas's round included Europe, and therefore Russia. A benchmark per
  country showed resolution barely matters: Russia's mainland crosses ±180°, which sends
  globe.gl's triangulation down a spherical path of 3.5 s. Unwrapping the ring (the same
  fix the backend decoder needed for Chukotka) brought it to 0.15 s. Lesson: measure with
  the player's data before naming a cause.
- **The "?" in "Côte d'Ivoire" was not an encoding bug** but the globe's 3D label font,
  which has no accented Latin letters; globe labels drop accents (AC 14a).
