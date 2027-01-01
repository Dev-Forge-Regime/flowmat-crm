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
run exec -T crm-db pg_restore --list <"$file" >/dev/null || { echo "$file is not a back-up of this kind. Nothing was changed." >&2; exit 1; }
run stop crm
# One transaction: a back-up that fails half way leaves the database as it was.
run exec -T crm-db sh -c '{ echo "drop schema public cascade; create schema public;"; pg_restore --no-owner -f - ; } | psql -q -h 127.0.0.1 -U crm -d crm -v ON_ERROR_STOP=1 --single-transaction' <"$file" >/dev/null
run up -d --wait crm
echo "Restored $file."
