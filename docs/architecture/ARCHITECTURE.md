# Architecture

> **Status: BASELINE → LIVING.** Sections 1–8 are the planning session's recommended baseline.
> In task **P0-02** the Coordinator confirms or amends every choice, pins exact versions in §2,
> and records each deviation in `docs/plan/DECISIONS.md`. After that this file is the living
> description of the system and must be kept true as the code evolves.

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

"Fixed" rows come from `CONSTRAINTS.md`. "Baseline" rows are recommendations to confirm in
P0-02. Version facts were checked on 2026-11-28 and **must be re-verified** against official
sources before pinning — never pin from memory.

### 2.1 Backend

| Area | Choice | Status | Pinned version (fill in P0-02) |
|---|---|---|---|
| Language | Java, target release 21 (use the installed JDK if it is 21 or newer) | Baseline | TBD |
| Framework | Spring Boot, latest stable line (4.2.x at planning time; needs Java 17+) | Fixed (Spring Boot) | TBD |
| Build | Gradle with wrapper, Kotlin DSL | Baseline | TBD |
| API | Spring for GraphQL over HTTP; small REST surface for media and health | Baseline | — |
| Persistence | Spring Data JPA (Hibernate); native SQL where it is clearer (geo, rankings) | Baseline | — |
| Migrations | Flyway, SQL migrations | Baseline | TBD |
| Database | PostgreSQL, latest stable major; PostGIS for distance queries if adopted | Fixed (PostgreSQL) | TBD |
| Security | Spring Security, stateless; signed access token + rotating opaque refresh token | Baseline | — |
| Validation | Jakarta Bean Validation | Baseline | — |
| Mail | Spring Mail behind a `MailSender` port | Baseline | — |
| Scheduling | Spring scheduling; jobs idempotent at the database level | Baseline | — |
| Rate limiting | Library or small in-house component; decide in P0-02 | Baseline | TBD |
| Images | Pure-Java image library for resize, re-encode and metadata stripping | Baseline | TBD |
| Tests | JUnit 5, AssertJ, Spring Boot Test, Spring GraphQL test, Testcontainers (PostgreSQL) | Baseline | TBD |

### 2.2 Mobile

| Area | Choice | Status | Pinned version (fill in P0-02) |
|---|---|---|---|
| Platform | Expo SDK, latest stable (SDK 58 with React Native 0.88 at planning time; needs Node 22.13+, 24.3+ or 26+) | Fixed (Expo) | TBD |
| Language | TypeScript, strict mode | Baseline | TBD |
| Navigation | Expo Router (file-based) | Baseline | — |
| Run target | Development build (`expo-dev-client`). Do not depend on Expo Go. | Baseline | — |
| API client | A GraphQL client with normalized cache + GraphQL Code Generator (typed documents). Pick the client in P0-02. | Baseline | TBD |
| Client state | Server data lives in the GraphQL cache; a small store for session and UI state | Baseline | TBD |
| Forms | Form library + schema validation | Baseline | TBD |
| Lists | A virtualized list suited to long feeds | Baseline | TBD |
| Images | `expo-image`, `expo-image-picker`, `expo-image-manipulator` | Baseline | — |
| Maps | `react-native-maps` with the Google provider on both platforms; clustering done in JS | Fixed (Google Maps) | TBD |
| Location | `expo-location` (foreground only) | Baseline | — |
| Push | `expo-notifications` | Baseline | — |
| Storage | `expo-secure-store` for tokens; a key-value store for non-sensitive preferences only | Baseline | — |
| i18n | `i18next` + `expo-localization` | Baseline | TBD |
| Motion | `react-native-reanimated`; confetti via a maintained library or custom | Baseline | TBD |
| Vector art | `react-native-svg` | Baseline | — |
| Tests | Jest (`jest-expo`) + React Native Testing Library | Baseline | TBD |
| Quality | ESLint (Expo config), Prettier, `expo-doctor` | Baseline | — |

Rules for mobile dependencies:

- Install Expo-managed packages with `npx expo install` so versions match the SDK.
- Before adding any native module, confirm it supports the pinned SDK and the New
  Architecture, and that it works with config plugins (no manual native edits).
- Prefer Expo SDK modules, then widely used libraries. Avoid niche or unmaintained packages:
  nothing can be tried on a device during this run, so boring and well-documented wins.
- How a new project is created for the pinned SDK (template flag, defaults) must be taken
  from current Expo documentation or the Expo skills, not from memory.

### 2.3 Local infrastructure

Docker Compose in `infra/`: PostgreSQL (with PostGIS if adopted) and a development mail
catcher. Use non-default host ports to avoid clashing with services already on the machine.
Named volumes; health checks; no secrets beyond local development defaults.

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

Nearby search and distance checks need great-circle distance. Decide in P0-02 between
PostGIS (`geography` column + spatial index) and plain latitude/longitude columns with a
bounding-box prefilter and a haversine function. Either way: one helper computes distance,
and it is unit-tested against known distances.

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
  visibility is decided only by the visibility policy in `social` (BR-12.8).
- **GraphQL hardening:** maximum query depth and complexity, bounded page sizes,
  introspection disabled outside development, no field suggestions in production errors.
- **Input:** validate lengths, formats and ownership server-side for every argument.
- **Abuse:** rate limits on authentication, codes, check-ins, comments, follows and reports.
- **Secrets:** only via environment variables; `.env` files are git-ignored; an `.env.example`
  with placeholders is committed (TECH-4, C-22).
- **Passwords:** adaptive hashing; never logged.
- **Media:** unguessable object keys; metadata stripped; URLs are only handed out through
  authorized API responses (BR-17.5). Decide in P2-05 whether downloads are additionally
  access-checked and record it.
- **Location privacy:** the device position used for validation is never exposed (BR-3.11).
- **Logging:** structured, no tokens, passwords, codes or precise device positions.
- **Admin:** role-gated, fully audited (BR-20.4).

## 7. External services

| Capability | Port | Local / test adapter | Production adapter (later) | Needed from the owner |
|---|---|---|---|---|
| Place data | `PlaceProvider` | Database-backed provider over seeded and cached places | Google Places API | Server API key with billing |
| Map display | mobile map component | cannot be verified in this run | Google Maps SDK for Android and iOS | Android and iOS map keys |
| Email | `MailSender` | Dev mail catcher in Docker; in-memory in tests | Any SMTP provider | SMTP credentials |
| Push | `PushSender` | Logging sender | Expo push service (uses FCM and APNs) | Expo project, Firebase project, Apple push key |
| Media storage | `MediaStorage` | Local disk volume | Google Cloud Storage or Firebase Storage | Bucket and service account |

Every item in the last column is tracked in `docs/plan/HUMAN_TODO.md`. The production
adapters are implemented and unit-tested against fakes or recorded shapes where practical,
and switched on by configuration once credentials exist. Their real-world behavior is
explicitly listed as unverified in the handoff.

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

- TBD

## 10. Known limitations

*(Keep current. Seeded by the planning session.)*

- Nothing was run on a device; all native behavior is unverified until the owner tests it.
- Production adapters for places, mail, push and media storage are unverified without credentials.
- Day/night and calendar rules use one app timezone (BR-1.1).
- No real-time updates; data refreshes on focus, pull-to-refresh and push.
