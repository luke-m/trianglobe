# 003 — Production database: Tasks

**Status:** implemented 2026-12-18 · **Spec:** [spec.md](spec.md) · **Plan:** [plan.md](plan.md)

Each task starts with its failing tests where code is involved, ends green, and is
committed on its own (conventional commit). ⚠ marks the tasks containing a "needs human
review" area.

| # | Task | Tests first (in plain words) | ACs |
|---|---|---|---|
| T1 ⚠ | **Sample puzzle behind a switch:** `DevSamplePuzzle` → `SamplePuzzle`, property instead of the `dev` profile; default off, `dev` profile on | Switch off or missing → the seeder is not part of the app, no puzzle is created. Switch on → the seeder exists. Started with the `dev` profile → switch is on. Content check: question, five targets with names, ranks and coordinates, and the bullseye radius exactly as before. | 11, 12 |
| T2 ⚠ | **Today and tomorrow, without duplicates:** `ensureTodayAndTomorrow()` with `insert … on conflict (date) do nothing`, targets only for a newly created puzzle | Empty database → published puzzles for today and tomorrow (Berlin), five targets each. An existing puzzle for today (even a draft) stays unchanged; only tomorrow is added. Run twice → still two puzzles. **Race:** two runs started at the same time → exactly one puzzle per date, no error. | 8, 10 |
| T3 | **Daily job:** `@EnableScheduling`, `@Scheduled` with cron as a property (default 03:00 Europe/Berlin) | Clock at 23:59 Berlin, run → today and tomorrow exist. Clock moved to 00:01 the next day, run → the new tomorrow exists as well, three puzzles in total, the old ones untouched. The cron property exists and is read from configuration (no number in the code). | 9 |
| T4 | **Same Postgres everywhere:** Compose pulls `public.ecr.aws/docker/library/postgres:16-alpine` | `docker compose up --build` starts, the sample puzzle can be played locally as before (manual check, curl). | 7, 12 |
| T5 ⚠ | **Boot script:** swap 1 GiB, Docker network, password into root-only env files, Postgres without a port and with small memory settings, wait loop with timeout, app with `--env-file` and switch on | No automated test possible (see plan, risks). Checks: `terraform fmt -check`, `terraform validate`, `bash -n` on a rendered copy; a read-through against AC 1–6 and AC 3's list (no password in output, arguments or user data). | 1–6, 14 |
| T6 | **Docs:** ADR-002, README (status, deployment, data-loss note), SPEC §4 deploy row, `smoke-test.md` (step-by-step guide with the exact `curl` commands and expected answers) | — | 13, 15, 16 |
| T7 | **Gates and push:** `./mvnw verify`, frontend typecheck/lint/tests/build; push after your yes; CI green, so the new image is in ECR | — | all |
| T8 | **Your part:** `terraform plan` (expected: the instance and the EIP association are replaced, nothing else) and `terraform apply`; then your test run with `smoke-test.md` and the sign-off in the spec | — | 13, 14, 17 |
| T9 | **Wrap-up:** agentic log, memory, final report; propose the next session | — | — |

## Order and stopping points

I run T1 → T7 in order without stopping after each task. I stop early only if something
contradicts the spec or plan.

**Stops that need you:**
- before the push in T7 (your yes);
- T8 is entirely yours (`terraform apply` and the test run). I wait for your sign-off and
  then do T9.
