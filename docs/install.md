# Installing and looking after the CRM

One image holds the service and its screens. [`deploy/compose.example.yaml`](../deploy/compose.example.yaml) runs it with a
Postgres of its own and a proxy that puts FlowMat at `/` and the CRM at `/crm/`. It is an example to copy; this repository deploys
nothing. Moving data out of FlowMat is another matter: [migration.md](migration.md).

## Install

Needs Docker with Compose, and a running FlowMat the containers can reach. FlowMat answers who is signed in and which projects
they have, also with `CRM_MASTER=local`.

```bash
docker build -t flowmat-crm:local .
cp deploy/env.example deploy/.env && chmod 600 deploy/.env     # then fill it in; git ignores it
docker compose -f deploy/compose.example.yaml --env-file deploy/.env up -d --wait
```

People use `SITE` for both: FlowMat at `/`, the CRM at `/crm/`. They sign in to FlowMat there, because the CRM uses the sign-in of
the same address.

> [!CAUTION]
> FlowMat has a CRM of its own that uses the same API paths. Once the proxy sends `/api/crm-*` and `/api/opportunities` here, its
> screens show this service's database too. What was written before is still in FlowMat's database but no longer on any screen. If
> anyone has used it, copy the data first: [migration.md](migration.md).

- Keep a copy of `deploy/.env` where you keep other secrets. Postgres takes `CRM_DB_PASSWORD` only when its volume is new; changing
  the file later does not change the database.
- Give each version a tag of its own (`flowmat-crm:2027-01-05`) and name it in `CRM_IMAGE`, so the one before is still there.
- If another proxy is there already, copy the three CRM routes from [`deploy/Caddyfile`](../deploy/Caddyfile) and leave `proxy` out.

## Back up

```bash
deploy/backup.sh /safe/place/crm-$(date +%F).dump
```

The service keeps running. The file holds customers' names and phone numbers: only its owner can read it; keep it on another machine
and delete old ones. It has the CRM's records only. FlowMat's customers, items, quotes and accounts are in FlowMat's own back-up;
the CRM keeps only their ids, so take the two close together.

## Restore

Everything written since the back-up is lost, so if the database still answers, back it up first.

```bash
deploy/restore.sh /safe/place/crm-2027-01-05.dump --replace-everything
```

It stops the service, replaces the database in one transaction, and starts the service. It reads the whole file first
and refuses one that is cut short, before anything stops. If the restore itself fails, the database is as it was and the service
stays stopped.

## Upgrade

Flyway changes the database as the new version starts, and there is no script that changes it back. So:

1. `deploy/backup.sh <file>`
2. Build or pull the new image, and name it in `CRM_IMAGE`.
3. `docker compose -f deploy/compose.example.yaml --env-file deploy/.env up -d --wait`
4. Open `/crm/` and one deal.

To go back: name the old image in `CRM_IMAGE` and restore the back-up of step 1. The old image alone is not enough.

Postgres 16 to 17 is not an upgrade of this kind: the new one does not read the old volume. Back up, start with an empty volume, restore.

## When it is down

Start with `docker compose -f deploy/compose.example.yaml --env-file deploy/.env ps`, then `logs --tail 100 crm`.

| What you see | Look at |
|---|---|
| Nothing opens, FlowMat neither | `proxy`: its log, ports 80 and 443, the certificate |
| FlowMat opens, `/crm/` answers 502 | `crm` is not running; its log says why |
| `crm` restarts again and again | The end of its log. `password authentication failed`: `.env` and the volume differ. `Migration … failed` or `Validate failed`: go back as above. A `CRM_MASTER` refusal: it was changed on a database in use ([ADR-003](adr/ADR-003-standalone.md)) |
| `crm` runs but is `unhealthy` | `crm-db`, and the disk: `df -h` |
| The screens say FlowMat does not answer | FlowMat, or `FLOWMAT_ORIGIN`. The CRM stays healthy then, because a restart would not help |
| Everyone is asked to sign in | They must sign in to FlowMat at the same address, `SITE` |

Health: `docker compose … exec crm wget -qO- http://127.0.0.1:8081/actuator/health`. It is not on the public site.

## What was tried

`scripts/try-install.sh` does the above on throwaway containers with a made-up FlowMat, and CI runs it on every pull request. On
2027-01-01 it started the example, checked the routes and the sign-in, made a deal, backed up, made another, deleted the
database's volume, started on an empty one, saw a cut back-up refused, and restored: the first deal was back, the second was not, and
a new one could be added.

Not tried: an upgrade from an older image, a certificate for a real name, and a back-up of a large database.
