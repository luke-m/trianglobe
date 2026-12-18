# 003 — Production database

**Status:** implemented 2026-12-18 · **Milestone:** M1 · **Owner:** Lukas

## What

Production gets its database: Postgres runs as a second container next to the app on the
existing EC2 instance (ADR-002). On start the app migrates the empty database with Flyway.
A sample puzzle in code makes sure every day has a playable puzzle until the admin area
(M4) exists. After Lukas's `terraform apply`, a full round can be played on the public
address.

## Why

Since feature 001 the image in ECR needs a database, but the instance has none, so the
next deploy would break the live site. M1 is only done when it is "deployed and
demonstrable" (SPEC §9). Today it is playable locally only.

## Decisions already taken (2026-12-18, chat with Lukas)

- **Postgres container on the same instance** (decided in M1 planning, recorded now as
  ADR-002). No RDS, no extra instance.
- **Data lives on the instance's root disk and is lost on every deploy.** Every deploy
  replaces the instance (`user_data_replace_on_change`). That is accepted: there is no
  data worth keeping yet. A separate EBS volume that survives deploys is parked: it is
  due before M3, when accounts and streaks make data valuable.
- **Sample puzzle as code, not as a Flyway migration.** Puzzles belong to a date, and a
  migration runs once with a fixed date. Data in migrations would also land in every
  test database. Migrations stay for the schema.
- **One sample puzzle, the same every day.** It is the existing `DevSamplePuzzle`
  content. More sample puzzles can come later and are not part of this feature.
- **The 001 rule "the sample puzzle never runs in production" is lifted on purpose.** It
  becomes a config switch that production turns on until M4.

## Acceptance criteria

### Database on the instance

1. **Two containers:** on a fresh instance, a Postgres container and the app container run
   side by side. Both restart on their own after a crash or a reboot of the instance.
2. **Not reachable from outside:** Postgres publishes no port on the host. Only the app
   container reaches it, over a private Docker network. The security group is unchanged
   (80/443 in, nothing else).
3. **Secret handling:** the boot script generates a random database password on the
   instance at first boot and keeps it in a file readable only by root. It hands the
   password to both containers: Postgres creates its user with it, and the app logs in
   with it. The password exists in none of these: git, Terraform variables, Terraform
   state, EC2 user data, logs. No Parameter Store is needed. The database dies with the
   instance, so nobody outside the box ever needs the password.
4. **Schema on start:** the app starts against the empty database, Flyway applies all
   migrations, Hibernate's `validate` passes, and `GET /api/health` answers `200`. The
   app does not start without a working database, so a healthy answer proves the
   migration ran.
5. **Start order:** the app is started only once Postgres accepts connections. A cold
   boot comes up without manual steps.
6. **Fits in memory:** both containers run on the t3.micro (1 GiB RAM). The instance has
   a swap file. After a full round played (AC 12), neither container has been killed for
   lack of memory (no OOM kill).
7. **Same Postgres as in tests:** production runs the same Postgres major version (16)
   and image source as Testcontainers and Compose.

### Sample puzzle

8. **Switch on → puzzle today and tomorrow:** with
   `trianglobe.content.sample-puzzle.enabled=true`, after startup a published sample
   puzzle exists for today and for tomorrow (Europe/Berlin). Tomorrow is created ahead,
   so at midnight there is never a moment without a puzzle.
9. **Daily top-up:** a scheduled job (`@Scheduled`) does the same once a day. After a day
   turnover without a restart, today and tomorrow again both have a puzzle.
10. **Never overwrites:** if a puzzle already exists for a date, it is left untouched. It
    is not changed and no second one is created. Running the job twice, or starting the
    app and running the job at the same moment, leaves exactly one puzzle per date
    (idempotent).
11. **Switch off → nothing:** without the property, or with `false`, no puzzle is created.
    Off is the default. Production and the `dev` profile turn it on explicitly.
12. **Content unchanged:** the sample puzzle has the same question, five targets, ranks
    and bullseye radius as today's `DevSamplePuzzle`. Local play with
    `docker compose up` works as before.

### Deployed and playable

13. **Playable live:** after Lukas's `terraform apply`, on the public address:
    `GET /api/health` answers `200`, `POST /api/sessions` returns the sample puzzle's
    question, and a full round (guesses until finished, then the result endpoint) can be
    played. A step-by-step guide (`smoke-test.md` in this folder) lists the exact `curl`
    requests and what each answer should look like.
14. **Redeploy recovers on its own:** after an instance replacement, the empty database is
    rebuilt by Flyway and the seed. The site is playable again with no manual step.

### Acceptance by Lukas

17. **Manual acceptance test:** Lukas runs `smoke-test.md` himself against the live site
    and signs it off. Date and result are recorded in this file. Without this sign-off
    the feature is not done (user acceptance test, UAT).

### Documentation

15. **ADR-002** (`docs/adr/002-postgres-container-on-ec2.md`) records the decision: context,
    options (RDS, Postgres installed directly on the instance, container), why the
    container won, the accepted data loss on deploy, and when the EBS volume becomes due.
16. **README and SPEC:** README describes the production setup and the data-loss
    limitation. The SPEC §4 deploy row names the decided setup.

## Out of scope (parked)

- Separate EBS volume so data survives a deploy: **due before M3**.
- Backups (snapshots, `pg_dump`): only useful once data is kept (same point as the volume).
- More than one sample puzzle, rotating by date.
- Deploys without replacing the instance, zero-downtime deploys.
- Remote Terraform state (S3 backend).
- SPEC/README still say Spring Boot 3.x: separate docs chore.
- AWS Free plan expires 2027-01-18. The upgrade to a paid plan is Lukas's action in the
  AWS console, not part of this feature, but the live site depends on it.

## Clarifications (2026-12-18)

- **Q1 — Database password:** generated on the instance at first boot, never leaves it
  (AC 3). Rejected: SSM Parameter Store (the value would sit in Terraform state) and
  Terraform `random_password` in user data (readable in the user data).
- **Q2 — Who checks the live site:** Lukas, by hand, with the guide (AC 13, AC 17).
- **Q3 — Definition of done:** code done, all gates and CI green, Lukas's `terraform
  apply`, his signed-off manual test (AC 17).
- **Q4 — Health check with the database:** no change in this feature. A failed database
  stops the start anyway; monitoring belongs to M5 hardening.
- **Daily job vs. alternatives:** the daily top-up (AC 9) is a Spring `@Scheduled` method
  inside the running app: a timer thread and one query a day, with no extra process,
  instance or cost. Rejected: falling back to the newest puzzle when today has none,
  because it changes the game's read path and must be removed again in M4. Also
  rejected: seeding a year ahead at startup, which works but runs out silently.

## Acceptance sign-off

Everything works as expected. I skipped the optional 7th step.

*Addendum (2026-12-18, recorded by Claude on Lukas's report):* step 7 done afterwards as
well: two containers, password not in the boot log, memory use checked. All as expected.
