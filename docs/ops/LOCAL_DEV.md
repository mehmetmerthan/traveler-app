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

### Reaching the backend from a phone on the LAN (opt-in)

The full device walkthrough is in `docs/ops/MOBILE_RUN.md`. It covers the emulator, the simulator, a phone on the LAN, the Maps keys and the push credentials. An Android emulator reaches the backend at `http://10.0.2.2:58080` and the iOS simulator at `http://localhost:58080`, so neither needs the LAN mode below.

The `dev` profile listens on `127.0.0.1` only (`server.address`, P6-02), so nothing else on the network can reach it. A phone
or another machine needs the backend on a network address, which you opt into with an environment variable:

```bash
export GEZGIN_DEV_BIND_ADDRESS=0.0.0.0        # or the address of one network adapter
export GEZGIN_TOKEN_SECRET='<your own random string of at least 32 characters>'
export GEZGIN_AUTH_ADMIN_PASSWORD='<your own password, 12 or more characters with a letter and a digit>'
bash scripts/backend-run.sh
```

**Warning.** The token signing key and the administrator password of `application-dev.yml` are published in this repository.
On a network-facing address anybody on that network could forge an administrator token with the key or sign in as the
administrator (`admin@gezgin.local`) with the password. So the backend **refuses to start** on a non-loopback address while
either published value is still in use (`DevNetworkGuard`): override both first, as above. The database and Mailpit stay on
`127.0.0.1` in any case (Compose binds them to loopback). Note that a changed administrator password only applies to a new
database; an administrator account that already exists keeps its old password. The backend therefore also checks the stored
administrators at startup (`DevAdminPasswordGuard`, only on a non-loopback address, so loopback starts do no extra hashing):
it refuses to start while any ADMIN account still accepts the published password. Reset the database with
`bash scripts/dev-down.sh --reset`, or change that password with `changePassword`, and start again.

`scripts/backend-run.sh` and `scripts/api-smoke.sh` talk to `127.0.0.1` and keep working unchanged; they are not affected by
this variable unless you export it in the same shell.

Profiles:

| Profile | Use | Database | Introspection and GraphiQL |
|---|---|---|---|
| `dev` | local development | Compose database `127.0.0.1:55432` with the local-only credentials, Mailpit SMTP `127.0.0.1:51025` | on |
| `test` | automated tests | Testcontainers PostgreSQL (`postgres:18.7-trixie`), never the Compose database | off |
| `prod` | production (the container image sets it) | `SPRING_DATASOURCE_*`, `GEZGIN_TOKEN_SECRET`, SMTP and the public media URL from environment variables; `ProductionGuard` stops the start-up when one is missing; never together with `dev` | off |

The `dev` and `test` profiles contain development-only token signing keys that are not secrets.
Outside `dev` and `test` the backend refuses to start without `GEZGIN_TOKEN_SECRET` (at least 32 bytes).
Tests need Docker running (Testcontainers) but not the Compose stack.

Backend gate: `bash scripts/verify-backend.sh` (see "Verification" below).


## Development clock control (P6-04)

The `dev` profile can move time, so a month rollover, the monthly close and token expiry can be tried in minutes. It exists
**only in the `dev` profile** (the beans and the paths are `@Profile("dev")`; in every other profile the clock is the plain UTC
system clock and `/dev/...` is an unknown path that answers like any other, `DevClockAbsentIT`). It is for a local backend
bound to loopback (`DevNetworkGuard`): never expose it. Every call needs the bearer token of an **`ADMIN`** account, also in `dev`
(the security chain asks for the role and the controllers check it again against the account, D-047): no token or a bad token
answers 401, a token of another role 403.

The one injected `Clock` bean of `dev` is `DevClock`, the system clock plus an offset. Everything that reads the injected clock
follows it together: access and refresh token expiry, rate-limit windows, check-in times, the monthly close and its grace period,
the challenge instances. Only what the application reads from the injected clock moves: the JVM system time and the database's own `now()` (column defaults) stay real, and no rule uses them.

| Call | Body | Answer (200) |
|---|---|---|
| `GET /dev/clock` | none | `{ "now", "realNow", "offsetSeconds" }`: the time the application sees, the system time, the difference |
| `POST /dev/clock` | exactly one of `{ "instant": "2026-12-31T21:10:00Z" }`, `{ "offsetSeconds": 86400 }`, `{ "reset": true }` | the new state; any other body is 400 and changes nothing |
| `POST /dev/jobs/run` | none | `{ "closedMonths": ["2026-11"], "challengeInstancesCreated": 12 }`: runs what the schedulers would run, for the time of the clock: the monthly-close catch-up (`MonthlyClose.closeDueMonths`, BR-11) and the challenge instance generation (`ChallengeInstanceService.ensureInstances`, BR-9.1) |

```bash
TOKEN=...   # an access token of gezgin.admin (docs/ops/ADMIN_API.md section 1)
curl -s -H "Authorization: Bearer $TOKEN" http://127.0.0.1:58080/dev/clock
curl -s -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"instant":"2026-12-01T00:06:00+03:00"}' http://127.0.0.1:58080/dev/clock   # an ISO-8601 instant with an offset or Z
curl -s -X POST -H "Authorization: Bearer $TOKEN" http://127.0.0.1:58080/dev/jobs/run
curl -s -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"reset":true}' http://127.0.0.1:58080/dev/clock
```

Things to know after a move:

- **Tokens.** An access token lives 15 minutes (BR-2 `auth.accessTokenMinutes`), so after a forward jump of more than that every
  access token, the administrator's included, is expired: sign in again (`login`). A refresh token lives 30 days. After a backward
  move a token issued "later" is valid again.
- **A close is final.** The close of a month is permanent (BR-11.3). Moving the clock one month forward on a database with real
  points finalizes the real current month; the later real month then sees new points of that month as late awards (D-083). Do the
  time travel on a database you can throw away. The API smoke does exactly that: `api-smoke.sh` creates `gezgin_e2e` in the Compose
  PostgreSQL (`docker exec gezgin-postgres psql -U gezgin -d postgres -c "CREATE DATABASE gezgin_e2e"`), starts a second backend on a
  free loopback port with `SPRING_DATASOURCE_URL` pointing at it, runs Phase 10 and drops the database with `DROP DATABASE ...
  WITH (FORCE)` (also after a failure).
- **The month rule.** A month is due when it has ended in `Europe/Istanbul` (UTC+3, no daylight saving) and the grace period
  (`gezgin.leaderboard.close-grace`, default five minutes) has passed. Inside the grace period `POST /dev/jobs/run` closes nothing.
- **Phase 10 of the smoke** first sets the clock to the 10th of the current month at 12:00 Istanbul time (so nothing depends on the
  hour of the run or a month boundary inside it), creates a badge and a challenge template through the admin API and shows them
  working on the next check-in (ADM-9), ranks five users, moves the clock to the first of the next month plus two minutes (tokens
  expire, the new month's twelve instances appear, nothing is closed), then past the grace period (the month is closed: archive,
  three winner badges, three `MONTHLY_CHAMPION` notifications, the new month at 0 with the totals kept) and performs a late
  action (deleting a check-in of the closed month: reversal in the total, archive and winner badges unchanged).
- **Tests.** `DevClockTest`, `DevClockIT` (dev profile: role matrix, set by instant and offset, token expiry, the jobs) and
  `DevClockAbsentIT` (test profile: no bean, no mapping, the paths answer like an unknown path even for an administrator).
  `PrivacyEnumerationIT` asserts that this application has no `/dev` path outside `dev`.


## Media files (uploaded images)

Uploaded images (`POST /api/media`) are stored by the local-disk adapter of the `MediaStorage` port in the `dev` profile.

| What | Where |
|---|---|
| Directory | `backend/.local-data/media/` (relative to the working directory of `bootRun`, which is `backend/`; override with `GEZGIN_MEDIA_STORAGE_DIRECTORY`). Git-ignored. |
| Layout | One sub-directory per first two characters of the random key, one file per key (a display version and a thumbnail per upload, both JPEG) |
| Tests | Never use this directory: tests write to a temporary directory that is removed when the test JVM exits |

Unattached uploads older than 24 hours are removed (rows and files) when the backend starts and then every hour. To reset
the media of a development machine, stop the backend, delete the directory and clear the table, or reset the database:

```bash
rm -rf backend/.local-data/media
bash scripts/dev-down.sh --reset   # also deletes the database, so no row points at a missing file
```

Deleting only the directory leaves rows that point at missing files (their downloads answer 404); deleting only the
database leaves files nobody can reach. Do both together. Quick check against a running backend (the admin of the `dev`
profile, see above):

```bash
TOKEN=$(curl -s -X POST http://127.0.0.1:58080/graphql -H 'Content-Type: application/json' \
  -d '{"query":"mutation { login(input: {login: \"gezgin.admin\", password: \"DevAdmin-Local-1\"}) { accessToken } }"}' \
  | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
curl -s -X POST http://127.0.0.1:58080/api/media -H "Authorization: Bearer $TOKEN" -F "file=@mobile/assets/images/icon.png"
```

Downloads need the same bearer token (`curl -H "Authorization: Bearer $TOKEN" <url>`), see API_CONTRACT section 8.

If the backend fails with "Port 58080 was already in use" while nothing seems to listen (a Windows excluded or reserved
port range, or another program), start it on another port with `SERVER_PORT=58180 bash scripts/backend-run.sh`.

## Mobile app

The Expo app lives in `mobile/` (see `mobile/README.md` for scripts and environment
variables). Install dependencies with `cd mobile && npm ci`. The app is never run on a
device, emulator or simulator during this project; the owner does that afterwards with a
development build. To regenerate the typed GraphQL code after a schema change, run
`cd mobile && npm run codegen` and commit the result.

## Verification

Every gate is a single Bash command that exits non-zero on failure and ends with a
`PASS`/`FAIL` line (docs/architecture/TESTING.md §1):

| Gate | Command | What it runs | Last line |
|---|---|---|---|
| Backend | `bash scripts/verify-backend.sh` | `./gradlew cleanTest check` in `backend/` (tests always re-run; needs Docker for Testcontainers, not the Compose stack) | `VERIFY-BACKEND: PASS` / `FAIL` |
| Mobile | `bash scripts/verify-mobile.sh` | `npm ci` when `node_modules` is missing or older than the lockfile, then `npm run verify` in `mobile/` (typecheck, lint, tests, codegen drift, i18n parity, expo-doctor, Android and iOS bundles); removes `mobile/dist` afterwards | `VERIFY-MOBILE: PASS` / `FAIL` |
| Full | `bash scripts/verify-all.sh` | both gates, always both | `VERIFY-ALL: PASS` / `FAIL` |

While iterating, run targeted checks instead of the full gate:

- one backend test class: `cd backend && ./gradlew test --tests 'com.gezgin.common.error.ErrorCodeTest'`
- one mobile test file: `cd mobile && npx jest src/lib/config.test.ts`
- a single mobile step: `cd mobile && npm run typecheck` (or `lint`, `test`, `codegen:check`, `i18n:check`, `doctor`, `bundle:check`)

`expo-doctor` needs network access on first use. A full run takes about a minute and a
half on this machine.

## API smoke

`bash scripts/api-smoke.sh [--reset]` runs the scripted user journey through the public API
(docs/architecture/TESTING.md §1.4). It starts the Compose stack, builds the `bootJar`, runs the jar with
profile `dev` (port 58080, or a free port when Windows reserves it, D-054), waits for health, runs the steps in
`scripts/smoke/` (stage `main`: Phases 2 to 9, 80 steps), then creates a throwaway database `gezgin_e2e` in the Compose
PostgreSQL, starts a second backend on a free loopback port against it and runs stage `timetravel` (Phase 10, 7 steps)
with the development clock control (section "Development clock control"). It always stops both backends, drops
`gezgin_e2e` and stops the stack, also on failure and Ctrl-C. `--reset` deletes the main database volume first. Each run
uses fresh identities, so it works on a database that already holds earlier runs. The journey raises the per-address
registration, code-mail and code-verification limits (environment variables
`GEZGIN_AUTH_LIMITS_REGISTRATIONSPERADDRESSPERHOUR`, `..._CODEREQUESTSPERADDRESSPERHOUR`, `..._CODEVERIFYATTEMPTSPERADDRESS`) to 1000
for its two backends only, because one address registers more than 30 users; the limits are proved by the backend tests.
The last line is `API-SMOKE: PASS` or `API-SMOKE: FAIL`, and the runner names the failing step. Logs go to
`.tmp/api-smoke/` (`backend.log`, `backend-e2e.log`, `build.log`, `stack.log`), which is git-ignored and recreated each run.
To run one module while iterating, start the stack and a `dev` backend yourself and run
`SMOKE_ONLY=phase8 node scripts/smoke/run.mjs main` (every module creates its own users); the `timetravel` stage needs a
database of its own that no other run has used (exact ranks), see the section "Development clock control".
`SMOKE_SABOTAGE=1` makes one assertion wrong on purpose, to prove the failure path.
The journey has one module per phase. Phase 2 covers sign-up, sessions, profile and avatar. Phase 3
(`phase3-places-checkins.mjs`) signs in again and covers the place categories, nearby and text place search at the
seeded Sultanahmet landmark, a check-in with a photo (the device position is never returned), idempotent replay, the
`TOO_FAR_FROM_PLACE` and `LOCATION_INACCURATE` errors, the same-place cooldown (saved without scoring), visit counts,
visited places and regions, a caption edit, the authenticated photo download, and deletion (photo and replay gone).
Phase 4 (`phase4-social.mjs`) registers and verifies three more users through Mailpit (A public, B the follower with
Turkish letters in the name, C who turns private) and creates its own check-ins at the landmark. Its steps: follow a
public account (`FOLLOWING`, counts, `NEW_FOLLOWER`); request on a private account (`REQUESTED`, the incoming request
list and count, `FOLLOW_REQUEST` for C only); the privacy probe before the acceptance (`userCheckIns` empty,
`isContentHidden` true, `checkIn` `NOT_FOUND`, the photo URL answers 404, no feed entry, like refused) and the same reads
succeeding after `acceptFollowRequest` (`FOLLOW_REQUEST_ACCEPTED`); the home feeds of B, A and C; like and comment
(`CHECKIN_LIKED`, `CHECKIN_COMMENTED`, no notification for the author's own comment); the notification list newest first,
the unread count and `markAllNotificationsRead`; `searchUsers` by folded and upper-case Turkish names and `searchCities`;
`reportContent` twice (`alreadyReported`); `blockUser` (B sees `NOT_FOUND`, `blockedUsers`, `unblockUser` answering like
an unknown id) and `unblockUser`.
Phase 6 (`phase6-account-settings.mjs`, two users) covers the rest of the account lifecycle and the settings: the
registration rules (taken username and email, confirmation, weak password), the login before verification, a wrong code and
the resend cooldown, password reset (identical answer for an unknown email, sessions revoked) and change (other sessions
revoked), profile edits with avatar and cover, privacy, hometown, social links, language (`Accept-Language` and the stored
language), notification preferences, push tokens, the static pages in both languages, feedback and account deletion.
Phase 7 (`phase7-explore-places.mjs`, three users) covers `exploreSections` and `exploreSection` (nearest first, preview size,
paging, no section without a position), the folded city search, the city page and its place groups, the place reads, the
check-in lists of a place and of a user at a place under the visibility policy, and the visit map. Phase 8
(`phase8-admin.mjs`) runs the admin API as the development administrator: access control, users and their counters,
suspension with invisibility through user reads, feeds and search, configuration and point-rule edits that take effect at once
and are restored, a place and a category edited and restored, badge and template edits, reports and their resolution,
content removal with point reversal, the flagged check-in list, feedback, usage statistics for the window of the phase and the
audit log compared with the exact list of the writes. Phase 9 (`phase9-mobile-documents.mjs`) executes every GraphQL document
of the mobile app, read from `mobile/src/graphql/gql.ts` and `graphql.ts` by `mobile-docs.mjs` (77 operations, 19
fragments), with real variables and no error allowed, destructive ones (`Logout`, `DeleteAccount`) last with their own users;
its last step fails when an operation of the generated files was not executed and prints `MOBILE-DOCUMENTS: 77 of 77 executed`.
Phase 10 (`phase10-time-travel.mjs`) runs on the throwaway backend and is described under "Development clock control".
To extend it for a new phase, add `scripts/smoke/phaseN-<topic>.mjs` exporting `steps` (`{ name, run(ctx) }`,
helpers in `lib.mjs`) and register it in a stage of `scripts/smoke/run.mjs`; keep earlier phases' steps passing.

## Identity in development (P2-02)

- **Reading codes.** Registration, resend and password reset email a six-digit code. In the `dev` profile the
  backend sends it over SMTP to Mailpit; read it in the browser at <http://127.0.0.1:58025> or with
  `curl -s http://127.0.0.1:58025/api/v1/messages` (the newest message is first; the code is in the
  `Snippet` field of each summary). Mailpit keeps mail in memory only.
- **Local-only administrator.** The `dev` profile creates a verified `ADMIN` account at startup:
  email `admin@gezgin.local`, username `gezgin.admin`, password `DevAdmin-Local-1`. These values live in
  `application-dev.yml`, are throwaway local defaults and must never be used anywhere else.
  The admin API that this account can call is documented, with an example request for every operation, in
  [`ADMIN_API.md`](ADMIN_API.md) (P6-01).
- **Production environment variables** (names only; values are the owner's, see HUMAN_TODO H-006):
  `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`,
  `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE`,
  `GEZGIN_MAIL_FROM`; initial administrator: `GEZGIN_AUTH_ADMIN_EMAIL`, `GEZGIN_AUTH_ADMIN_USERNAME`,
  `GEZGIN_AUTH_ADMIN_PASSWORD` (12 or more characters with a letter and a digit; all three or none). Without a mail host the production profile fails at
  startup instead of silently dropping mail.
- Rate limits are in memory and per backend instance; restarting the backend clears them.

## Production notes

The complete production guide (image, every variable, database upgrades, backups, proxy, scaling, how to enable and check each adapter, a
first-deployment checklist) is `docs/ops/DEPLOYMENT.md`; the notes below are the short list.

- **Public media URL (required).** Set `GEZGIN_MEDIA_PUBLIC_BASE_URL` to the absolute public URL of the API, for example
  `https://api.example.com` (property `gezgin.media.public-base-url`). Outside the `dev` and `test` profiles the backend
  refuses to start without it, because behind a TLS-terminating proxy the server would otherwise hand out internal
  `http://` URLs and the client would send its token to them. Also set `SERVER_FORWARD_HEADERS_STRATEGY` as described below.
- **Image processing memory.** At most `gezgin.media.image.max-concurrent` (default 2) images are decoded at once, each
  up to `gezgin.media.image.max-pixels` (default 16,000,000, about 64 MB of pixels plus working copies); size the heap for that.
- **Client address behind a reverse proxy.** Per-address rate limits (sign-in, code requests, registration) use the
  TCP peer address. Forwarding headers are ignored by default because a client can forge them. When the backend runs
  behind a trusted proxy that sets `X-Forwarded-For`, set the property `server.forward-headers-strategy` to `native`
  (or `framework`), through the environment variable `SERVER_FORWARD_HEADERS_STRATEGY`. Without it every client
  shares the proxy's address and the per-address limits trip for everybody. Only enable it when the proxy overwrites
  the header and the application port is not reachable directly.
- **Request size.** `/graphql` rejects bodies over `gezgin.graphql.max-request-bytes` (default 65536, environment
  variable `GEZGIN_GRAPHQL_MAX_REQUEST_BYTES`) with HTTP 413.
