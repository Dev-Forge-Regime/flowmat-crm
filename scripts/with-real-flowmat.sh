#!/usr/bin/env bash
# Runs the browser journey in web/e2e-real against a real FlowMat (docs/real-flowmat.md).
#   scripts/with-real-flowmat.sh <FlowMat checkout>
# Everything is thrown away at the end: two Postgres containers and a Redis of its own on free ports, FlowMat's demo data, secrets made
# up for the run. It reads no .env and never touches another database. Needs Docker, Java 21, Node 22 and a built FlowMat:
#   (cd flowmat_backend && ./gradlew bootJar) and (cd flowmat_frontend && npm ci && npm run build)
set -euo pipefail

flowmat=$(cd "${1:?FlowMat checkout}" && pwd)
crm=$(cd "$(dirname "$0")/.." && pwd)
flowmat_jar=$(find "$flowmat/flowmat_backend/build/libs" -name '*-SNAPSHOT.jar' | head -1)
[ -n "$flowmat_jar" ] && [ -f "$flowmat/flowmat_frontend/dist/index.html" ] || { echo "Build FlowMat first (see the top of this script)." >&2; exit 2; }

logs=$(mktemp -d)
containers=()
pids=()
cleanup() {
  for pid in "${pids[@]}"; do kill "$pid" 2>/dev/null || true; done
  # Killed after the loop that would wait for it; it may be suspended.
  if [ -e "$logs/flowmat.pid" ]; then kill -KILL "$(cat "$logs/flowmat.pid")" 2>/dev/null || true; fi
  for id in "${containers[@]}"; do docker rm -f "$id" >/dev/null || true; done
  echo "logs: $logs"
}
trap cleanup EXIT

secret() { head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n'; }
free_port() { node -e "const s=require('net').createServer().listen(0,'127.0.0.1',()=>{console.log(s.address().port);s.close()})"; }
# Starts a container on a port Docker picks, and leaves its id in $started.
start() { started=$(docker run -d "$@"); containers+=("$started"); }
port_of() { docker port "$1" "$2" | head -1 | sed 's/.*://'; }
wait_for() { for _ in $(seq 1 90); do if "${@:2}" >/dev/null 2>&1; then return; fi; sleep 1; done; echo "$1 did not start; see $logs" >&2; exit 1; }

password=$(secret)
start -e POSTGRES_USER=flowmat -e POSTGRES_PASSWORD="$password" -e POSTGRES_DB=flowmat -p 127.0.0.1::5432 postgres:16-alpine; flowmat_db=$started
start -e POSTGRES_USER=crm -e POSTGRES_PASSWORD="$password" -e POSTGRES_DB=crm -p 127.0.0.1::5432 postgres:16-alpine; crm_db=$started
start -p 127.0.0.1::6379 redis:7-alpine; redis=$started
wait_for "FlowMat's Postgres" docker exec "$flowmat_db" pg_isready -h 127.0.0.1 -U flowmat
wait_for "The CRM's Postgres" docker exec "$crm_db" pg_isready -h 127.0.0.1 -U crm

flowmat_port=$(free_port); crm_port=$(free_port); web_port=$(free_port)
origin="http://127.0.0.1:$web_port"
flowmat_jdbc="jdbc:postgresql://127.0.0.1:$(port_of "$flowmat_db" 5432)/flowmat"; redis_port=$(port_of "$redis" 6379); jwt_secret=$(secret)
# Runs FlowMat, and again with the same settings when a test that killed it makes the file "restart". Access tokens last seconds, so every
# journey outlives some.
run_flowmat() {
  cd "$logs"
  while :; do
    DB_URL=$flowmat_jdbc DB_USERNAME=flowmat DB_PASSWORD=$password REDIS_HOST=127.0.0.1 REDIS_PORT=$redis_port JWT_SECRET=$jwt_secret JWT_ACCESS_EXPIRY=6 \
      MAIL_HOST=127.0.0.1 MAIL_PORT=9 MAIL_USERNAME=none MAIL_PASSWORD=none AUTH_LOGIN_ACCOUNT_LIMIT=1000 AUTH_LOGIN_IP_LIMIT=1000 \
      FRONTEND_URL=$origin APP_OAUTH2_REDIRECT_URI=$origin/oauth2/success APP_CORS_ALLOWED_ORIGINS=$origin \
      java -jar "$flowmat_jar" --spring.profiles.active=dev --server.port="$flowmat_port" --server.address=127.0.0.1 &
    echo "$!" >flowmat.pid
    wait "$!" || true
    until [ -e restart ]; do sleep 0.2; done
    rm restart
  done
}
run_flowmat >"$logs/flowmat.log" 2>&1 &
pids+=("$!")
(cd "$crm" && ./gradlew -q bootJar) >"$logs/build.log" 2>&1
(cd "$crm/web" && CRM_WEB_BASE=/crm/ npx vite build --outDir dist-crm) >>"$logs/build.log" 2>&1
CRM_DB_URL="jdbc:postgresql://127.0.0.1:$(port_of "$crm_db" 5432)/crm" CRM_DB_USERNAME=crm CRM_DB_PASSWORD="$password" CRM_PORT="$crm_port" CRM_MASTER=erp \
  FLOWMAT_API_BASE_URL="http://127.0.0.1:$flowmat_port/api" java -jar "$crm/build/libs/flowmat-crm-0.0.1-SNAPSHOT.jar" >"$logs/crm.log" 2>&1 &
pids+=("$!")
PORT=$web_port FLOWMAT_API="http://127.0.0.1:$flowmat_port" CRM_API="http://127.0.0.1:$crm_port" FLOWMAT_DIST="$flowmat/flowmat_frontend/dist" \
  CRM_DIST="$crm/web/dist-crm" node "$crm/web/dev/one-origin.mjs" >"$logs/web.log" 2>&1 &
pids+=("$!")
wait_for FlowMat curl -fs "http://127.0.0.1:$flowmat_port/api/actuator/health/readiness"
wait_for "The CRM" curl -fs "http://127.0.0.1:$crm_port/actuator/health"

cd "$crm/web"
REAL_ORIGIN=$origin FLOWMAT_RUN=$logs FLOWMAT_DB=$flowmat_db npx playwright test --config playwright.real.config.ts "${@:2}"
