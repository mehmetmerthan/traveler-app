# Architecture

> **Status: LIVING (since P0-02, 2026-11-28).** Sections 1–8 started as the planning session's
> baseline. In task **P0-02** the Coordinator confirmed or amended every choice, pinned exact
> versions in §2 and recorded each deviation in `docs/plan/DECISIONS.md` (D-019 to D-032).
> This file is now the living description of the system and must be kept true as the code evolves.

---

## 1. System overview

```
┌──────────────────────────┐        HTTPS         ┌───────────────────────────────────┐
│ Mobile app (Expo / RN)   │  GraphQL  /graphql   │ Backend (Spring Boot, modular     │
│ iOS + Android, one code  │ ───────────────────► │ monolith)                          │
│ base, TypeScript         │  REST     /api/media │                                    │
└──────────────────────────┘ ◄─────────────────── │  ports ──► adapters                │
                                                   └───────┬───────────────┬───────────┘
                                                           │               │
                                                   ┌───────▼──────┐  ┌─────▼──────────────────┐
                                                   │ PostgreSQL   │  │ External services       │
                                                   │ (Docker)     │  │ places, mail, push,     │
                                                   └──────────────┘  │ media storage           │
                                                                     └─────────────────────────┘
```

One backend process, one database. The backend is the only authority for data and rules.
The mobile app renders, collects input and calls the API; it contains no business rules.

## 2. Stack

"Fixed" rows come from `CONSTRAINTS.md`. "Confirmed" rows were settled in P0-02 on
2026-11-28 against official sources (registries and vendor documentation, never memory);
the sources are listed in §9 and the reasoning for every non-obvious choice is in
`docs/plan/DECISIONS.md` (D-019 to D-032). "Boot-managed" means the version comes from the
Spring Boot 4.2.0 dependency BOM and must not be overridden. Mobile versions marked with `~`
are the Expo SDK 58 ranges: install them with `npx expo install` so they stay SDK-aligned.

### 2.1 Backend

| Area | Choice | Status | Pinned version |
|---|---|---|---|
| Language | Java 25 (LTS), compiled for release 25 with the installed JDK (D-019) | Confirmed | Eclipse Temurin 25.0.5+8 LTS |
| Framework | Spring Boot 4.2 line (requires Java 17–27) | Fixed (Spring Boot) | Spring Boot 4.2.0 · Spring Framework 7.1.0 |
| Build | Gradle wrapper, Kotlin DSL; plugins `org.springframework.boot` and `io.spring.dependency-management` | Confirmed | Gradle 9.9.3 · Boot plugin 4.2.0 · dependency-management plugin 1.1.7 |
| API | Spring for GraphQL over HTTP; small REST surface for media and health; `DateTime` scalar written in-house (D-025) | Confirmed | Spring for GraphQL 2.1.0 · graphql-java 26.1 (Boot-managed) |
| Persistence | Spring Data JPA (Hibernate); native SQL where it is clearer (geo, rankings) | Confirmed | Hibernate ORM 7.4.15.Final (Boot-managed) |
| Migrations | Flyway, SQL migrations, with the `flyway-database-postgresql` module | Confirmed | Flyway 12.11.0 (Boot-managed) |
| Database | PostgreSQL 18; plain latitude/longitude columns, no PostGIS (D-020, D-021) | Fixed (PostgreSQL) | Image `postgres:18.7-trixie` · JDBC driver 42.7.14 (Boot-managed) |
| Security | Spring Security, stateless; HS256-signed JWT access token through Spring Security's OAuth2 JOSE support (Nimbus); rotating opaque refresh token stored only as a hash; Argon2id password hashing (D-024) | Confirmed | Spring Security 7.2.0 (Boot-managed) · Nimbus JOSE+JWT 10.9.1 (transitive) · BouncyCastle `bcprov-jdk18on` 1.87 |
| Validation | Jakarta Bean Validation | Confirmed | Hibernate Validator 9.1.6.Final (Boot-managed) |
| JSON | Jackson 3 (Spring Boot 4 default) | Confirmed | Jackson 3.1.8 (Boot-managed) |
| Mail | Spring Boot mail starter behind a `MailSender` port | Confirmed | Angus Mail 2.0.5 (Boot-managed) |
| Media bucket client | `com.google.cloud:google-cloud-storage` for the Cloud Storage adapter, used only when `gezgin.media.storage.type=gcs` (D-005, D-006: no AWS) | Confirmed (P6-05, D-091) | 2.76.0 (it pulls google-auth-library 1.55.0 and, through the Boot BOM, protobuf 4.36.2) |
| Packaging | Multi-stage `backend/Dockerfile`: Temurin JDK to build the boot jar, Temurin JRE to run, non-root | Confirmed (P6-05, D-091) | `eclipse-temurin:25.0.5_8-jdk-noble` · `eclipse-temurin:25.0.5_8-jre-noble` |
| Scheduling | Spring scheduling; jobs idempotent at the database level | Confirmed | Part of Spring Framework 7.1.0 |
| Rate limiting | Small in-house in-memory limiter in `common`, driven by the injected `Clock`, limits read from configuration (D-022) | Confirmed | No dependency |
| Images | Thumbnailator for resizing and EXIF orientation; TwelveMonkeys ImageIO plugins for robust JPEG and WebP decoding; display version and thumbnail re-encoded as JPEG without metadata (D-023) | Confirmed | Thumbnailator 0.4.21 · TwelveMonkeys `imageio-jpeg` and `imageio-webp` 3.15.3 |
| Tests | JUnit Jupiter, AssertJ, Mockito, Spring Boot Test, Spring GraphQL test, Testcontainers (PostgreSQL module) | Confirmed | JUnit 6.1.3 · AssertJ 3.27.7 · Mockito 5.24.0 · Testcontainers 2.0.5 (all Boot-managed) |

### 2.2 Mobile

| Area | Choice | Status | Pinned version |
|---|---|---|---|
| Platform | Expo SDK 58 (React Native 0.88, React 19.3); Node.js LTS | Fixed (Expo) | `expo` ~58.1.0 · `react-native` 0.88.1 · `react` 19.3.0 · Node.js 24.14.0 (SDK engines `^22.13.0 \|\| ^24.3.0 \|\| ^26.0.0 \|\| >=27.0.0`) |
| Language | TypeScript, strict mode; the SDK 58 template line, not TypeScript 7 (D-032) | Confirmed | `typescript` ~6.0.3 · `@types/react` ~19.3.0 |
| Navigation | Expo Router (file-based, typed routes) | Confirmed | `expo-router` ~58.0.33 |
| Run target | Development build (`expo-dev-client`). Do not depend on Expo Go. | Confirmed | `expo-dev-client` ~58.0.22 |
| API client | Apollo Client 4 with its normalized cache + GraphQL Code Generator client preset (typed documents) (D-027) | Confirmed | `@apollo/client` 4.3.8 · `graphql` 16.15.0 · `rxjs` 7.8.2 · `@graphql-codegen/cli` 8.0.0 · `@graphql-codegen/client-preset` 7.0.1 |
| Client state | Server data lives in the Apollo cache; Zustand for session and UI state (D-028) | Confirmed | `zustand` 5.1.0 |
| Forms | React Hook Form + Zod schemas through `@hookform/resolvers` (D-028) | Confirmed | `react-hook-form` 7.92.0 · `zod` 4.6.7 · `@hookform/resolvers` 7.0.9 |
| Lists | FlashList v2 for feeds and long lists (D-029) | Confirmed | `@shopify/flash-list` ~2.3.2 |
| Images | `expo-image`, `expo-image-picker`, `expo-image-manipulator` | Confirmed | ~58.0.19 · ~58.0.10 · ~58.0.16 |
| Maps | `react-native-maps` with the Google provider on both platforms (keys through the config plugin options `androidGoogleMapsApiKey` / `iosGoogleMapsApiKey`, read from environment variables in `app.config`); clustering done in JS | Fixed (Google Maps) | `react-native-maps` 1.29.11 |
| Location | `expo-location` (foreground only) | Confirmed | ~58.0.23 |
| Push | `expo-notifications` | Confirmed | ~58.1.10 |
| Storage | `expo-secure-store` for tokens; AsyncStorage for non-sensitive preferences only (D-031) | Confirmed | `expo-secure-store` ~58.0.3 · `@react-native-async-storage/async-storage` 2.2.0 |
| Network status | NetInfo for the offline banner and retry affordances (D-031) | Confirmed | `@react-native-community/netinfo` 12.0.1 |
| i18n | `i18next` + `react-i18next` + `expo-localization` | Confirmed | `i18next` 27.2.10 · `react-i18next` 18.0.3 · `expo-localization` ~58.0.5 |
| Motion | `react-native-reanimated` (with `react-native-worklets`) and `react-native-gesture-handler`; confetti is a small custom Reanimated component (D-030) | Confirmed | `react-native-reanimated` 4.7.1 · `react-native-worklets` 0.13.0 · `react-native-gesture-handler` ~3.3.0 |
| Vector art | `react-native-svg` | Confirmed | 15.16.0 |
| Tests | Jest with the `jest-expo` preset + React Native Testing Library (D-032) | Confirmed | `jest-expo` ~58.0.16 · `jest` 30.5.2 · `@types/jest` 30.0.0 · `@testing-library/react-native` 14.1.0 with its peer `test-renderer` 1.3.1 |
| Quality | ESLint flat config with `eslint-config-expo`, Prettier, `expo-doctor` (D-032) | Confirmed | `eslint` 9.39.5 · `eslint-config-expo` ~58.0.4 · `prettier` 3.10.1 · `eslint-config-prettier` 10.1.9 · `expo-doctor` 1.21.9 (run through `npx --yes expo-doctor@1.21.9`) |

Rules for mobile dependencies:

- Install Expo-managed packages with `npx expo install` so versions match the SDK.
- Before adding any native module, confirm it supports the pinned SDK and the New
  Architecture, and that it works with config plugins (no manual native edits).
- Prefer Expo SDK modules, then widely used libraries. Avoid niche or unmaintained packages:
  nothing can be tried on a device during this run, so boring and well-documented wins.
- How a new project is created for the pinned SDK (template flag, defaults) must be taken
  from current Expo documentation or the Expo skills, not from memory.

### 2.3 Local infrastructure

Docker Compose in `infra/`: PostgreSQL and a development mail catcher. Use non-default host
ports to avoid clashing with services already on the machine. Named volumes; health checks;
no secrets beyond local development defaults.

| Service | Image (pinned) | Notes |
|---|---|---|
| Database | `postgres:18.7-trixie` | Debian (glibc) variant for predictable collation and locale behavior. From PostgreSQL 18 the official image keeps data under `/var/lib/postgresql/18/docker`; mount the named volume at `/var/lib/postgresql`. The same image is used by Testcontainers. |
| Mail catcher | `axllent/mailpit:v1.34.0` | SMTP sink with a web UI and an HTTP API; the API smoke reads verification codes from it (D-026). |

## 3. Backend design

### 3.1 Style

A **modular monolith**: one deployable, split into feature modules with explicit boundaries.

- Base package: `com.gezgin` (see DECISIONS D-008).
- Each module: `api` (GraphQL controllers, REST controllers, DTOs) → `application` (use
  cases, transactions) → `domain` (entities, rules, ports) → `infrastructure` (JPA
  repositories, adapters).
- A module calls another module only through that module's public application interface or
  by reacting to its domain events. No reaching into another module's repositories or entities.
- Business rules live in `application`/`domain`, never in controllers.

### 3.2 Modules

| Module | Responsibility | Main PRD / BR references |
|---|---|---|
| `common` | Errors, clock, ids, pagination, config access, rate limiting, i18n helpers | BR-1, BR-2, BR-22 |
| `identity` | Accounts, credentials, verification, sessions, roles, account deletion | PRD §4; BR-16 |
| `profile` | Profile data, privacy flag, hometown, social links, user stats read model | PRD §12–13, §19; BR-8 |
| `media` | Upload, validation, processing, storage port, cleanup | BR-17 |
| `place` | Places, categories, provinces, provider port, search, explore, city pages | PRD §7.1–7.3, §10–11; BR-18, BR-19 |
| `checkin` | Check-in lifecycle, validation, visits, visited-map data | PRD §7, §16, §26; BR-3, BR-5, BR-6 |
| `social` | Follow, requests, blocking, **visibility policy** | PRD §14–15, §27; BR-12 |
| `feed` | Home feed, likes, comments | PRD §6, §8–9; BR-13, BR-14 |
| `notification` | In-app notifications, preferences, device tokens, push port | PRD §23; BR-15 |
| `gamification` | Points ledger, badges, challenges, leaderboards, monthly close, statistics | PRD §17–22, §24; BR-4, BR-7, BR-9–11, BR-21 |
| `moderation` | Reports, feedback | PRD §27; BR-20 |
| `admin` | Admin API, audit log, usage statistics | PRD §30; BR-20 |

### 3.3 Cross-cutting rules

- **Time:** inject `java.time.Clock`; never call `now()` without it. Store `Instant` (UTC).
  The app timezone is configuration (BR-1.1).
- **Transactions:** the check-in pipeline (BR-5) is one transaction. Side effects that must
  not roll back business data (push, mail) run after commit.
- **Domain events:** in-process events decouple modules, for example `CheckInCreated`,
  `CheckInDeleted`, `BadgeEarned`, `ChallengeCompleted`, `FollowCreated`. Gamification joins
  the check-in transaction synchronously; notification delivery listens after commit.
- **Ports for everything external** (C-16): `PlaceProvider`, `MailSender`, `PushSender`,
  `MediaStorage`. Each has a local/fake adapter selected by configuration and used in tests.
- **Errors:** domain failures are typed exceptions mapped in one place to GraphQL errors with
  a stable `extensions.code` (API_CONTRACT §5). No stack traces or SQL in responses.
- **Configuration:** tunable values of BR-2 are stored in the database with typed access and
  sensible defaults, editable through the admin API.
- **Migrations:** one Flyway migration per schema change; never edit an applied migration.
  Seed data uses idempotent migrations or loaders.
- **IDs:** UUIDs generated by the application; exposed as GraphQL `ID`.
- **Counters:** denormalized counters (likes, comments, followers, stats) are updated in the
  same transaction as the fact they count.
- **Jobs:** monthly close, challenge instance generation, media cleanup. Each is idempotent,
  also runs a catch-up at startup, and can be triggered from tests with a fixed clock.

### 3.4 Geo queries

Nearby search and distance checks need great-circle distance. Decided in P0-02 (D-021):
**plain latitude/longitude columns** (`double precision`, WGS 84 degrees) with a B-tree index,
a **bounding-box prefilter** in SQL and an exact **haversine** distance (Earth radius
6 371 008.8 m) for filtering and ordering. PostGIS is not used. One Java helper in `common`
computes distance for validation (check-in radius, landmark zones, speed checks) and it is
unit-tested against known distances; the SQL expression used for nearby ordering is tested
to agree with it.

## 4. Mobile design

### 4.1 Layout

```
mobile/
  app/                    Expo Router routes only — thin files that render feature screens
    (auth)/               signed-out flows
    (app)/(tabs)/         the five tabs
    (app)/...             pushed and modal screens
  src/
    features/<feature>/   screens, components, hooks, GraphQL documents, tests
    ui/                   design system: theme tokens, primitives, components
    lib/                  api client, session, i18n, permissions, media, formatting, storage
    graphql/              generated code — never edited by hand
    locales/              tr.json, en.json
  assets/
```

Features mirror backend modules: `auth`, `profile`, `checkin`, `places`, `feed`, `social`,
`explore`, `notifications`, `badges`, `challenges`, `leaderboard`, `map`, `settings`.

### 4.2 Rules

- Route files stay thin; logic and layout live in `src/features`.
- Styling uses theme tokens only. No raw colors, font sizes or spacing numbers outside
  `src/ui/theme` (enforced by lint or a test).
- Every user-visible string goes through i18n. Turkish and English files stay in sync
  (a test fails on missing keys).
- All server access goes through generated, typed GraphQL documents. No hand-written
  response types.
- No business numbers on the device: point values, radii and limits always come from the
  server (PTS-3). The device may pre-validate for UX but the server decides.
- Every data screen implements loading (skeleton), empty, error-with-retry and offline states.
- Lists paginate. Mutations are safe to retry (idempotency keys where the contract has them).
- Tokens live in secure storage. Nothing sensitive goes into plain key-value storage (TECH-1, TECH-2).
- Permissions are requested at the moment of need with a rationale and a graceful denied state (PRD §5).
- Location is read in the foreground, on demand. No background tracking (MAP-8).

## 5. API

GraphQL at `/graphql` (queries and mutations; no subscriptions in this version — the app
refreshes on focus and on push). Media upload and download use REST under `/api/media`.
All conventions, the error-code catalog and the operation inventory are in `API_CONTRACT.md`.
The schema files in the backend are the single source of truth for the contract.

## 6. Security and privacy

- **Authentication:** bearer access token on every request except the explicit public
  operations (API_CONTRACT §3). Refresh rotation with reuse detection (BR-16.8).
- **Authorization:** checked in the application layer for every operation. Content
  visibility is decided only by the visibility policy in `social` (BR-12.8). GraphQL root
  fields are denied by default: only methods annotated `@PublicOperation` run without an
  authenticated principal (D-034); a bad or expired token on `/graphql` makes the request
  anonymous instead of failing at HTTP level.
- **GraphQL hardening:** maximum query depth and complexity, bounded page sizes,
  introspection disabled outside development, no field suggestions in production errors. Outside the `dev`
  profile a request graphql-java rejects (syntax, validation, coercion) is answered with one generic message and no
  locations, so no type, field or argument name leaks (P6-02). The limits (depth 15, complexity 500, 10 root fields)
  come from `GezginProperties`. Page sizes are 1 to 50 (200 for the administrator's leaderboard archive). The
  complexity limit is not weighted by `first`: page sizes are capped, and per-row reads are batched
  (`@BatchMapping`), so a page costs a constant number of statements.
- **Input:** validate lengths, formats and ownership server-side for every argument.
- **Abuse:** rate limits on authentication, codes, check-ins, comments, follows (`follow.maxPerHour`, BR-12.2) and
  reports. Likes, blocks, profile edits and accepting a request are not limited: each is idempotent, bounded by the
  relationships it acts on, and carries no notification or cost that grows with repetition (P6-02, D-088).
- **Secrets:** only via environment variables; startup fails when the token signing key is blank outside `dev` and
  `test`; the `dev` profile listens on loopback only and refuses a network-facing bind address while the published
  development key or administrator password is in use (`DevNetworkGuard`); `.env` files are git-ignored; an `.env.example`
  with placeholders is committed (TECH-4, C-22).
- **Passwords:** adaptive hashing; never logged. The configured administrator password has the BR-16.4 rule and a
  minimum of 12 characters.
- **Media:** unguessable object keys (256-bit random, different for the display version and
  the thumbnail); every upload is re-encoded to JPEG from its pixels, so EXIF, GPS and other
  metadata never reach storage; images over a pixel limit are refused from the header before
  decoding. URLs are returned only inside authorized API responses, and downloads also need a
  valid bearer token and are authorized on every request (decided in P2-05, D-054): the owner
  always, an avatar or cover for any signed-in user while the owner is visible, a check-in
  photo only when the visibility policy shows the owner's content to the caller, an unattached
  upload only to its owner. A URL seen while content was visible therefore stops working when
  the content becomes hidden; only copies already cached on a device remain (`private` cache
  headers). Unknown, hidden and missing files answer the same 404.
- **Location privacy:** the device position used for validation is never exposed (BR-3.11).
- **Logging:** structured, no tokens, passwords, codes or precise device positions.
- **Admin:** role-gated, fully audited (BR-20.4).

## 7. External services

| Capability | Port | Local / test adapter | Production adapter | Needed from the owner |
|---|---|---|---|---|
| Place data | `PlaceProvider` | Database-backed provider over seeded and cached places | Google Places API (`GooglePlacesProvider`, `gezgin.places.provider=google`) | Server API key with billing |
| Map display | mobile map component | cannot be verified in this run | Google Maps SDK for Android and iOS | Android and iOS map keys |
| Email | `MailSender` | Dev mail catcher in Docker; in-memory in tests | Any SMTP provider (`SmtpMailSender`, the default transport) | SMTP credentials |
| Push | `PushSender` | Logging sender | Expo push service (`ExpoPushSender`, `gezgin.push.sender=expo`; uses FCM and APNs; receipts polled, D-071) | Expo project, Firebase project, Apple push key |
| Media storage | `MediaStorage` | Local disk volume | Google Cloud Storage or Firebase Storage (`GcsMediaStorage`, `gezgin.media.storage.type=gcs`; P6-05, D-091) | Bucket and service account |

Every item in the last column is tracked in `docs/plan/HUMAN_TODO.md`. The production
adapters are implemented and unit-tested against fakes or recorded shapes where practical,
and switched on by configuration once credentials exist. Their real-world behavior is
explicitly listed as unverified in the handoff.
How to switch each one on and check it: `docs/ops/DEPLOYMENT.md` section 7.

## 8. Repository layout

```
/backend      Spring Boot application
/mobile       Expo application
/infra        Docker Compose and local environment files
/scripts      Helper and verification scripts (Bash; run with Git Bash on Windows)
/docs         This documentation
/.claude      Agent definitions and settings (do not edit during the run)
CLAUDE.md     Entry point for every agent
```

## 9. Decisions and pinned versions

*(Filled in by P0-02 and kept current. Summarize here; the reasoning lives in DECISIONS.md.)*

**Choices settled in P0-02 (2026-11-28)**

- Java 25 LTS instead of the baseline 21, because it is the installed LTS JDK and inside
  Spring Boot 4.2's supported range (D-019).
- PostgreSQL 18.7, not the nine-day-old 19.0, which Flyway has not verified yet (D-020).
  Geo uses plain coordinates and haversine, without PostGIS (D-021).
- In-house rate limiter (D-022); Thumbnailator + TwelveMonkeys for images (D-023); JOSE
  access tokens, hashed opaque refresh tokens and Argon2id passwords (D-024); in-house
  `DateTime` scalar (D-025); Mailpit as mail catcher (D-026).
- Apollo Client 4 + GraphQL Code Generator client preset, with `graphql` 16 (D-027);
  Zustand, React Hook Form and Zod (D-028); FlashList (D-029); custom Reanimated confetti
  (D-030); AsyncStorage and NetInfo (D-031); SDK 58 template toolchain lines (D-032).
- Unchanged baseline: Expo SDK 58 with development builds (D-016), Spring for GraphQL (D-003),
  backend-owned authentication (D-004), ports with local adapters (D-005), no AWS (D-006).

**Conventions settled while building Phase 0**

- Local stack: project `gezgin`, ports 55432 / 51025 / 58025 on 127.0.0.1, reset with
  `dev-down.sh --reset` (D-033). Backend `dev` profile on port 58080.
- Backend skeleton: `@PublicOperation` registry and deny-by-default (D-034); graphql-java
  rejections → `VALIDATION_FAILED`, `DateTime` in UTC with millisecond precision, enum
  `Language { TR EN }`, system operations in `com.gezgin.common.system` (D-035); runtime
  settings in `app_config` over code defaults for every BR-2 key, read through
  `RuntimeSettings` (D-036).
- Mobile skeleton: routes in `mobile/app/`, map keys from environment variables, codegen
  client preset settings, `codegen:check` without touching the tree (D-037).
- Gates always re-execute tests and always run both halves (D-038).

**Conventions settled in Phase 1 (mobile)**

- Design direction "Çini", light theme only (D-040); Bricolage Grotesque and Figtree, MaterialCommunityIcons (D-041); tokens enforced by the `gezgin/no-raw-style-values` ESLint rule and doc-parsing tests (D-042).
- Component library of 43 components behind `@/ui`, `Modal`-based overlays, one toast at a time (D-043).
- Navigation: custom tab bar with the check-in action, `Stack.Protected` auth gate over a Zustand session store, typed route builders in `src/lib/routes.ts` (D-044).
- Infrastructure: injected-refresher auth link, `AppError` with localized messages for every code, NetInfo connectivity, permission helpers, image service, Reanimated confetti, Hermes-safe formatting (D-045).
- DESIGN_SYSTEM section ownership by task (D-039).

**Conventions settled in Phase 2 (identity, profile, media)**

- Identity contract and behavior: public operations, sign-in after verification and reset,
  email-keyed limits without enumeration (D-046); `EMAIL_NOT_VERIFIED` carries the email
  (D-048); access tokens carry the session id and every authenticated request re-checks the
  account and the session (D-047); refresh-token families, HMAC code hashes, Argon2id, mail
  after commit, admin bootstrap, `AccountDataEraser` hooks for deletion (D-049).
- Abuse limits partitioned by key family with per-address-first counting, IPv6 /64 keys,
  10 root fields per operation, 64 KiB `/graphql` bodies (HTTP 413) (D-050).
- Profile, settings and media contract (D-052) and implementation (D-054): `VisibilityPolicy`
  in `social` is the single visibility decision point; media downloads need a token and a
  per-request visibility check; route-specific filters match the decoded routed path
  (`RequestPaths`); `GEZGIN_MEDIA_PUBLIC_BASE_URL` is required in production.
- Mobile: real session with an `unreachable` state (D-051); profile and settings conventions,
  language persisted on the device and sent as `Accept-Language` (D-053).

**Conventions settled in Phase 3 (places, check-ins, personal map)**

- Contract (D-056): every returned `Place` has an internal id (provider results are stored when
  a search returns them); search results are bounded lists; eligibility and its reason are
  readable only in the author's `CheckInResult`; the device position is never output; rule
  values reach the app only through `checkInRules` and error details.
- Places (D-057): `PlaceProvider` with the default database adapter and a Google Places (New)
  adapter switched on by `GEZGIN_PLACES_PROVIDER` and a key; landmark positions verified
  against Wikidata and OpenStreetMap; provider data refreshed after `places.cacheRefreshDays`;
  one distance helper in `common.geo` with an SQL twin; Turkish-aware `TextFolding`;
  `PlaceDirectory` is the public entry for other modules (effective radius, region fields).
- Check-ins (D-060): BR-3 in order with replay first; one global lock order
  `user_account` → `user_stats` → check-in → media for create, edit and delete; synchronous
  in-transaction `CheckInCreated` / `CheckInDeleted` events with a `CheckInAwards` accumulator
  stored as `checkin.awards` — the hook Phase 5 points, badges and challenges join; every
  check-in read goes through `CheckInAccess`, the only caller of `VisibilityPolicy` there.
- Visit map (D-062): `user_place_visit` read with a constant number of statements; cities per
  BR-1.3 keyed by province or `CC:adminArea`; CLDR country names.
- Mobile (D-058, D-059, D-061, D-063): per-session `clientRequestId` and safe retry; rule values
  only from the server (guard test); `MapSurface` is the only importer of `react-native-maps`
  (Google on Android, the system map on keyless iOS builds); one `CheckInCard` and one
  `CheckInFields` fragment for every list; in-house grid clustering for the visit map; the map
  never requests the device location (guard test).

**Conventions settled in Phase 4 (social)**

- Contract (D-064): follow operations return `FollowPayload { user, viewer }`; a blocked user is
  `NOT_FOUND` everywhere except the viewer's own blocked list; one flat `Notification` type for all
  eight BR-15.1 types with a `target` enum; counts may exceed the visible lists.
- Privacy core (D-066): `VisibilityPolicy` is the single decision point in Java and as SQL predicates
  (`foundSql`, `contentVisibleSql`) that are tested to agree; every user-content read uses it; the
  BR-12.7 matrix is one parameterized suite and a schema-driven test fails on any unclassified field
  or path. One lock order for every path: deletion lock (`AccountDataEraser.prepare`), social graph
  lock, account rows, stats rows (SQL order), check-in rows, media.
- Feed, likes, comments (D-069): keyset feed filtered in SQL; likes and comments of deleted
  check-ins stay inert; blocks hide rather than delete; one GraphQL instrumentation rejects control
  characters in every text argument.
- Notifications and push (D-071): created from in-transaction events inside savepoints (never
  failing the business operation), hidden at read time by one predicate, push after commit through
  the `PushSender` port (logging by default, Expo adapter by configuration), tokens per device
  removed with their sessions.
- Search and reports (D-073): Turkish folding in SQL (`gezgin_fold`), popularity as a
  viewer-independent 30-day aggregate, reports de-duplicated per reporter and target.
- Mobile (D-065, D-067, D-068, D-070, D-072): relationships and visibility only from server fields;
  race-safe optimistic likes; feed refresh merges; Explore never forces a location prompt; push
  permission only from the notification center's invitation; a generic cache cleanup after a block.

**Conventions settled in Phase 5 (gamification)**

- Contract (D-074): five schema files; a user's whole badge page in one call; one definition per
  monthly winner badge, earned once per month (`UserBadge.month`); artwork keys derived from the
  badge code. Badges, badge progress and statistics are content of their user: hidden means empty
  lists with `isContentHidden` (null for statistics), and a blocked or suspended user is `NOT_FOUND`.
- Points (D-076): `PointLedger` is the only writer of the ledger, the point totals and the monthly
  rows. Awards are idempotent by the BR-4.3 key. Reversals are `REVERSAL` rows, with generations
  so that a reversed first-visit bonus can be earned again. A finalized month never changes. The
  check-in listeners run in one transaction in a fixed order: points 100, badges 200, challenges
  300. Their outcome is kept in `CheckInAwards` and replayed for a repeated request.
- Badges (D-075, D-080): definitions are data, and rewards default to the tier's `point_rule`
  amount. A badge is earned once and never revoked, and is evaluated after points in the check-in
  transaction. A flagged check-in earns no landmark or city badge (BR-7.4 clarified). The engine's
  public entry points are `grantReward`, `reevaluate` and `grantMonthlyWinner`.
- Challenges (D-082): templates with monthly instances, created idempotently by a job, a startup
  catch-up and inside a check-in. Enrollment is lazy. Progress is always recounted from the stored
  check-ins. A challenge completes exactly once, and expiry is decided at read time.
- Leaderboards and the monthly close (D-083): dense ranks over the rows the viewer can see, keyset
  cursors that carry the rank, and the BR-2 page size. The close is one transaction per month,
  behind a month gate that every ledger award shares. The frozen archive keeps no identity. A late
  award for a closed month reaches only the ledger and the total.
- Statistics (D-084): every non-deleted check-in counts, as in the profile counters. All figures
  come from one read-only snapshot and use the visit map's single city key.
- Mobile (D-075, D-077, D-078, D-079, D-081):
  - One `BadgeArt` renderer draws every badge from its key, group and tier.
  - The check-in result shows the server's point lines and total, then celebrates badges, then
    challenges.
  - A per-user device record ensures that no completion is celebrated twice and that history is
    never replayed on a new device.
  - Another user's Overview shows badges and statistics, with the visibility of badges.
  - The leaderboard has in-screen audience and period controls, a podium of server ranks 1 to 3,
    and the viewer's row in place or pinned.

**Compatibility checked**

- Expo SDK 58 (`expo` 58.1.0) ↔ React Native 0.88.1 ↔ React 19.3.0 ↔ Node.js 24.14.0: the
  SDK's `bundledNativeModules.json` and its `engines` field
  (`^22.13.0 || ^24.3.0 || ^26.0.0 || >=27.0.0`).
- Spring Boot 4.2.0 ↔ Java 25 ↔ Gradle 9.9.3: Boot 4.2.0 requires Java 17 up to and including
  27 and supports Gradle 8.14+ and 9.x; Gradle runs on Java 25 since 9.1.0.
- PostgreSQL 18.7 ↔ Flyway 12.11.0 ↔ JDBC driver 42.7.14: Flyway's PostgreSQL page lists
  verified versions 9.2 to 18 (page updated 2026-11-19).
- `eslint-config-expo` 58 depends on `eslint-plugin-react` 7.37.x and `eslint-plugin-import`
  2.32.x, whose ESLint peer range ends at 9, hence ESLint 9.39.5 and not 10.
- Apollo Client 4.3.8 and GraphQL Code Generator 8 accept `graphql` 16 and 17. React Native
  Testing Library 14 requires its peer `test-renderer`; `jest-expo` 58 accepts Jest 29 or 30.

**Where each version was confirmed (all on 2026-11-28)**

| Versions | Source |
|---|---|
| Spring Boot, Boot Gradle plugin, Spring for GraphQL, Flyway, Testcontainers, PostgreSQL JDBC, Thumbnailator, TwelveMonkeys, BouncyCastle | Maven Central `maven-metadata.xml` (repo1.maven.org) and the Gradle Plugin Portal metadata |
| Everything marked Boot-managed (Spring Framework, Spring Security, graphql-java, Hibernate, Hibernate Validator, Jackson, Angus Mail, Flyway, JUnit, AssertJ, Mockito, Testcontainers, JDBC driver) | `spring-boot-dependencies-4.2.0.pom` on Maven Central |
| Nimbus JOSE+JWT | `spring-security-oauth2-jose-7.2.0.pom` on Maven Central |
| Boot's Java and Gradle requirements | docs.spring.io/spring-boot/system-requirements.html |
| Gradle 9.9.3 and Gradle's Java compatibility | services.gradle.org/versions/current; docs.gradle.org/current/userguide/compatibility.html |
| PostgreSQL 19.0 and 18.7 release status | postgresql.org/support/versioning/ |
| Flyway's verified PostgreSQL versions | documentation.red-gate.com, Flyway "PostgreSQL Database" page |
| Docker image tags `postgres:18.7-trixie`, `axllent/mailpit:v1.34.0` | Docker Hub tag API (hub.docker.com/v2/repositories/...) |
| Java 25.0.5, Node.js 24.14.0, Docker 29.9.2, Compose v5.6.1 | Installed toolchain (P0-01 progress-log entry) |
| `expo` 58.1.0 and all SDK-aligned mobile versions (`~58.x`, `react-native`, `react`, maps, Reanimated, worklets, FlashList, AsyncStorage, NetInfo, `react-native-svg`, `jest-expo`, `eslint-config-expo`) | npm registry `dist-tags`; `expo@58.1.0/bundledNativeModules.json` (via cdn.jsdelivr.net) |
| `typescript` ~6.0.3 and `@types/react` ~19.3.0 | `expo-template-default@58.0.36/package.json` (the SDK 58 default template) |
| Jest and React Native Testing Library installation | docs.expo.dev/develop/unit-testing/ |
| Google Maps keys for `react-native-maps` on Android and iOS | docs.expo.dev/versions/latest/sdk/map-view/ |
| All other npm packages (Apollo, `graphql`, codegen, Zustand, React Hook Form, Zod, resolvers, i18next, react-i18next, RNTL, `test-renderer`, Jest, ESLint, Prettier, `expo-doctor`) and their peer ranges | npm registry (`npm view <package> version peerDependencies`) |

## 10. Known limitations

*(Keep current. Seeded by the planning session.)*

- Nothing was run on a device; all native behavior is unverified until the owner tests it.
- Production adapters for places, mail, push and media storage are unverified without credentials.
- Day/night and calendar rules use one app timezone (BR-1.1).
- No real-time updates; data refreshes on focus, pull-to-refresh and push.
- Android 7–8 (API 24–27) draws no `boxShadow`; hierarchy relies on tone, borders and the check-in button's ring there (D-042).
- Bottom sheets close by scrim tap, Android back and the VoiceOver escape gesture, not by swiping (D-043).
- Hermes guarantees only `Intl.NumberFormat` and `Intl.DateTimeFormat`; relative times, plural categories and number separators use explicit tables and i18next strings (D-045).
- The in-memory rate limiter is per backend instance (D-022); a determined attacker with many
  addresses can fill one limiter family for one window (D-050).
- Media files whose deletion fails after commit stay on disk, unreachable (no file sweeper, D-054).
- Media are stored on local disk unless the bucket adapter is switched on (`GEZGIN_MEDIA_STORAGE_TYPE=gcs`, H-007); it is tested against a fake client only, and files already on disk are not migrated automatically (docs/ops/DEPLOYMENT.md section 7.4).
- The backend is packaged as one container image (`backend/Dockerfile`) and runs as one instance by default; the rate limiter and its counters are per instance (docs/ops/DEPLOYMENT.md section 6). No dependency vulnerability audit has been run (no network in the build; DEPLOYMENT section 9).
- The Google Places adapter has never made a live call (no key in the run); it is tested
  against documented response shapes only (D-057, H-001).
- Stale Google place rows are kept, not deleted, because check-in history references them;
  they are refreshed before being served again (D-057, H-014).
- Place text matching scans folded `LIKE` patterns without trigram indexes; revisit if the
  `place` table grows into the hundreds of thousands (D-057).
- `placeCheckIns` examines at most 1000 rows per request; a long stretch of hidden check-ins
  can yield an empty page with `hasNextPage: true` and a continuation cursor (D-060).
- A deleted check-in still counts for the travel check of the next one, so deleting a mistaken
  check-in does not clear an implausible-travel flag (D-060).
- Account deletions are serialized by one advisory lock (a deadlock between mutually
  following accounts deleted at once was reproduced and removed this way); fine at the
  expected volume, revisit for high deletion rates (D-066).
- Follower and following counts include suspended followers that the lists omit, so a count
  can exceed the visible list (BR-12.5, D-066); the same holds for like and comment counts (D-064).
- Expo push receipts are polled about 15 minutes after a send, and a `DeviceNotRegistered`
  receipt removes the token (P6-05, D-091; tested against a fake sender). The live Expo push
  service, the Places API and a real Cloud Storage bucket have never been called in this run.
- The monthly close runs every 10 minutes after a 5-minute grace, so a month's winners are
  announced up to about 15 minutes after midnight in the app timezone. A check-in that commits
  after its month was closed still adds to the total, but not to the closed month (D-083).
- Leaderboard ranks are dense over the rows the viewer can see, so two viewers with different
  blocks can see different ranks for one user (by design). A mid-table viewer's own rank is a
  count proportional to the rank (about 10 ms at 10 000 ranked users); revisit at much larger
  user counts (D-083).
- The statistics streak reads all of one user's non-deleted check-ins; a partial index is the
  next step if one user's check-ins grow very large (D-084).
- Challenge celebrations are recorded per device: a completion that happened on another device
  before this device first opened the app is never celebrated (D-079).
- Badge artwork is the in-house SVG set until final art is supplied (D-075, H-011).
- The admin API has no web panel (OVR-5), no rate limit of its own and no separate two-step confirmation; it is guarded by the role and the audit log (P6-01).
- Two admin read models join tables of other modules instead of calling them: the report list (the summary of a target) and the active-user statistic (`user_session` and `checkin`). Both are read-only aggregates.
- The fields of a provider place that an administrator edited stay frozen over a provider refresh (D-057); the other fields keep following the provider, so only content the administrator owns outlives the 30-day window. A field is never un-edited through the API (P6-01).
- The audit log is append-only for the application and by a trigger, but not against the database owner (`TRUNCATE` and dropping the trigger are possible); protect the database role (P6-01).
- The follow limit (`follow.maxPerHour`) is a fixed one-hour window in the in-memory limiter, so it restarts with
  the instance and a burst can straddle two windows (at most twice the limit in a short span); it is an abuse brake,
  not an exact quota (D-022, D-088).
- A caller who counts followers and compares with the list can tell that some followers are suspended or blocked
  (the count-minus-list hint, BR-12.5, D-066); accepted by the audit of P6-02.
