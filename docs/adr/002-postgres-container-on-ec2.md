# ADR 002: Production Postgres as a container on the app's EC2 instance

**Status:** accepted (decided 2026-08 in M1 planning, confirmed and recorded 2026-12-18 with
feature 003)

**Context:** Since feature 001 the app needs Postgres, and production had none: the next
deploy would have broken the live site. Hosting is a single t3.micro (1 GiB RAM) chosen for
cost ([ADR 001](001-single-ec2-over-fargate.md)). The AWS account runs on credits, so
cost matters more than availability. Every deploy replaces the instance
(`user_data_replace_on_change`). There is no data worth keeping yet: no accounts, no
streaks, no authored content.

**Decision:** Postgres runs as a second Docker container on the same instance, in a
private Docker network with no port on the host. Its data lives in a Docker volume on the
root disk and **is lost on every deploy**. That is accepted until data has value. The
boot script generates the database password on the instance. The password never leaves
the instance: it is not in git, Terraform state or user data. Flyway rebuilds the schema
on start. A sample puzzle in code (`content.SamplePuzzle`, behind a config switch) keeps
the site playable until the admin area exists (M4).

**Why:**

- **Cost:** no new AWS resource at all. Postgres idles at about 36 MB and fits next to
  the JVM with a 1 GiB swap file.
- **Same thing everywhere:** the same Postgres image (16, public ECR mirror) runs in
  Testcontainers, Compose and production.
- **Small surface:** the database cannot be reached from outside the instance, and its
  only secret exists only on the instance.

**Rejected:**

- **RDS (managed Postgres):** backups, patching and a disk that survives deploys for free
  in engineering effort. But it costs about $15/month once credits or the free tier run
  out, which is three times the whole stack's budget alert. Revisit together with
  Fargate (ADR 001) when real users arrive. Migration is cheap: `pg_dump`/restore and a
  different datasource URL.
- **Postgres installed directly on the instance (dnf):** no container overhead. But
  production would differ from tests and Compose (version and configuration), and the
  setup would be more script work.
- **Data as a Flyway migration (for the sample puzzle):** puzzles belong to a date, and a
  migration runs once. The data would also land in every test database.

**Consequences and follow-ups:**

- **Due before M3:** a separate EBS volume for the Postgres data that survives instance
  replacement. From then on, also backups (snapshots or `pg_dump`). Accounts and streaks
  must not disappear with a deploy.
- **During M4:** production switches the sample puzzle off once real puzzles are authored.
- **Downtime:** a deploy means a few minutes of downtime (new instance, image pulls).
  Accepted for v1.
