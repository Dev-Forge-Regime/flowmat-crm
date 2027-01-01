#!/usr/bin/env bash
# Brings up deploy/compose.example.yaml with a made-up FlowMat, and tries what docs/install.md says: the site, a back-up, losing the
# database, and restoring it. Under a project name of its own and on a free port, and everything of it is removed at the end.
#   scripts/try-install.sh        the image flowmat-crm:local must be there (docker build -t flowmat-crm:local .)
set -euo pipefail
cd "$(dirname "$0")/.."

work=$(mktemp -d)
project="crm-try-$$"
port=$(node -e "const s=require('net').createServer().listen(0,'127.0.0.1',()=>{console.log(s.address().port);s.close()})")
cat >"$work/env" <<EOF
CRM_DB_PASSWORD=$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')
FLOWMAT_ORIGIN=http://flowmat:8080
SITE=http://localhost
HTTP_PORT=127.0.0.1:$port
HTTPS_PORT=127.0.0.1:0
EOF
export COMPOSE="docker compose -p $project -f deploy/compose.example.yaml -f deploy/test/fake-flowmat.yaml --env-file $work/env"
cleanup() { status=$?; [ $status = 0 ] || $COMPOSE logs --tail 40 crm proxy; $COMPOSE down -v --timeout 5 >/dev/null 2>&1 || true; rm -rf "$work"; exit $status; }
trap cleanup EXIT

site="http://localhost:$port"
fail() { echo "FAILED: $*" >&2; exit 1; }
# check <what> <expected> <actual>
check() { [ "$2" = "$3" ] || fail "$1: expected $2, got $3"; echo "ok: $1"; }
code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
deals() { curl -fs -H 'Authorization: Bearer owner' "$site/api/opportunities?projectId=demo" | node -p "JSON.parse(require('fs').readFileSync(0)).data.map((one) => one.title).join(',')"; }
add() { curl -fs -H 'Authorization: Bearer owner' -H 'Content-Type: application/json' -d "{\"projectId\":\"demo\",\"partnerId\":\"demo.hanbit\",\"title\":\"$1\"}" "$site/api/opportunities" >/dev/null; }

$COMPOSE up -d --wait --no-build
check "the service runs as an ordinary user" crm "$($COMPOSE exec -T crm id -un)"
check "FlowMat is at /" 1 "$(curl -fs "$site/" | grep -c 'made-up FlowMat')"
check "the CRM is at /crm/" 1 "$(curl -fs "$site/crm/" | grep -c '<title>영업 관리</title>')"
check "a screen's address opens the screens" 200 "$(code "$site/crm/p/demo/board")"
asset=$(curl -fs "$site/crm/" | grep -o '/crm/assets/[^"]*\.js')
check "a built file is kept by browsers" 1 "$(curl -fsI "$site$asset" | grep -ci 'cache-control:.*immutable')"
check "the page itself is asked for again" 1 "$(curl -fsI "$site/crm/" | grep -ci 'cache-control: no-cache')"
check "a built file that is not there is not the page" 404 "$(code "$site/crm/assets/none.js")"
check "the API wants a sign-in" 401 "$(code "$site/api/crm-projects")"
check "the service's own health is not on the site" 1 "$(curl -s "$site/actuator/health" | grep -c 'made-up FlowMat')"

add before
deploy/backup.sh "$work/crm.dump"
add after
check "both deals are there" after,before "$(deals)"

# The volume is gone, as with a lost disk; the service starts on an empty database, and the back-up brings the deal back.
$COMPOSE rm -sfv crm crm-db >/dev/null
docker volume rm "${project}_crm-data" >/dev/null
$COMPOSE up -d --wait --no-build
check "a new database is empty" "" "$(deals)"
if deploy/restore.sh "$work/crm.dump" 2>/dev/null; then fail "a restore must be confirmed"; fi
# Cut in its data, where its list of contents is still whole.
head -c -20 "$work/crm.dump" >"$work/cut.dump"
$COMPOSE exec -T crm-db pg_restore --list <"$work/cut.dump" >/dev/null || fail "the cut back-up should still list its contents"
add kept
if deploy/restore.sh "$work/cut.dump" --replace-everything 2>/dev/null; then fail "a cut back-up must be refused"; fi
check "a cut back-up changes nothing" kept "$(deals)"
deploy/restore.sh "$work/crm.dump" --replace-everything
check "the deal from before the back-up is back" before "$(deals)"
add again
check "and the next one is numbered after it" again,before "$(deals)"
echo "All good."
