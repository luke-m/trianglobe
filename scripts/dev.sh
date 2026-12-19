#!/usr/bin/env bash
# Local dev stack in one terminal:
#   Postgres (Compose, :5432) → Spring Boot with the dev profile (:8080) → Next.js dev server (:3000).
# Open http://localhost:3000; the dev server proxies /api to :8080.
# Ctrl-C stops backend and frontend and stops the database container (its data volume stays).
#
# The game is reachable from this Mac only. To play on a phone in the same Wi-Fi, run
#   scripts/dev.sh --lan
# which opens the dev server to the local network and prints the address to type on the phone.
set -euo pipefail
cd "$(dirname "$0")/.."

lan=false
case "${1:-}" in
  "") ;;
  --lan) lan=true ;;
  *) echo "usage: scripts/dev.sh [--lan]" >&2; exit 2 ;;
esac

# next dev listens on every network interface unless told otherwise.
frontend_host=localhost
game_url=http://localhost:3000
if $lan; then
  lan_ip=$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || true)
  if [[ -z $lan_ip ]]; then
    echo "--lan: no Wi-Fi/LAN address found (en0, en1). Is the Mac on a network?" >&2
    exit 1
  fi
  frontend_host=0.0.0.0
  # next.config.ts allows this origin to load dev resources (Next.js blocks other origins).
  export TRIANGLOBE_DEV_LAN_HOST=$lan_ip
  game_url="http://localhost:3000 · on the phone (same Wi-Fi) http://$lan_ip:3000"
fi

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
(cd frontend && npm run dev -- --hostname "$frontend_host" 2>&1 | sed -l 's/^/[frontend] /') &

echo "Starting… backend http://localhost:8080 · game $game_url · Ctrl-C stops everything"
wait
