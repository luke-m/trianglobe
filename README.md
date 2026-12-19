# Trianglobe

*Find the five. Solve the sphere.*

[![CI](https://github.com/luke-m/trianglobe/actions/workflows/ci.yml/badge.svg)](https://github.com/luke-m/trianglobe/actions/workflows/ci.yml)

A daily geography puzzle: one trivia question defines five hidden cities on a 3D globe.
Tap to find them — misses tell you only the distance to the closest unfound target.

**Live:** http://63.180.155.186 · **Spec:** [docs/SPEC.md](docs/SPEC.md) · **Decisions:** [docs/adr/](docs/adr/)

**Stack:** Java 21 · Spring Boot · PostgreSQL · React + TypeScript + Next.js (static export) + Tailwind ·
Docker · GitHub Actions · AWS (EC2, ECR, IAM/OIDC) via Terraform

> **Status: M1 — domain core.** A full round is playable over the HTTP API, locally and
> in production (one sample puzzle until the admin area exists); the globe frontend lands
> in M2 (see [SPEC §9](docs/SPEC.md) for the milestone plan).

## Local development

```bash
# Everything in one terminal: Postgres, backend (dev profile) and frontend dev server.
# Play at http://localhost:3000; Ctrl-C stops all three (the database volume stays).
scripts/dev.sh

# Or one by one — backend (http://localhost:8080), needs the Compose Postgres running;
# the dev profile creates a sample puzzle for today and tomorrow
docker compose up -d db
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Frontend dev server (http://localhost:3000, proxies /api to :8080)
cd frontend && npm install && npm run dev

# Full stack in the production image, with the dev sample puzzle (http://localhost:8080)
docker compose up --build

# Play a round: start (or resume) today's session, guess, and get the result
DEVICE=$(uuidgen)
curl -i -X POST localhost:8080/api/sessions -H "X-Device-Id: $DEVICE"
curl -i -X POST localhost:8080/api/sessions/<sessionId>/guesses -H "X-Device-Id: $DEVICE" \
  -H 'Content-Type: application/json' -d '{"lat": 48.85, "lng": 2.35}'
curl -i localhost:8080/api/sessions/<sessionId>/result -H "X-Device-Id: $DEVICE"  # once finished
```

Tests: `./mvnw verify` (backend) · `npm test` (frontend)

### Playing on a phone against this Mac

`scripts/dev.sh` keeps the game on this Mac only. Two ways to reach it from a phone:

- **Same Wi-Fi (Android and iPhone):** `scripts/dev.sh --lan` opens the dev server to the
  local network and prints `http://<Mac's LAN IP>:3000` — type that on the phone. macOS may
  ask once to allow incoming connections for `node`. For a production-like check, build
  the jar and run the `prod-build` launch config instead: `http://<Mac's LAN IP>:8081`.
  Plain HTTP on a LAN address is no secure context, the same as the live site today.
- **USB, Android (with DevTools for the phone's tab):** turn on *Developer options → USB
  debugging* on the phone, plug it in, and open `chrome://inspect/#devices` in Chrome on the
  Mac. Under *Port forwarding* add `3000` → `localhost:3000` and tick *Enable port
  forwarding*. The phone's Chrome then opens `http://localhost:3000` (plain `scripts/dev.sh`
  is enough), and *inspect* next to its tab gives console, network and event logs.
- **iPhone:** no port forwarding; open the page the Wi-Fi way and, for a console, turn on
  *Settings → Safari → Advanced → Web Inspector* and use Safari's *Develop* menu on the Mac.

**API docs:** with the `dev` profile (both commands above), Swagger UI is at
http://localhost:8080/swagger-ui.html and the OpenAPI document at `/v3/api-docs`.
"Try it out" sends real requests to the running app and writes to its database.
Both are **off in production** — decided 2026-12-16: the API has no authentication or
rate limiting yet, so production should not advertise a click-to-write console.
Revisit once JWT and rate limiting land (M3).

## Architecture, briefly

One production container: the Next.js static export is baked into the Spring Boot jar's static
resources at image build time (multi-stage [Dockerfile](Dockerfile)) — one origin, no CORS,
one deploy unit. CI tests every push; on `main` it also pushes the image to ECR,
authenticating via **GitHub OIDC** — no long-lived AWS keys exist anywhere. Hosting is a
single EC2 micro instance behind an Elastic IP, chosen deliberately over Fargate/ALB for
cost at zero users ([ADR 001](docs/adr/001-single-ec2-over-fargate.md)); shell access is
SSM-only (no port 22). A $5/month AWS budget alert guards the bill. Postgres runs as a
second container on the same instance, reachable only from the app
([ADR 002](docs/adr/002-postgres-container-on-ec2.md)).

## Deployment

Infrastructure is Terraform in [infra/](infra/) (17 resources: ECR, OIDC provider + CI
role, EC2 + instance role, security group, EIP, budget alert).

```bash
cd infra
cp terraform.tfvars.example terraform.tfvars   # fill in alert_email
terraform init && terraform apply              # prints app_url + ci_role_arn

# once, so CI may push images:
gh variable set AWS_ROLE_ARN --body "$(terraform output -raw ci_role_arn)"
```

Redeploy after a new image lands in ECR (any push to `main`):

```bash
terraform apply -replace=aws_instance.app      # fresh instance pulls :latest on boot
```

**What a fresh instance does on boot** ([user_data.sh.tftpl](infra/user_data.sh.tftpl)):
adds a 1 GiB swap file, generates a random database password that never leaves the
instance, starts Postgres in a private Docker network (no host port), waits until it accepts
connections, then starts the app. Flyway builds the schema; the sample puzzle switch
(`TRIANGLOBE_CONTENT_SAMPLEPUZZLE_ENABLED`) makes today and tomorrow playable.

> **Known limitation:** the database lives on the instance's root disk, so **every
> redeploy starts with an empty database**. Deliberate while there is no data worth
> keeping; a separate volume is due before M3 ([ADR 002](docs/adr/002-postgres-container-on-ec2.md)).

Tear it all down anytime: `terraform destroy`.
