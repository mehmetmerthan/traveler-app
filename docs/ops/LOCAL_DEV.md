# Local development environment

How to run the services Gezgin needs on a development machine. Everything here is local-only:
the credentials below are throwaway defaults, not secrets (CONSTRAINTS C-16, C-22).

## Prerequisites

- Docker Desktop (Linux engine) with Docker Compose v2 or newer (`docker compose version`).
- Git Bash (or any Bash) to run the scripts in `scripts/`.
- Free local ports 55432, 51025 and 58025 (or change them in `infra/.env`).

## Start and stop

| Action | Command |
|---|---|
| Start and wait until healthy | `bash scripts/dev-up.sh` |
| Stop (data kept) | `bash scripts/dev-down.sh` |
| Stop and delete all data (fresh database) | `bash scripts/dev-down.sh --reset` |

`dev-up.sh` works from any directory. On first run it copies `infra/.env.example` to
`infra/.env` (git-ignored). It waits up to 120 seconds (override with `DEV_UP_TIMEOUT`),
prints `docker compose ps` when every service is healthy, and exits non-zero otherwise.

## Services

The Compose project is named `gezgin`. All host ports are bound to `127.0.0.1` only.

| Service | Image | Host port | Container port | Purpose |
|---|---|---|---|---|
| `postgres` | `postgres:18.7-trixie` | 55432 | 5432 | Application database |
| `mailpit` (SMTP) | `axllent/mailpit:v1.34.0` | 51025 | 1025 | Development mail sink |
| `mailpit` (web UI and API) | same | 58025 | 8025 | Read captured mail |

Local credentials (from `infra/.env.example`):

| Item | Value |
|---|---|
| Database | `gezgin` |
| User | `gezgin` |
| Password | `gezgin_local_only` |
| JDBC URL | `jdbc:postgresql://127.0.0.1:55432/gezgin` |
| SMTP | `127.0.0.1:51025`, no authentication, no TLS |

Data persistence: PostgreSQL uses the named volume `gezgin_postgres-data`, mounted at
`/var/lib/postgresql` (PostgreSQL 18 stores data in `/var/lib/postgresql/18/docker`, so the
parent directory is the mount point). Mailpit is in-memory by design: captured mail is lost
when its container is recreated (`dev-down.sh`), which suits tests and the API smoke.

## Connect to the database

```bash
docker compose -f infra/docker-compose.yml --env-file infra/.env exec postgres psql -U gezgin -d gezgin
```

For a single statement add `-T` and `-c`, for example
`... exec -T postgres psql -U gezgin -d gezgin -c "select version();"`.

## Mailpit

Open <http://127.0.0.1:58025> in a browser. The HTTP API is on the same port, for example
`curl http://127.0.0.1:58025/api/v1/messages` lists captured messages (the API smoke reads
verification codes this way, D-026).

## Reset the database

```bash
bash scripts/dev-down.sh --reset
bash scripts/dev-up.sh
```

This deletes the `gezgin_postgres-data` volume; the next start creates an empty database.

## Troubleshooting

- **"port is already allocated" or "address already in use":** another program uses one of the
  ports. Find it with `netstat -ano | findstr :55432` (PowerShell or cmd), or edit
  `POSTGRES_HOST_PORT`, `MAILPIT_SMTP_HOST_PORT` or `MAILPIT_UI_HOST_PORT` in `infra/.env`,
  then run `bash scripts/dev-up.sh` again. Update any backend setting that points at the old port.
- **Services never become healthy:** run
  `docker compose -f infra/docker-compose.yml --env-file infra/.env logs` (the script also prints
  the last log lines on failure).
- **Password or database name changed in `infra/.env` but the old values still apply:** PostgreSQL
  reads them only when it creates an empty data directory. Run `bash scripts/dev-down.sh --reset`.
- **Docker is not running:** start Docker Desktop and wait until the engine reports running.

## Backend

Start the stack first (`bash scripts/dev-up.sh`), then run the backend in the foreground:

```bash
bash scripts/backend-run.sh
```

The script checks that PostgreSQL answers on the port from `infra/.env`, runs the `dev` profile
through `./gradlew bootRun`, and stops with Ctrl+C. Flyway creates the schema on first start.

| What | Where |
|---|---|
| HTTP port | `58080` (profile `dev`) |
| GraphQL endpoint | <http://127.0.0.1:58080/graphql> (`POST`) |
| GraphiQL (dev only) | <http://127.0.0.1:58080/graphiql> |
| Health | <http://127.0.0.1:58080/actuator/health> (status only, no details) |

Quick check: `curl -s -X POST http://127.0.0.1:58080/graphql -H 'Content-Type: application/json' -d '{"query":"{ ping }"}'`.

Profiles:

| Profile | Use | Database | Introspection and GraphiQL |
|---|---|---|---|
| `dev` | local development | Compose database `127.0.0.1:55432` with the local-only credentials, Mailpit SMTP `127.0.0.1:51025` | on |
| `test` | automated tests | Testcontainers PostgreSQL (`postgres:18.7-trixie`), never the Compose database | off |
| none (production) | later | `SPRING_DATASOURCE_*` and `GEZGIN_TOKEN_SECRET` environment variables | off |

The `dev` and `test` profiles contain development-only token signing keys that are not secrets.
Without a key every bearer token is rejected, which is what production does until P6-05.
Tests need Docker running (Testcontainers) but not the Compose stack.

Backend gate: `cd backend && ./gradlew check` (the `scripts/verify-backend.sh` wrapper arrives with P0-06).
