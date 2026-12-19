#!/usr/bin/env bash
# Local dev stack in one terminal:
#   Postgres (Compose, :5432) → Spring Boot with the dev profile (:8080) → Next.js dev server (:3000).
# Open http://localhost:3000; the dev server proxies /api to :8080.
# Ctrl-C stops backend and frontend and stops the database container (its data volume stays).
set -euo pipefail
cd "$(dirname "$0")/.."

docker compose up -d --wait db

stopped=false
stop() {
  $stopped && return
  stopped=true
  echo
  echo "Stopping backend, frontend and database…"
  docker compose stop db >/dev/null 2>&1 || true
  # Every child (mvnw, its forked JVM, next dev) shares this script's process group.
  trap - INT TERM EXIT
  kill 0 2>/dev/null || true
}
trap stop INT TERM EXIT

(cd backend && ./mvnw -q spring-boot:run -Dspring-boot.run.profiles=dev 2>&1 | sed -l 's/^/[backend]  /') &
(cd frontend && npm run dev 2>&1 | sed -l 's/^/[frontend] /') &

echo "Starting… backend http://localhost:8080 · game http://localhost:3000 · Ctrl-C stops everything"
wait
