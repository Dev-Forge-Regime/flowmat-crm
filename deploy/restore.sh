#!/bin/sh
# Replaces everything in the CRM's database with a back-up (docs/install.md). What was written since the back-up is lost.
#   deploy/restore.sh <file> --replace-everything
set -eu
file=${1:?Back-up to restore}
[ "${2:-}" = --replace-everything ] || { echo "This replaces everything in the CRM's database. Say --replace-everything after the file." >&2; exit 2; }
[ -s "$file" ] || { echo "$file is not there or is empty." >&2; exit 2; }
compose=${COMPOSE:-docker compose -f $(dirname "$0")/compose.example.yaml --env-file $(dirname "$0")/.env}
# shellcheck disable=SC2086 # The command is several words.
run() { $compose "$@"; }
run up -d --wait crm-db
# Reads all of it, not only its list of contents: a file cut short can still have that.
run exec -T crm-db pg_restore -f /dev/null <"$file" || { echo "$file is not a whole back-up. Nothing was changed." >&2; exit 1; }
run stop crm
# The whole SQL first and then one transaction, so a failure at any point leaves the database as it was.
# Everything goes, also tables that a newer version added and the back-up does not know.
run exec -T crm-db sh -ec '
  sql=$(mktemp); trap "rm -f $sql" EXIT
  echo "set client_min_messages = warning; drop schema public cascade; create schema public;" >"$sql"
  pg_restore --no-owner -f - >>"$sql"
  psql -q -h 127.0.0.1 -U crm -d crm -v ON_ERROR_STOP=1 --single-transaction -f "$sql"' <"$file" >/dev/null
run up -d --wait crm
echo "Restored $file."
