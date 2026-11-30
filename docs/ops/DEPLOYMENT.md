# Deployment guide

How to run the Gezgin backend in production: the image, every setting, the database, each external service and how to check
that it works. Local development is in `docs/ops/LOCAL_DEV.md`; nothing here needs a cloud account until you decide to switch an
adapter on. Everything below was written for a single server or a small container platform; it is not tied to any provider.

**Never activate the `dev` profile in production.** It publishes a token signing key and an administrator password in the
repository, turns GraphiQL and schema introspection on, and carries the development clock control (`/dev/clock`, `/dev/jobs/run`)
that moves time. The production image sets `SPRING_PROFILES_ACTIVE=prod`, and the production profile refuses to start when `dev`
or `test` is active as well, when the published development key or administrator password is in use, or when anything production
needs is missing (`ProductionGuard`; the message lists every problem by variable name and never prints a value).

## 1. What you deploy

| Part | What | Notes |
|---|---|---|
| Backend image | `backend/Dockerfile` (multi-stage; Temurin 25.0.5 JDK to build, JRE 25.0.5 to run) | non-root user `gezgin` (uid 10001), port 8080, health check on `/actuator/health`, no secret in any layer |
| Database | PostgreSQL 18 (`postgres:18.7-trixie`) | one database; Flyway creates and upgrades the schema at startup |
| TLS reverse proxy | yours (nginx, Caddy, a cloud load balancer) | terminates HTTPS in front of port 8080, see section 5 |
| Media files | local volume, or a Cloud Storage bucket | section 7.4 |

Build the image (the tests are not part of the image build: run `bash scripts/verify-backend.sh` first, the backend gate):

```bash
docker build -t gezgin-backend:0.1.0 backend
```

A production-like Compose file with the backend and PostgreSQL 18 is `infra/docker-compose.prod-example.yml`; its values come from an
env file that you copy from `infra/prod.env.example` (placeholders only) to a file outside version control:

```bash
cp infra/prod.env.example infra/prod.env          # git ignores it; fill in real values
docker compose -f infra/docker-compose.prod-example.yml --env-file infra/prod.env up -d --build
curl -s http://127.0.0.1:8080/actuator/health      # {"status":"UP"}
docker compose -f infra/docker-compose.prod-example.yml --env-file infra/prod.env down       # add -v to delete the data volumes
```

If `up -d --build` stops with `additional privileges requested: pass "--allow=fs.read=..." to grant requested privileges`, build
the image first with the `docker build` command above and then start Compose without `--build`. That message comes from the newer
Compose build path (Bake). It was seen on Windows during the P6-05 check, and setting `COMPOSE_BAKE=false` for the command also
avoids it. Run that way, the example started healthy with all 18 migrations applied.

The example has no TLS, no backups and one backend instance: it is the shape to copy, not a finished installation. The database has
no published port.

Endpoints once it runs: `POST /graphql` (the API), `/api/media/...` (photo upload and download), `/actuator/health` (status only),
and the static pages. GraphiQL and introspection are off.

## 2. Environment variable reference

Spring Boot reads an environment variable by "relaxed binding": the property `gezgin.media.storage.gcs.bucket` is the variable
`GEZGIN_MEDIA_STORAGE_GCS_BUCKET`. Durations use ISO-8601 (`PT15M` is 15 minutes). **Required** means the backend refuses to start
without it. A secret goes only into the environment of the container or your platform's secret store, never into a file in the
repository, an image layer or a log.

### 2.1 Required

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `SPRING_DATASOURCE_URL` | JDBC URL | none | `jdbc:postgresql://postgres:5432/gezgin` | database to use |
| `SPRING_DATASOURCE_USERNAME` | text | none | `gezgin` | database user |
| `SPRING_DATASOURCE_PASSWORD` | **secret** | none | `<database password>` | database password |
| `GEZGIN_TOKEN_SECRET` | **secret**, at least 32 bytes | none | `<output of: openssl rand -base64 48>` | signs access tokens and derives the hashes of verification codes. The same value on every instance; changing it signs everybody out and invalidates pending codes |
| `GEZGIN_MEDIA_PUBLIC_BASE_URL` | absolute URL | none | `https://api.example.com` | origin put in front of photo URLs. Behind a TLS proxy the server sees an internal address, so it must be set explicitly (an `http://` value is accepted but logged as not for the internet) |
| `SPRING_MAIL_HOST` | host name | none | `smtp.example.com` | SMTP server (HUMAN_TODO H-006) |
| `GEZGIN_MAIL_FROM` | email address | none | `no-reply@example.com` | sender of every message |

### 2.2 Mail (SMTP, section 7.2)

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `SPRING_MAIL_PORT` | number | `25` | `587` | SMTP port |
| `SPRING_MAIL_USERNAME` | text | empty | `<smtp user>` | login; leave unset for a relay without authentication |
| `SPRING_MAIL_PASSWORD` | **secret** | empty | `<smtp password>` | login password |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH` | `true`/`false` | unset | `true` | authenticate with the login |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE` | `true`/`false` | unset | `true` | upgrade to TLS (port 587) |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_SSL_ENABLE` | `true`/`false` | unset | `true` | implicit TLS (port 465), instead of STARTTLS |
| `GEZGIN_MAIL_ASYNC` | boolean | `true` | `true` | send on a separate thread after the commit |

`GEZGIN_MAIL_TRANSPORT` exists (`smtp`, or `memory` for tests) but production accepts only `smtp`.

### 2.3 Initial administrator (section 8)

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `GEZGIN_AUTH_ADMIN_EMAIL` | email | unset | `owner@example.com` | all three or none |
| `GEZGIN_AUTH_ADMIN_USERNAME` | text, 3 to 20 characters | unset | `site.admin` | |
| `GEZGIN_AUTH_ADMIN_PASSWORD` | **secret**, 12 to 128 characters with a letter and a digit | unset | `<your own password>` | the development password `DevAdmin-Local-1` is refused |

### 2.4 Server, proxy and Java

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | text | `prod` (set by the image) | `prod` | leave it alone; never `dev` |
| `SERVER_PORT` | number | `8080` | `8080` | port inside the container (the health check follows it) |
| `SERVER_FORWARD_HEADERS_STRATEGY` | `none`, `native`, `framework` | `none` | `native` | trust `X-Forwarded-*` from a reverse proxy (section 5) |
| `JAVA_TOOL_OPTIONS` | JVM flags | `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError` (set by the image) | `-XX:MaxRAMPercentage=70` | heap sizing; image processing can need more, see section 6 |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | number | `10` | `20` | database connections per instance |
| `GEZGIN_TIMEZONE` | zone id | `Europe/Istanbul` | `Europe/Istanbul` | calendar rules (months, days); times are stored in UTC |
| `GEZGIN_MINIMUM_APP_VERSION` | semantic version | `1.0.0` | `1.0.0` | oldest app version the API accepts (`appInfo`) |
| `GEZGIN_GRAPHQL_MAX_REQUEST_BYTES` | number | `65536` | `65536` | larger `/graphql` bodies are answered with HTTP 413 |

### 2.5 Google Places (section 7.1)

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `GEZGIN_PLACES_PROVIDER` | `database` or `google` | `database` | `google` | `google` needs the key; production refuses to start with `google` and no key |
| `GEZGIN_PLACES_GOOGLE_API_KEY` | **secret** | empty | `<server key>` | key restricted to "Places API (New)" |
| `GEZGIN_PLACES_GOOGLE_BASE_URL` | URL | `https://places.googleapis.com` | | tests and proxies only |
| `GEZGIN_PLACES_GOOGLE_LANGUAGE_CODE` | language | `tr` | `tr` | language of stored names and addresses |
| `GEZGIN_PLACES_GOOGLE_CONNECT_TIMEOUT` / `..._READ_TIMEOUT` | duration | `PT3S` / `PT5S` | | |
| `GEZGIN_PLACES_LIMITS_SEARCHES_PER_USER_PER_MINUTE` | number | `60` | | per-user search limit |

### 2.6 Push (section 7.3)

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `GEZGIN_PUSH_SENDER` | `log` or `expo` | `log` | `expo` | `log` sends nothing |
| `GEZGIN_PUSH_EXPO_ACCESS_TOKEN` | **secret** | empty | `<expo access token>` | only when the Expo project enables "enhanced push security" |
| `GEZGIN_PUSH_EXPO_BASE_URL` | URL | `https://exp.host` | | tests and proxies only |
| `GEZGIN_PUSH_ASYNC` | boolean | `true` | | deliver after the commit on separate threads |
| `GEZGIN_PUSH_RECEIPTS_DELAY` | duration | `PT15M` | | first receipt request this long after sending (Expo advises 15 minutes) |
| `GEZGIN_PUSH_RECEIPTS_INTERVAL` | duration | `PT5M` | | pause between receipt polls |
| `GEZGIN_PUSH_RECEIPTS_MAX_AGE` | duration | `PT24H` | | a ticket without a receipt this long after sending is dropped (Expo keeps receipts 24 hours) |
| `GEZGIN_PUSH_RECEIPTS_BATCH_SIZE` | number, 1 to 1000 | `1000` | | tickets asked per poll |

### 2.7 Media (section 7.4)

| Variable | Type | Default | Example placeholder | Meaning |
|---|---|---|---|---|
| `GEZGIN_MEDIA_STORAGE_TYPE` | `local` or `gcs` | `local` | `gcs` | where photo files live |
| `GEZGIN_MEDIA_STORAGE_DIRECTORY` | path | `/data/media` (set by the image) | | the `local` type: mount a volume here |
| `GEZGIN_MEDIA_STORAGE_GCS_BUCKET` | bucket name | none | `my-gezgin-media` | required with `gcs` |
| `GEZGIN_MEDIA_STORAGE_GCS_PREFIX` | folder | empty | `media/` | optional folder inside the bucket |
| `GEZGIN_MEDIA_STORAGE_GCS_PROJECT_ID` | text | from the credentials | `my-project` | optional |
| `GEZGIN_MEDIA_STORAGE_GCS_CREDENTIALS_JSON` | **secret** (the JSON text of a service account key) | empty | `<contents of the key file>` | empty means the application default credentials (a platform identity, or the file named by `GOOGLE_APPLICATION_CREDENTIALS`) |
| `GEZGIN_MEDIA_CLEANUP_INTERVAL` | duration | `PT1H` | | unattached uploads older than `GEZGIN_MEDIA_CLEANUP_UNATTACHED_TTL` (`PT24H`, BR-17.3) are removed |
| `GEZGIN_MEDIA_IMAGE_MAX_CONCURRENT` | number | `2` | | images decoded at the same time |
| `GEZGIN_MEDIA_IMAGE_MAX_PIXELS` | number | `16000000` | | larger images are refused before decoding |

### 2.8 Limits and scheduled jobs

| Variable | Type | Default | Meaning |
|---|---|---|---|
| `GEZGIN_RATE_LIMIT_MAX_KEYS_PER_FAMILY` | number | `20000` | most counters the in-memory limiter keeps per key family; raise it with the number of active users and instances (section 6) |
| `GEZGIN_LEADERBOARD_CLOSE_INTERVAL` | duration | `PT10M` | how often the monthly close checks whether a month has ended |
| `GEZGIN_CHALLENGES_GENERATION_INTERVAL` | duration | `PT1H` | how often challenge instances are generated |
| `GEZGIN_NOTIFICATION_REGISTER_PER_HOUR` | number | `30` | push token registrations per user and hour |

Tunable business numbers (BR-2: check-in limits, point values, cache refresh days and the like) are not environment variables: they are
runtime settings an administrator changes through the admin API (`docs/ops/ADMIN_API.md`), effective at once.

## 3. Database

- **Engine:** PostgreSQL 18. Create an empty database and a user that owns it; the backend needs no superuser rights and no extension.
- **Migrations:** Flyway runs at startup, before the application accepts requests, from the SQL files inside the jar
  (`db/migration/V1` to `V19` today). Hibernate only validates the schema and never changes it. A migration that has been applied is
  never edited: a change is always a new file.
- **Upgrading to V19 (P6-07, D-092):** after it, each category's check-in radius follows the BR-2 settings `checkin.defaultRadiusMeters`
  and `checkin.wideAreaRadiusMeters` through the category's radius class. Before, the seeded categories ignored both settings. If either
  setting was overridden through `adminUpdateConfig`, the categories of that class use the overridden value from the upgrade on. With
  the default settings nothing changes.
- **Before an upgrade:** take a database backup (section 4); read the new migration files in the release, because a migration runs once
  and cannot be taken back by redeploying the old image; deploy one instance first when you run several (a second instance waits on
  the Flyway lock while the first migrates). To roll back an upgrade that migrated, restore the backup taken before it.
- **If Flyway reports a failed migration** the application does not start. Fix the cause, restore the backup, and start again; do not edit
  `flyway_schema_history` by hand.
- **Seed data** (provinces, categories, landmarks, badges, challenges, point rules) is part of the migrations and idempotent.

## 4. Backups

The database is the only state that matters (and the media files, section 7.4). Gezgin does not back itself up.

- Use `pg_dump` on a schedule, for example `docker compose exec -T postgres pg_dump -U gezgin -Fc gezgin > gezgin-$(date +%F).dump`, or your
  platform's managed backups with point-in-time recovery. Keep copies on another machine.
- Restore into an empty database with `pg_restore`, then start the backend: Flyway sees the schema as current.
- Media: with the `local` type, back up the volume mounted at `/data/media`; with a bucket, enable object versioning or a lifecycle
  rule at the provider. A photo whose file is missing is shown as unavailable; the database row does not repair itself.
- Test a restore before you need it.
- Account deletion (BR-16.11) removes rows and files for good; a backup still holds them until it expires. Keep backup retention short and say
  so in the privacy policy (H-009).

## 5. Reverse proxy and client addresses

The backend speaks plain HTTP on 8080. Put a TLS-terminating proxy in front and forward everything to it, with the original
`Host` and `X-Forwarded-For`, `X-Forwarded-Proto` headers set by the proxy itself (overwriting any the client sent).

Per-address rate limits (sign-in, registration, code requests, uploads) use the TCP peer address. With the default
`SERVER_FORWARD_HEADERS_STRATEGY=none` every client appears to come from the proxy and the limits trip for everybody. Behind a
trusted proxy set `SERVER_FORWARD_HEADERS_STRATEGY=native` (or `framework`). Do this only when the proxy overwrites
`X-Forwarded-For` and the application port is not reachable from outside the proxy, otherwise a client can forge its address and
dodge the limits. The media URLs given to the app use `GEZGIN_MEDIA_PUBLIC_BASE_URL`, not the proxy headers.

Allow request bodies of at least 6 MiB on `/api/media` (a photo upload is limited by the application, the setting
`media.maxUploadBytes`, 5 MiB by default, plus multipart framing) and about 64 KiB on `/graphql`.

## 6. Scaling notes

- **One instance is the supported baseline.** The rate limiter is in memory per instance (D-022, D-050): with N instances every
  limit is effectively N times larger, and a restart clears the counters. For more than one instance either accept that, or
  replace the limiter store with a shared one (a change in `com.gezgin.common.ratelimit`); nothing else in the backend keeps
  per-instance state.
- **`GEZGIN_RATE_LIMIT_MAX_KEYS_PER_FAMILY`** (default 20000) caps the counters of each key family (per address, per account, per
  email). When a family is full, the oldest are dropped. Raise it in step with the number of simultaneously active users or addresses;
  a counter costs a few hundred bytes.
- **Scheduled jobs are safe to run on several instances.** The monthly close takes a PostgreSQL advisory lock, so one close runs at a
  time and a second instance waits or finds nothing to do (BR-22); the other jobs (media cleanup, challenge generation, the Expo
  receipt poll) are idempotent at the database level, and the receipt poll also holds an advisory lock for the duration of a run.
- **Token secret and clock:** every instance needs the same `GEZGIN_TOKEN_SECRET` and a correct system clock.
- **Memory:** photos are decoded in memory, at most `GEZGIN_MEDIA_IMAGE_MAX_CONCURRENT` at a time, each up to
  `GEZGIN_MEDIA_IMAGE_MAX_PIXELS` (about 64 MB of pixels plus working copies at the default). Give the container at least 1 GiB.
- **Database connections:** each instance uses up to `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` (10); keep the sum under the
  database's `max_connections`.
- **Sessions:** the `user_session` table is not cleaned up by any job. The administrator's active-user statistic (ADM-8) counts the
  sessions started or refreshed in a period, so the rows must stay; an expired row is harmless. If you ever add a cleanup, keep the
  rows of the longest period the statistic is asked for.

## 7. Production adapters: enable and verify

Each adapter sits behind a port with a local adapter that needs no credentials (D-005, D-006), so the backend is complete without
any of them. None of the real services has been called by the build: the first run with a real account is the real verification.
Do these checks once after switching an adapter on. `API` is your public API origin and `docker compose logs backend` stands for
whatever shows the container's log on your platform.

### 7.1 Google Places (HUMAN_TODO H-001, H-014)

Enable: create a Google Cloud project with billing, enable "Places API (New)", create a server key restricted to that API (and to the
server's addresses), then set `GEZGIN_PLACES_PROVIDER=google` and `GEZGIN_PLACES_GOOGLE_API_KEY`. Production refuses to start with
`google` and no key. Details and the storage policy are in `docs/ops/PLACES.md`.

Verify:

1. The start log says "Place provider: Google Places" (and not the warning "no API key is configured"). Sign in as any user and search near Sultanahmet:
   `curl -s API/graphql -H 'Authorization: Bearer <token>' -H 'Content-Type: application/json' -d '{"query":"{ nearbyPlaces(position: {latitude: 41.0054, longitude: 28.9768}) { distanceMeters place { name provinceCode } } }"}'`
   Expect places other than the 25 seeded landmarks.
2. In the database: `select name, province_code, provider from place where provider = 'GOOGLE' limit 5;` must show a Turkish
   place with `provider = GOOGLE` and `province_code = '34'`.
3. A rejected key or an exhausted quota shows in the log as "Place provider call failed (<kind>)"; the key is never logged, and the search then answers with the stored places only.

### 7.2 SMTP (HUMAN_TODO H-006)

Enable: set `SPRING_MAIL_HOST` and `GEZGIN_MAIL_FROM` (both required) plus port, login and the TLS switches of section 2.2. Use your
provider's documented values; the sender address usually has to belong to a domain you verified there (SPF/DKIM).

Verify: register a test account with an address you can read:

```bash
curl -s API/graphql -H 'Content-Type: application/json' -d '{"query":"mutation { register(input: {firstName: \"Test\", lastName: \"User\", username: \"smtp.check\", email: \"you@example.com\", password: \"A-strong-pass-1\", passwordConfirmation: \"A-strong-pass-1\"}) { __typename } }"}'
```

The verification code mail must arrive within a minute, in Turkish by default. If it does not, the log has one line
"Mail delivery failed (<exception type>)" (the cause type, never the address or the code). Delete the test account afterwards
(`deleteAccount`) or let an administrator suspend it. The health endpoint deliberately does not check SMTP, so a mail outage does not
restart the container.

### 7.3 Push (HUMAN_TODO H-003, H-004, H-005)

Enable on the backend: `GEZGIN_PUSH_SENDER=expo`, and `GEZGIN_PUSH_EXPO_ACCESS_TOKEN` only if the Expo project turned on enhanced push
security. The Expo project, the Android FCM credentials (H-004) and the Apple APNs key (H-005) are set up in the Expo account and the mobile
build (`docs/ops/MOBILE_RUN.md`); the backend never sees them. Details of the adapter, the 100-message batches and the receipts are in
`docs/ops/PUSH.md`.

Verify (needs a built app, not Expo Go):

1. Sign in on a development or release build on a real device and allow notifications; the app registers its token
   (`select token, platform from push_token;` shows an `ExponentPushToken[...]`).
2. From a second account follow the first one. The device receives "Yeni takipçi" within seconds.
3. About 15 minutes later `select count(*) from push_receipt;` is back to 0 for that message (the receipt was read), and the log has no
   "Expo push" warning. A token whose app was uninstalled disappears from `push_token` after its receipt reports `DeviceNotRegistered`.
4. The start log line "Push sender: Expo push service" confirms the switch; with `log` the adapter sends nothing.

### 7.4 Cloud media storage (HUMAN_TODO H-007)

By default photos are files in `/data/media` of the container; mount a volume there or they disappear with the container. For production
use a Google Cloud Storage bucket; a Firebase Storage bucket is a Cloud Storage bucket and works the same way (no AWS service is
used, D-006).

Enable:

1. Create a bucket (uniform bucket-level access, **no** public access: every download goes through the backend, which checks who may see
   the photo, and the object names are random and unguessable, D-054). Put it near the server.
2. Create a service account with the role "Storage Object Admin" on that bucket only (it must create, read and delete objects).
3. Either run the backend on a platform where that account is the machine identity (leave the credentials variable empty), or create a
   JSON key and set its whole text as `GEZGIN_MEDIA_STORAGE_GCS_CREDENTIALS_JSON`.
4. Set `GEZGIN_MEDIA_STORAGE_TYPE=gcs` and `GEZGIN_MEDIA_STORAGE_GCS_BUCKET=<bucket>`; optionally `..._GCS_PREFIX=media/` and `..._GCS_PROJECT_ID`.
   Production refuses to start with `gcs` and no bucket, and a key that is not a valid service account key stops the start.
5. Existing local files are not copied: copy `/data/media/<2 characters>/<key>` to `<prefix><key>` in the bucket before switching an installation
   that already has photos.

Verify: upload a photo through the app (or `POST /api/media` with a token), then:

1. `gcloud storage ls gs://<bucket>/<prefix>` (or the console) shows two new objects with 43-character random names (the display version and
   the thumbnail).
2. Opening the photo URL in the app works for the owner and for an allowed viewer; the same URL without a token answers 401, and a direct
   `https://storage.googleapis.com/<bucket>/<name>` request answers 403 or 404 for the public.
3. Delete the photo (`deleteCheckIn` or removing the attachment) and the objects disappear from the bucket right after the transaction commits.
4. A storage error shows in the log as "Cannot store/read/delete a media file (storage error <code>)" without the bucket or object name.

## 8. The administrator and the secrets (HUMAN_TODO H-013)

- Set `GEZGIN_AUTH_ADMIN_EMAIL`, `GEZGIN_AUTH_ADMIN_USERNAME` and `GEZGIN_AUTH_ADMIN_PASSWORD` for the first start (all three or none). The account is
  created and verified at startup, or an existing verified account with that email is promoted (its password is never overwritten). An
  existing unverified account with that email stops the start. The development password `DevAdmin-Local-1` is refused.
- After the first sign-in change the password with `changePassword`, then **remove `GEZGIN_AUTH_ADMIN_PASSWORD` from the environment** (the
  account stays). Keep the variables only if you want a fresh database to get an administrator again.
- How to use the administrator API: `docs/ops/ADMIN_API.md`. An administrator cannot be suspended.
- Generate every secret with a random generator (`openssl rand -base64 48`); keep them in your platform's secret store; rotate the database
  password and the SMTP and API keys when anyone who knew them leaves. Rotating `GEZGIN_TOKEN_SECRET` signs everybody out.
- Nothing in the repository, the image or the logs holds a secret; the logs carry counts and exception types only.

## 9. Dependency advisory audit

The build has not been checked against a vulnerability database (no network in the build runs). When you are online, run a dependency
audit before the first release and then regularly, for example the OWASP Dependency-Check Gradle plugin
(`./gradlew dependencyCheckAnalyze`, add the plugin temporarily or in CI) or your platform's image scanner on `gezgin-backend`
(`docker scout cves gezgin-backend:0.1.0`, or Trivy). Review the findings against the pinned versions in `ARCHITECTURE.md` section 2.1; update
Boot-managed versions with a Spring Boot patch release, and rebuild the image, which also refreshes the base image patch level.

## 10. First deployment checklist

1. Run `bash scripts/verify-backend.sh` (last line `VERIFY-BACKEND: PASS`) and build the image: `docker build -t gezgin-backend:0.1.0 backend`.
2. Generate the secrets: database password, `GEZGIN_TOKEN_SECRET` (at least 32 bytes), the administrator password.
3. Create the database service (PostgreSQL 18) and a backup schedule; note the connection values.
4. Choose the public API origin and set up the TLS proxy; decide `SERVER_FORWARD_HEADERS_STRATEGY` (section 5).
5. Fill in the required variables of section 2.1 and the administrator variables of section 2.3. Leave the optional adapters off.
6. Decide where photos live: a volume at `/data/media`, or a bucket (section 7.4).
7. Start the container. `docker logs` shows the Flyway migrations and the "Production configuration" lines; `GET /actuator/health` answers
   `{"status":"UP"}` and the container becomes `healthy`. A start that fails prints every missing variable by name.
8. Sign in with the administrator (`login`), change the password, remove `GEZGIN_AUTH_ADMIN_PASSWORD`.
9. Switch on and verify the adapters one at a time (sections 7.1 to 7.4): SMTP first, because registration needs it.
10. Replace the placeholder legal and help texts (H-009) and rebuild the image.
11. Point the mobile build at the API origin (`docs/ops/MOBILE_RUN.md`), run the device QA list, and take a first backup.
12. Check that `dev` is nowhere: `SPRING_PROFILES_ACTIVE` is `prod`, and `GET API/dev/clock` answers like any unknown path (404 or 401), never a clock.
