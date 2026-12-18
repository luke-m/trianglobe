# 003 — Production database: plan

**Status:** implemented 2026-12-18 · Spec: [spec.md](spec.md) (approved 2026-12-18)

## Approach in one paragraph

The whole infrastructure change sits in the instance's boot script
(`infra/user_data.sh.tftpl`). Terraform gets **no new resources**: no IAM change, no
volume, no parameter. The script creates a swap file, a private Docker network and a
random password. It then starts Postgres, waits until Postgres accepts connections, and
starts the app with the database credentials and the sample-puzzle switch. On the Java
side, `DevSamplePuzzle` becomes `SamplePuzzle`: it is switched by a property instead of
the `dev` profile, it seeds today and tomorrow, it runs at startup and once a day, and it
writes with an insert that cannot create duplicates.

## Affected areas

| Area | Change |
|---|---|
| `content` (Java) | `DevSamplePuzzle` → `SamplePuzzle`: `@ConditionalOnBooleanProperty("trianglobe.content.sample-puzzle.enabled")` instead of `@Profile("dev")`; `ensureTodayAndTomorrow()` runs at startup (`ApplicationRunner`) and via `@Scheduled(cron = …, zone = Europe/Berlin)` |
| `content` (Java) | Writing: `insert … on conflict (date) do nothing returning id` via `JdbcClient`, then insert the targets only if a row was created. This is an **upsert-style insert**. It replaces today's **check-then-act** (`existsByDate`, then `save`), which can create two puzzles when two calls race (two runs at once → unique violation and a failed start). Same pattern as player creation in 001. |
| App config | `@EnableScheduling` (new, there is no scheduler yet). In `application.properties`: switch default `false`, cron as a named property (`trianglobe.content.sample-puzzle.cron`, default daily 03:00). The time does not matter, because tomorrow already exists. `application-dev.properties`: switch `true`. |
| `infra/user_data.sh.tftpl` | Swap 1 GiB; `docker network create`; password from `/dev/urandom` into two root-only env files (`chmod 600`); Postgres container; wait loop with `pg_isready` and a timeout; app container with `--env-file` and `TRIANGLOBE_CONTENT_SAMPLEPUZZLE_ENABLED=true` |
| `docker-compose.yml` | Postgres image from `public.ecr.aws/docker/library/postgres:16-alpine`, the same source as Testcontainers and production (AC 7) |
| Docs | `docs/adr/002-postgres-container-on-ec2.md`, README (status line, Deployment section, data-loss note), SPEC §4 deploy row, `specs/003-…/smoke-test.md` |

No migration, no API or DTO change, no change to the game aggregate.

## Details worth knowing

- **Password handling (AC 3).** The password goes through `--env-file`, not `-e`. Values
  given with `-e` appear in the process list (`ps`) and could end up in
  `cloud-init-output.log`. The script never prints the password. Postgres's own data stays
  in a named Docker volume on the root disk: it survives a reboot and dies with the
  instance, as decided.
- **Network (AC 2).** Postgres runs without `-p`. It is only reachable inside the Docker
  network `trianglobe`, where the app finds it by the container name (`trianglobe-db`).
  The security group stays unchanged.
- **Memory (AC 6).** Postgres runs with small settings (`shared_buffers=32MB`,
  `max_connections=20`; the app's connection pool uses 10). The JVM keeps its default
  (25% of RAM ≈ 256 MB heap). Measured in M1: Spring about 190–250 MB, Postgres about
  36 MB when idle. The 1 GiB swap file catches peaks.
- **Start order (AC 5).** On first boot, the script waits until `pg_isready` answers.
  After a reboot, Docker starts both containers at the same time. If the app is faster,
  its start fails at Flyway, Docker restarts it (`--restart always`), and the next try
  works. That is accepted: a few seconds of retries instead of more orchestration.
- **Tests with time (AC 8–9).** The existing `MutableClock` pins "now" to 23:59 and then
  00:01 Berlin time. The test calls the job method directly. It does not wait for the
  timer: we test behaviour, not Spring's scheduler.
- **Race (AC 10).** One test starts two runs at the same time (two threads) and asserts
  exactly one puzzle per date.

## Rollout (order matters)

1. Commits on `main`, local gates green (`./mvnw verify`, frontend gates; `terraform fmt
   -check` and `terraform validate` locally, both read-only).
2. Push after your yes → CI green → CI pushes the new image as `:latest` to ECR.
3. **You** run `terraform plan`: expected is **one** replacement (`aws_instance.app`,
   because of the changed user data) plus the new EIP association, nothing else. Then
   `terraform apply`. The site is down for a few minutes (new instance: install Docker,
   pull images).
4. **You** run `smoke-test.md` (AC 13, AC 17). If it is green, sign off in the spec.
   Then the agentic log entry.

**Rollback:** `image_tag` already exists as a variable. `terraform apply
-var image_tag=<old commit sha>` brings back an older image. An old boot script needs
`git checkout` of the old commit in `infra/`.

## Risks

- **The boot script cannot be tested in CI.** Unit and integration tests cover only the
  Java side. Local checks: `terraform validate`, plus `bash -n` on a rendered copy of the
  script. ShellCheck is not installed. Installing it via Homebrew would be a new tool on
  your Mac, so I only do that with your yes. The real proof is the first apply and your
  smoke test. If the boot fails, the log is in `/var/log/cloud-init-output.log`; you reach
  the instance through SSM.
- **Memory on the t3.micro** is tight, but the M1 measurement says it fits. If not: lower
  the JVM heap with `-XX:MaxRAMPercentage`.
- **AWS Free plan expires 2027-01-18** (outside this feature, see spec).

## Needs human review (once implemented)

- **Security:** password generation and passing in the boot script (AC 3); Postgres
  without a port to the outside (AC 2).
- **Data integrity:** the sample puzzle now runs in production and writes with
  `on conflict do nothing` (AC 10).
