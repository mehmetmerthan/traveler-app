# Decisions

> **Status: APPEND-ONLY.** Only the Coordinator writes here. Never edit or delete an entry;
> to change a decision, add a new entry that supersedes the old one and say so in both.
>
> Template:
>
> ```
> ## D-0NN — <short title>
> - Date: <YYYY-MM-DD> · By: <owner | planning session | coordinator> · Task: <id or —>
> - Status: ACTIVE | SUPERSEDED by D-0MM
> - Context: <what needed deciding and why>
> - Decision: <what was chosen>
> - Alternatives: <what else was considered>
> - Consequences: <what this commits us to; what to revisit and when>
> ```

Entries D-001 to D-018 were made before the run by the owner and the planning session.
Entries marked "By: owner" are fixed. Entries marked "By: planning session" are defaults the
owner accepted without comment; the Coordinator may supersede them with a good reason.

---

## D-001 — One coordinator with specialized subagents
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner wants a lead agent that decides and workers that implement, with no human involvement.
- Decision: The main session is the Coordinator. Work is delegated to three subagent types (`backend-dev`, `mobile-dev`, `reviewer`). The experimental agent-teams feature is not used.
- Alternatives: Agent teams (experimental, known limitations, higher usage); one long single-agent session (context overload, no independent review).
- Consequences: Sequential, contract-first flow with at most two workers in parallel. All state lives in files.

## D-002 — English for agents, Turkish and English for users
- Date: 2026-11-28 · By: owner · Task: —
- Status: ACTIVE
- Context: Owner rule.
- Decision: Everything in the repository is English. UI strings are localized: Turkish default, English second.
- Alternatives: —
- Consequences: i18n from the first screen; a test keeps both languages in sync.

## D-003 — GraphQL API with a small REST surface
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner permits GraphQL. The app has many viewer-relative, nested reads.
- Decision: GraphQL (Spring for GraphQL) for queries and mutations; REST only for media upload/download and health. No subscriptions in this version.
- Alternatives: REST with OpenAPI.
- Consequences: Schema files are the contract; mobile types are generated from them; a drift check is part of the mobile gate.

## D-004 — Authentication implemented in the backend
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Firebase is permitted, but the run has no credentials (C-16) and the backend must own users, privacy and rules.
- Decision: Accounts, verification, sessions and tokens are implemented in Spring. Firebase Authentication is not used.
- Alternatives: Firebase Authentication with token verification in the backend.
- Consequences: Fully testable offline. Email goes through a mail port.

## D-005 — Zero-secret build through ports and local adapters
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: No keys or accounts exist during the run, and nobody will provide them.
- Decision: Places, mail, push and media storage sit behind ports. Each has a local or fake adapter used in development and tests. Production adapters are implemented, unit-tested against documented shapes, switched on by configuration, and listed as unverified.
- Alternatives: Leave integrations unimplemented until credentials exist.
- Consequences: Everything builds and tests without secrets. Owner follow-up is tracked in HUMAN_TODO.

## D-006 — No AWS; media on local disk now, Google cloud storage later
- Date: 2026-11-28 · By: owner (no AWS) and planning session (storage choice) · Task: —
- Status: ACTIVE
- Context: Owner excludes AWS. Photos need storage.
- Decision: `MediaStorage` port; local disk adapter for development; Google Cloud Storage or Firebase Storage adapter for production. No S3 API or AWS SDK.
- Alternatives: Self-hosted S3-compatible store (rejected to avoid AWS SDK usage).
- Consequences: Production bucket is a HUMAN_TODO item.

## D-007 — Visual identity is designed by the team
- Date: 2026-11-28 · By: owner · Task: —
- Status: ACTIVE
- Context: The owner withdrew the palette and styling notes of the original spec.
- Decision: The mobile developer defines the whole design system in P1-01 using the `frontend-design` and Expo design skills. Requirements that remain: professional, modular, consistent, one theme.
- Alternatives: —
- Consequences: The owner judges the result on a device after the run.

## D-008 — App identity defaults
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Identifiers are needed at project creation; the owner did not specify them.
- Decision: Display name "Gezgin"; slug `gezgin`; URL scheme `gezgin`; Android package and iOS bundle identifier `com.gezgin.app`; Java base package `com.gezgin`.
- Alternatives: "Traveler" naming.
- Consequences: Must be confirmed by the owner before any store release (HUMAN_TODO H-010); identifiers cannot change after publication.

## D-009 — Admin API only
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec lists an admin panel as an extension.
- Decision: This run delivers a role-protected, audited admin API and documentation. No admin web UI.
- Alternatives: Build a web panel now.
- Consequences: Badges, challenges, point rules and configuration are data-driven and manageable through the API.

## D-010 — All "extension" items are in scope
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec marks several features as suggested extensions.
- Decision: City exploration, achievement badges, extra challenges, statistics, social links and top-three monthly badges are all built.
- Alternatives: Defer them.
- Consequences: Reflected in the roadmap.

## D-011 — Badge collection composition and generated artwork
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec requires 50 collection badges and 81 hometown badges but lists only examples and provides no artwork.
- Decision: 25 landmark + 12 city + 13 achievement badges as listed in SEED_CATALOG §3. Artwork is generated in code from data (DESIGN_SYSTEM §11).
- Alternatives: Wait for the owner's list and illustrations.
- Consequences: Landmark coordinates must be verified in P3-02. The owner may replace artwork later (H-011).

## D-012 — Business rule defaults
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec leaves several rules open ("according to defined business rules").
- Decision: As written in BUSINESS_RULES: 200 m default and 1000 m wide-area check-in radius; 12-hour same-place cooldown without points; deleting a check-in reverses its points, keeps badges, recomputes active challenges; app timezone Europe/Istanbul; ties go to whoever reached the score first; account deletion is permanent; badges are never revoked; photo bonus decided at creation.
- Alternatives: Various; see each rule.
- Consequences: All values are configuration, changeable through the admin API.

## D-013 — Email verification by six-digit code
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Verification must work on mobile without deep-link setup.
- Decision: Six-digit codes entered in the app for verification and password reset. Development uses a mail catcher container.
- Alternatives: Magic links with deep links.
- Consequences: Real SMTP is a HUMAN_TODO item.

## D-014 — Push through the Expo push service; no real-time channel
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Push infrastructure is required; real-time updates are not.
- Decision: `PushSender` port with a logging adapter and an Expo push service adapter. The app refreshes on focus, pull-to-refresh and push. No GraphQL subscriptions.
- Alternatives: Direct FCM/APNs integration; WebSocket subscriptions.
- Consequences: Real delivery needs an Expo project, Firebase and Apple credentials (HUMAN_TODO).

## D-015 — Local git only
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner did not ask for a remote.
- Decision: Commits stay local on `main`. No remote is added and nothing is pushed. Push commands are denied in settings.
- Alternatives: Private remote for backup.
- Consequences: The owner can add a remote later (H-012).

## D-016 — Development builds, latest stable Expo SDK
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner asked the team to choose the Expo version and noted confusion about Expo Go.
- Decision: Target development builds, not Expo Go. Use the latest stable Expo SDK confirmed in P0-02 (SDK 58 at planning time).
- Alternatives: An older SDK; relying on Expo Go.
- Consequences: The owner needs a development build to see the app (documented in P6-06).

## D-017 — Places from Google through the backend; geofenced landmark badges
- Date: 2026-11-28 · By: owner (Google) and planning session (design) · Task: —
- Status: ACTIVE
- Context: Google Maps and Places are fixed. No key exists during the run.
- Decision: The backend calls Google Places behind `PlaceProvider` and stores places locally; without a key a database-backed adapter serves seeded and stored places. Landmark badges are earned by a valid check-in at any place inside the landmark's zone, and each landmark is also a seeded place.
- Alternatives: Calling Places from the mobile app; tying badges to a single provider place id.
- Consequences: Provider storage terms must be checked in P3-02 and the refresh policy adjusted.

## D-018 — Model and budget policy
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner's plan has limited usage and the owner asked for a strong lead with lighter workers.
- Decision: The Coordinator uses the session's model (the owner selects the strongest standard model). `backend-dev`, `mobile-dev` and `reviewer` run on the mid-tier model set in their definitions. At most two workers at once. No model overrides in delegations.
- Alternatives: All agents on the strongest model.
- Consequences: Review depth relies on independent context and explicit checklists rather than a stronger model.

## D-019 — Java 25 LTS as the backend language level
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The baseline targets Java 21 "using the installed JDK if it is 21 or newer". The installed JDK is Temurin 25.0.5 LTS.
- Decision: Compile and run on Java 25 (release 25) with the installed JDK. No separate JDK 21 toolchain is provisioned.
- Alternatives: Cross-compile with `--release 21` (wider runtime compatibility, but restricts the API surface and adds nothing while we control the runtime image); provision a JDK 21 toolchain (extra download, a second JDK to keep in sync).
- Consequences: Spring Boot 4.2.0 supports Java 17 to 27; Gradle 9.9.3 runs on Java 25 (since 9.1.0). The production image (P6-05) uses a Java 25 runtime. Revisit only if a required library cannot handle Java 25 bytecode.

## D-020 — PostgreSQL 18, not 19.0
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The baseline asks for the latest stable major. PostgreSQL 19.0 was released on 2026-11-19, nine days before this decision; 18.7 is the current minor of 18, supported until November 2030.
- Decision: Use PostgreSQL 18, image `postgres:18.7-trixie`, for Compose and Testcontainers alike.
- Alternatives: PostgreSQL 19.0 (newest, but a .0 release; Flyway's documentation lists verified PostgreSQL versions only up to 18 and the Boot-managed Flyway 12.11.0 predates 19; managed cloud offerings usually lag a new major by months).
- Consequences: Upgrading to 19 later is a routine major upgrade (dump and restore or `pg_upgrade`); locally it is a volume reset. Revisit when Flyway verifies 19 or at deployment time (P6-05). The Debian variant is used instead of Alpine for glibc collation behavior.

## D-021 — Geo queries with plain coordinates and haversine, no PostGIS
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: ARCHITECTURE §3.4 left PostGIS versus plain columns open. Needs: nearby search within about 1 km ordered by distance, check-in radius checks, landmark zones (circles), implausible-travel speed checks.
- Decision: Latitude and longitude as `double precision` columns with a B-tree index; a SQL bounding-box prefilter plus an exact haversine expression for filtering and ordering; one Java distance helper (haversine, Earth radius 6 371 008.8 m) for every validation. A test checks that the SQL expression agrees with the Java helper.
- Alternatives: PostGIS `geography` with a GiST index (best for very large data sets, but adds an extension, a non-official image and a second geometry model); the `cube` and `earthdistance` contrib extensions.
- Consequences: Works on any PostgreSQL, including managed services without extensions. Adequate for a place table in the hundreds of thousands of rows. If place volume grows far beyond that, migrate to PostGIS behind the same repository methods.

## D-022 — In-house rate limiter
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: Rate limits are needed on authentication, codes, check-ins, comments, follows and reports (ARCHITECTURE §6, BR-2, BR-16.12). Library or in-house was open.
- Decision: A small in-memory limiter in `common` (window per key and action) driven by the injected `Clock`, with limits read from configuration. Hard business limits that must hold across restarts (for example `checkin.maxPerHour`, `checkin.maxPerDay`, `comment.maxPerMinute`) are enforced by counting rows in the database, not by the in-memory limiter.
- Alternatives: Bucket4j 8.23.0 (mature, but its time source does not plug into `java.time.Clock` directly, and more than one instance would need a distributed backend anyway).
- Consequences: Abuse throttling is per instance; a multi-instance deployment needs a shared store (note for P6-05). Tests control time through the clock.

## D-023 — Backend image processing with Thumbnailator and TwelveMonkeys, JPEG output
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: BR-17.2 requires accepting JPEG, PNG and WebP, verifying the real type, stripping metadata (EXIF GPS in particular) and storing a display version and a thumbnail. The library was open; it must be pure Java.
- Decision: Detect the real type from magic bytes; decode with ImageIO plus the TwelveMonkeys `imageio-jpeg` and `imageio-webp` plugins (3.15.3); resize and apply EXIF orientation with Thumbnailator (0.4.21); re-encode the display version and the thumbnail as JPEG with no metadata (transparency is flattened onto a neutral background).
- Alternatives: Plain ImageIO and Java 2D only (weak JPEG and CMYK handling, no WebP); native libraries such as libvips or ImageMagick (not pure Java, harder to package).
- Consequences: Stored media is always JPEG, so metadata removal is guaranteed by re-encoding. Exact sizes and quality are set as configuration in P2-05.

## D-024 — Token signing and password hashing
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The baseline names a signed access token, a rotating opaque refresh token and adaptive hashing without choosing implementations. BR-16.4 asks for a modern adaptive hash and sets no maximum password length.
- Decision: Access tokens are JWTs signed with HS256 through Spring Security's OAuth2 JOSE support (Nimbus JOSE+JWT, transitive) and validated by the resource-server filter; the signing key comes from configuration, with a development default only in the `dev` and `test` profiles. Refresh tokens are random opaque values stored only as SHA-256 hashes and grouped into a session family for reuse detection. Passwords are hashed with Argon2id through Spring Security's `Argon2PasswordEncoder` (requires BouncyCastle `bcprov-jdk18on` 1.87); hashing parameters are configuration so tests can use cheaper settings.
- Alternatives: BCrypt (adaptive, but limited to 72 bytes of input, a real issue for multi-byte Turkish passwords); jjwt (an extra library when Spring Security already ships JOSE support); RS256 key pairs (unnecessary with a single issuer that is also the only verifier).
- Consequences: A production signing secret is an owner item (H-013). P2-02 adds an upper bound on password length as input validation against hashing denial of service, and records it.

## D-025 — `DateTime` scalar implemented in-house
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: P0-04 needs a `DateTime` scalar. The usual library, `graphql-java-extended-scalars`, is at 24.1, built for graphql-java 24, while Spring Boot 4.2 manages graphql-java 26.1.
- Decision: Implement the scalar in the backend (`common`): ISO-8601 instants serialized in UTC with a `Z` suffix and parsed strictly, covered by unit tests.
- Alternatives: Use extended-scalars and risk a binary mismatch with graphql-java 26.
- Consequences: One small class to maintain. Further scalars follow the same pattern.

## D-026 — Mailpit as the development mail catcher
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The baseline asks for a development mail catcher without naming one. The API smoke must read verification codes.
- Decision: Mailpit, image `axllent/mailpit:v1.34.0`: an SMTP sink with a web UI and an HTTP API for reading messages. Automated tests keep using the in-memory `MailSender` adapter.
- Alternatives: MailHog (unmaintained); a development-only backend endpoint exposing codes (an attack surface to remove later).
- Consequences: `scripts/api-smoke.sh` reads codes from Mailpit's API; no backend code path exposes codes.

## D-027 — Apollo Client 4 with GraphQL Code Generator, `graphql` 16
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The GraphQL client was open. Needs: a normalized cache for viewer-relative data (likes, follow state, counters), typed documents generated from the backend schema, optimistic updates, solid React Native support.
- Decision: `@apollo/client` 4.3.8 (with its peer `rxjs` 7.8.2) and GraphQL Code Generator (`@graphql-codegen/cli` 8.0.0 with `@graphql-codegen/client-preset` 7.0.1) generating typed document nodes into `mobile/src/graphql/`. The `graphql` package is pinned to 16.15.0.
- Alternatives: urql with Graphcache (lighter, but normalization needs more hand configuration); Relay (compiler and Babel plugin, more conventions to get right without a device); `graphql` 17.1 (accepted by Apollo 4.3 and codegen 8, but five months old and less proven with Jest's CommonJS module loading).
- Consequences: Cache policies (type policies, pagination merging) are defined in `src/lib` in P1-04. If codegen 8 shows a defect, falling back to `@graphql-codegen/cli` 7.4.x with `client-preset` 6.2.x is acceptable and must be recorded.

## D-028 — Zustand for session and UI state; React Hook Form with Zod for forms
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: State and form libraries were open. Server data lives in the Apollo cache, so only session and UI state need a store.
- Decision: `zustand` 5.1.0 for session and UI state; `react-hook-form` 7.92.0 with `zod` 4.6.7 schemas through `@hookform/resolvers` 7.0.9 for forms and for client-side validation that mirrors server rules for UX only.
- Alternatives: Redux Toolkit (heavy for this little client state); React context only (re-render and testing friction); Formik (less active); Yup or Valibot instead of Zod.
- Consequences: Zod schemas live with each feature and never become the source of truth for business rules; the server decides.

## D-029 — FlashList for long lists
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The list component was open. Feeds, comments, notifications and leaderboards need virtualization.
- Decision: `@shopify/flash-list` at the Expo SDK 58 range (~2.3.2), installed with `npx expo install`.
- Alternatives: React Native `FlatList` (built in, slower on long feeds); LegendList (younger).
- Consequences: Short static lists may still use plain views where virtualization brings nothing.

## D-030 — Custom confetti on Reanimated
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: P1-04 and P5-08 need a celebration overlay with confetti that honors reduce-motion. Library or custom was open.
- Decision: A small custom confetti component built on `react-native-reanimated` (a bounded number of animated views on seeded random paths), replaced by a static celebration when reduce-motion is on.
- Alternatives: `react-native-fast-confetti` (requires the Skia native module); `react-native-confetti-cannon` (unmaintained, legacy Animated API).
- Consequences: No extra native dependency. Visual quality is checked by the owner on a device.

## D-031 — AsyncStorage for non-sensitive preferences; NetInfo for connectivity
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: The baseline asks for a key-value store for non-sensitive preferences without naming one, and P1-04 needs an offline banner.
- Decision: `@react-native-async-storage/async-storage` 2.2.0 for non-sensitive preferences (language, recent searches, onboarding flags) and `@react-native-community/netinfo` 12.0.1 for connectivity, both at their Expo SDK 58 versions. Tokens stay in `expo-secure-store`.
- Alternatives: The `expo-sqlite` key-value store (works, but brings a database for a handful of keys); MMKV (fast, but an extra native module outside the Expo SDK).
- Consequences: Both sit behind small modules in `src/lib` with mockable interfaces.

## D-032 — Mobile toolchain lines follow the Expo SDK 58 template
- Date: 2026-11-28 · By: coordinator · Task: P0-02
- Status: ACTIVE
- Context: Newer majors exist than the ones Expo SDK 58 tooling is built and tested with: TypeScript 7.0.2 (released 2026-11-28) and ESLint 10.16.
- Decision: TypeScript ~6.0.3 and `@types/react` ~19.3.0 (as in the SDK 58 default template); ESLint 9.39.5 with `eslint-config-expo` ~58.0.4 (its `eslint-plugin-react` and `eslint-plugin-import` dependencies support ESLint only up to 9); Prettier 3.10.1 with `eslint-config-prettier`; Jest 30.5.2 with `jest-expo` ~58.0.16; React Native Testing Library 14.1.0 with its required peer `test-renderer` 1.3.1, installed with `npx expo install` as in the Expo unit-testing guide.
- Alternatives: Adopt TypeScript 7 and ESLint 10 now (untested with the Expo SDK 58 lint and type tooling).
- Consequences: Revisit with the next Expo SDK upgrade.

## D-033 — Local stack conventions
- Date: 2026-11-28 · By: coordinator (proposed by backend-dev) · Task: P0-03
- Status: ACTIVE
- Context: The Compose stack needed ports, naming and data-lifetime rules.
- Decision: Compose project `gezgin` with fixed container names `gezgin-postgres` and `gezgin-mailpit`; host ports bound to 127.0.0.1 only: PostgreSQL 55432, Mailpit SMTP 51025, Mailpit UI and API 58025 (all overridable in `infra/.env`). Mailpit keeps mail in memory only. The database lives in the named volume `postgres-data`; `bash scripts/dev-down.sh --reset` is the one way to wipe it. Both scripts create `infra/.env` from `infra/.env.example` when it is missing.
- Alternatives: Default ports (clash with services already on a developer machine); generated container names (less readable in scripts and docs); persistent Mailpit storage (no value for tests or the smoke).
- Consequences: A second checkout of the repository on the same machine would clash on container names and ports unless `infra/.env` and the names are changed. Changing database credentials in `infra/.env` has no effect on an existing volume until it is reset.

## D-034 — Public operations, deny-by-default authorization and token handling
- Date: 2026-11-28 · By: coordinator (implementation proposed by backend-dev) · Task: P0-04
- Status: ACTIVE
- Context: API_CONTRACT §3 listed `ping` but not `appInfo` as public, yet the app needs `appInfo` before sign-in (minimum supported version, languages). A single `/graphql` endpoint also means HTTP-level rules cannot tell public from protected operations.
- Decision: `appInfo` is public (API_CONTRACT §3 amended). Public root fields are declared only with `@PublicOperation` on the controller method, collected in one registry (`PublicOperations`); every other root field requires an authenticated principal, enforced by one GraphQL instrumentation, and fails with `UNAUTHENTICATED`. On `/graphql` a missing, invalid or expired bearer token never causes HTTP 401: the request continues anonymously (HTTP 200, GraphQL error where needed). Every HTTP path that is not explicitly open returns 401 (unknown paths included; GraphiQL exists only in `dev`). Access tokens: HS256, claims `sub` (user UUID), `iss`, `exp`, optional `role`; a blank signing secret rejects every token, a secret under 32 bytes fails startup; the production secret comes from `GEZGIN_TOKEN_SECRET`.
- Alternatives: A schema directive for public fields (harder to keep in sync with controllers); HTTP 401 for bad tokens (breaks the GraphQL error convention and the client's refresh-once logic).
- Consequences: Adding a public operation is a reviewed one-line annotation. P2-02 issues tokens with the same claims and adds the account-state check (verified, not suspended) behind the `AccessTokenVerifier` port.

## D-035 — GraphQL error and scalar conventions from the backend skeleton
- Date: 2026-11-28 · By: coordinator (proposed by backend-dev) · Task: P0-04
- Status: ACTIVE
- Context: Several conventions were left to the skeleton.
- Decision: Requests rejected by graphql-java itself (syntax, schema validation, bad variables or literals, disabled introspection, depth or complexity limits) carry `extensions.code = VALIDATION_FAILED` without `fields`; any other unclassified engine error becomes `INTERNAL_ERROR`. `DateTime` is serialized in UTC with exactly millisecond precision and a `Z` suffix; input must be an ISO-8601 instant ending in `Z`. Languages are the enum `Language { TR EN }`. Query limits: depth 15, complexity 500 (configuration). `ping` and `appInfo` live in `com.gezgin.common.system`, not in a separate module. Schema files are loaded from `classpath*:graphql/**/` (required for tests; works in the boot jar).
- Alternatives: A new error code for query-limit violations (a contract change for a case generated clients never hit); free-form language strings.
- Consequences: Documented in API_CONTRACT §11. Later schema files use `extend type Query` and `extend type Mutation`; the first contract task with mutations declares `type Mutation`.

## D-036 — Runtime settings semantics
- Date: 2026-11-28 · By: coordinator (proposed by backend-dev) · Task: P0-04
- Status: ACTIVE
- Context: BR-2 values must be readable everywhere with defaults and editable at runtime (ARCHITECTURE §3.3).
- Decision: One registry (`Settings`) holds every BR-2 key with its type and default; `RuntimeSettings` reads values from `app_config` over those defaults through a single cached snapshot that is invalidated after commit on every write. A malformed stored value falls back to the default and logs a warning; integer settings reject negative values on write. All BR-2 keys are integers today; other value types are added when a key needs one. A test parses the BR-2 table in `docs/product/BUSINESS_RULES.md` and fails if the registry differs (drift guard).
- Alternatives: Defaults seeded as rows by a migration (drifts from code and docs); a time-based cache (stale reads after admin edits).
- Consequences: Out-of-band SQL edits need a restart or an explicit invalidation. Because the drift-guard test reads `docs/`, a container image build that runs the tests must include `docs/product/` (note for P6-05).

## D-037 — Mobile skeleton conventions
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev) · Task: P0-05
- Status: ACTIVE
- Context: The Expo SDK 58 template differs from ARCHITECTURE §4.1 in places, and several tooling details were open.
- Decision: Routes live in `mobile/app/` (not the template's `src/app/`); the `@/*` alias points to `src/*`. `react-native-maps` is installed by the map task (P3-08), not now; the map keys are already read from `GOOGLE_MAPS_ANDROID_API_KEY` and `GOOGLE_MAPS_IOS_API_KEY` in `app.config.ts` (Expo's built-in `android.config.googleMaps.apiKey` and `ios.config.googleMapsApiKey`), and the map task passes the same variables to the plugin options `androidGoogleMapsApiKey` / `iosGoogleMapsApiKey`. Config plugins: `expo-router`, `expo-dev-client`, `expo-splash-screen`, `expo-localization` (tr, en); typed routes on; no web target. Code generation: client preset with `fragmentMasking: false`, `enumsAsTypes`, `DateTime` → `string`; `codegen:check` generates into an OS temporary directory and compares with LF normalization, never touching the working tree. ESLint runs with `--max-warnings 0`; `src/graphql/` is excluded from lint and formatting. Expo-managed packages keep their `~` SDK ranges; all others are exact.
- Alternatives: Keep the template's `src/app/`; install `react-native-maps` now (an unused native module until P3-08).
- Consequences: The template placeholder icon and splash images stay until P6-06 generates real ones. `npm run doctor` uses `npx expo-doctor` (network on first use); pinning it to 1.21.9 is scheduled with P1-01.

## D-038 — Gate scripts always re-execute and always run both gates
- Date: 2026-11-28 · By: coordinator · Task: P0-06
- Status: ACTIVE
- Context: Gradle can report an unchanged test task as up to date, which would let a gate "pass" on a worker's earlier run; and a full gate that stops at the first failing half hides the other half's state.
- Decision: `verify-backend.sh` runs `./gradlew cleanTest check`, so tests execute on every gate run, and prints a test summary from the JUnit reports. `verify-mobile.sh` runs `npm ci` only when `node_modules` is missing or older than the lockfile, then `npm run verify`, and removes the exported bundles afterwards. `verify-all.sh` always runs both gates and ends with exactly `VERIFY-ALL: PASS` or `VERIFY-ALL: FAIL`.
- Alternatives: Incremental `./gradlew check` (faster, but the Coordinator's run might not execute tests); always `npm ci` (about 40 s extra per run).
- Consequences: The backend gate's duration grows with the test suite; targeted test runs are used while iterating (TESTING §7).

## D-039 — Which design-system sections each task writes
- Date: 2026-11-28 · By: coordinator · Task: P1-01
- Status: ACTIVE
- Context: DESIGN_SYSTEM §2 step 3 says "fill sections 3–11 completely" in P1-01, while §9 says components are specified in P1-02, §10 gets routes in P1-03 and §11 is finalized in P5-07, and the ROADMAP entry of P1-01 asks for §3–§8.
- Decision: P1-01 writes §3–§8 in full (no TBD). §9 component specifications are written together with the components in P1-02, §10 routes in P1-03, §11 in P5-07. The existing §9–§11 inventories stay as the binding lists until then.
- Alternatives: Specify every component and route up front in P1-01 (speculative, would be rewritten by the tasks that build them).
- Consequences: The P1-02, P1-03 and P5-07 briefs require their sections to be complete.

## D-040 — Visual direction "Çini", light theme only
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev, approved by review) · Task: P1-01
- Status: ACTIVE
- Context: D-007 leaves the visual identity to the team; it must be professional, distinctive, consistent and legible, and nobody can view it on a device during the run.
- Decision: Direction "Çini", after the glazed tiles of Anatolia: Çini blue `#0A5C7A` as the brand color, pomegranate ("nar") red `#C23B4E` as the single accent, a cool white-teal canvas `#F2F6F6`, and a passport-stamp motif for badges and check-ins (DESIGN_SYSTEM §3–§4). Only a light theme ships; tokens are semantic and `ThemeProvider` takes a theme object, so a dark palette is one new color object plus one config line. `userInterfaceStyle` is `light`.
- Alternatives: "Kervan" (dark-first, saffron; harder to read in sunlight and double the contrast work); "Pasaport" (kraft paper and serif; a common look).
- Consequences: The owner judges the look on a device (HANDOFF §4). Dark mode is a later, contained change.

## D-041 — Typography and icon set
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev, approved by review) · Task: P1-01
- Status: ACTIVE
- Context: Fonts must cover Turkish (ç ğ ı İ ö ş ü), be licensed for embedding, be bundled, and provide tabular figures for points and ranks; the icon set must cover the 16 place categories without extra native modules.
- Decision: Bricolage Grotesque (600, 700) for display text and numerals and Figtree (400–700) for reading text, both SIL OFL, bundled through `@expo-google-fonts/*` and loaded with `expo-font`; every glyph above and the `tnum` feature were verified in the font files by the worker and independently by the reviewer. Weight is chosen by family name, never by `fontWeight`. Icons: `MaterialCommunityIcons` from `@expo/vector-icons`, the only Expo-bundled set with mosque, castle, pillar, train and airplane glyphs.
- Alternatives: Inter or system fonts (generic); Lucide or Phosphor icons (need `react-native-svg` and lack some category glyphs).
- Consequences: Font loading must never block the app (fallback to system fonts on error or timeout).

## D-042 — Theme implementation conventions
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev, refined by review) · Task: P1-01
- Status: ACTIVE
- Context: How tokens are consumed and enforced in code.
- Decision: Elevation tokens are `boxShadow` strings (one value for both platforms on the New Architecture) instead of separate iOS shadow props and Android `elevation`; React Native draws them on Android only from API 28 (minSdk is 24), so hierarchy must also read from tone and borders. The raw-style guard is a local ESLint plugin (`gezgin/no-raw-style-values` in `mobile/eslint-rules/`) run by `npm run lint`. `useTheme()` falls back to the light theme without a provider, so component tests need no wrapper. Fonts are loaded through `@/ui/theme/fonts`, kept out of the theme index. `maxFontSizeMultiplier` is 1.6. Native splash and adaptive-icon colors in `app.config.ts` repeat the `canvas` hex (the Expo config loader cannot import `src/`) and a test fails on drift. Doc-parsing tests keep every token table in DESIGN_SYSTEM equal to the code. Accessibility refinements from the review: the `overlay` scrim is 72 % alpha (`#0F2A33B8`) so white text over a white photo region still reaches 6.11:1; disabled controls use the disabled color tokens only, never an extra opacity; the check-in button always carries a 3 pt `surface` ring (`borderWidths.ring`) so it stays dominant where shadows are not drawn; fonts time out after 4000 ms and the app continues with system fonts. The guard also sees through conditionals, logical and arithmetic expressions, template literals and TypeScript wrappers (`as`, `satisfies`, `!`), covers `fontFamily`, `fontWeight`, `letterSpacing` and border widths, and rejects numeric JSX `size` props.
- Alternatives: Platform-specific shadow props (two values to keep in sync); a Jest scan instead of an ESLint rule (slower feedback in editors).
- Consequences: Android 7–8 devices show no shadows (graceful). Any token change is made in DESIGN_SYSTEM and code together or the tests fail.

## D-043 — Component library conventions
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev) · Task: P1-02
- Status: ACTIVE
- Context: The shared components had to be built without a device, so every native surface adds unverifiable risk.
- Decision: 41 components in `mobile/src/ui/components/`, one public index `mobile/src/ui/index.ts` (`import { Button, Text, useTheme } from '@/ui'`). Animations use React Native `Animated` with token durations and reduce-motion support; Reanimated is installed by P1-04 for the confetti. Overlays (`Dialog`, `BottomSheet`, `ActionSheet`) use React Native `Modal` with an animated scrim, not `@expo/ui` (one look on both platforms, simple to test); `BottomSheet` closes by scrim tap, Android back and the VoiceOver escape gesture, without swipe-to-dismiss. One toast at a time at the top under the safe-area inset, exposed through `ToastProvider` and `useToast()`; a new toast replaces the current one; default 4 s. `Checkbox` and `Radio` are included (settings, privacy, report reasons). `CounterBadge` uses the soft accent so the check-in button stays the one loud accent. Search placeholders use `textSecondary` (`textTertiary` fails 4.5:1 on `sunken`). Secondary and destructive buttons give scale feedback only (no pressed-color token). The development gallery at `/dev/gallery` renders only when `__DEV__` is true and redirects to `/` otherwise; its copy is English because it is never a product screen.
- Alternatives: `@expo/ui` native sheets and controls (platform-specific look, harder to test); `@gorhom/bottom-sheet` (needs Reanimated and Gesture Handler now); a toast queue.
- Consequences: A toast shown while a `Modal` is open may render underneath it (handle in P1-04). Swipe-to-dismiss for sheets can be added with Gesture Handler later if device QA asks for it.

## D-044 — Navigation shell conventions
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev) · Task: P1-03
- Status: ACTIVE
- Context: The route map had to cover every DESIGN_SYSTEM §10 screen, with a dominant central check-in action and an auth gate, before any feature exists.
- Decision: Expo Router JavaScript `Tabs` with a custom `TabBar` (native tab bars cannot draw the raised accent disc with its ring on both platforms); the disc stays inside the bar's bounds so Android receives every touch. The center slot is an action that pushes the modal flow `/new-check-in` (a nested stack: nearby → compose → result); `(tabs)/check-in` redirects there. The auth gate uses `Stack.Protected`: `(auth)` exists only while signed out, `(app)` only while signed in; Intro is the `(auth)` anchor. Session state is a Zustand store (`useSession()` with `status`, `userId`, `signIn`, `signOut`) fed by a small `SessionSource` interface whose stub P2-03 replaces. Report (`/report`) and Block (`/block/[userId]`) are modal routes. User-scoped screens live under `/user/[userId]/...` (followers, following, visit map, statistics) so they work for any visible profile. Profile Overview/Check-ins and Challenges Active/Completed/Past are in-screen tabs of one route each. Pushed screens use the token-styled native stack header; tab screens use the shared `ScreenHeader`. Placeholder screens are a real `Screen` with the localized title and a truthful `EmptyState`; screens that show one entity (place, city, check-in, badge, user, compose, result) get their in-app entry points from their feature tasks. Typed builders for every path live in `mobile/src/lib/routes.ts`; a test opens every path by deep link. Development routes `/dev/gallery` and `/dev/status` (the `ping` sample) are guarded by `__DEV__`, as is the development sign-in shortcut on Intro.
- Alternatives: Native tabs (no raised center action); presenting Report and Block as in-screen dialogs only (harder to deep-link and test).
- Consequences: P2-03 swaps the stub session source for the real one and keeps the interface. Each feature task replaces its placeholder screens and adds the entry links to entity screens.

## D-045 — Mobile application infrastructure conventions
- Date: 2026-11-28 · By: coordinator (proposed by mobile-dev) · Task: P1-04
- Status: ACTIVE
- Context: The API layer, connectivity, permissions, media, celebration and formatting had to be built before any feature, without a device and before the identity contract exists.
- Decision: Apollo link chain with an injected refresher (`createApiRuntime` in `src/features/auth/api-runtime.ts`): single-flight refresh on `UNAUTHENTICATED`, one replay, never a second refresh of a replay; sign-out only when there is no refresh token or the server rejects the refresh — a network failure during refresh keeps the tokens and fails only that request. Errors normalize to `AppError { code, details, retryable }` with Turkish and English messages for every API_CONTRACT §5 code plus the client-side codes `NETWORK_ERROR` (retryable) and `UNKNOWN`; unknown server codes keep their code and get the fallback text. Offline means NetInfo `isConnected === false` only (`isInternetReachable` probes a third-party URL and would show false banners and contact Google). Toasts above overlays: every `Modal`-based overlay mounts `<OverlayToast />`; the most recently opened overlay shows the toast. The gallery uses the system photo picker without a library permission; camera permission is asked at capture. Image optimization constants (long edge 1600 px, JPEG quality 0.8 with fallbacks 0.65 / 0.5 / 0.35, then a 0.7 shrink) are technical values in `src/lib/media/image-settings.ts`; the photo count and byte limit are always parameters from the server. Hermes guarantees only `Intl.NumberFormat` and `Intl.DateTimeFormat`, so number separators and plural categories use small explicit tables and relative times use i18next strings; dates are shown in the device's local time zone. `expo-haptics` and `expo-file-system` are direct dependencies; Reanimated 4.7.1 with worklets 0.13.0 is installed and runs unmocked in Jest through a composed resolver.
- Alternatives: Treating every refresh failure as sign-out (logs users out on flaky networks); `Intl.RelativeTimeFormat` and `Intl.PluralRules` (not guaranteed on Hermes); a separate transparent `Modal` for toasts (blocks touches beneath).
- Consequences: P2-03 passes the real `refreshSession` call as the refresher (through a client without the auth link) and restores the session from the `TokenStore`. Native permission texts set by the config plugins are English until P6-06 makes them bilingual.

## D-046 — Identity contract
- Date: 2026-11-28 · By: coordinator (proposed by backend-dev) · Task: P2-01
- Status: ACTIVE
- Context: The identity operations needed exact shapes before the backend (P2-02) and mobile (P2-03) build them in parallel.
- Decision: Schema `backend/src/main/resources/graphql/identity.graphqls` declares `type Mutation`. Public: `register`, `verifyEmail`, `resendVerificationCode`, `login`, `refreshSession`, `requestPasswordReset`, `resetPassword`; authenticated: `logout`, `changePassword`, `deleteAccount`, `me`. `verifyEmail` and `resetPassword` sign the user in (return `AuthPayload` with access and refresh tokens, their expiries and the `Account`); a successful reset also marks the email verified and revokes all earlier sessions. `register`, `resendVerificationCode` and `requestPasswordReset` return `CodeRequestPayload { email, resendCooldownSeconds, codeTtlMinutes }` with the BR-2 values, so the client never hard-codes them; `register` returns no tokens. `logout` takes the refresh token and is idempotent. Rate limits and the resend cooldown are keyed by the normalized email whether or not an account exists, and `EMAIL_NOT_VERIFIED` is returned only after a correct password, so no response reveals whether an email is registered. Limits: names 1–50 characters after trimming; username 3–20 of `[a-z0-9._]` (uppercase input is lowercased); email and login at most 254; new passwords 8–128 (the D-024 bound), sign-in password 1–128; device label at most 100; codes exactly 6 digits. A wrong current password in `changePassword` or `deleteAccount` is `INVALID_CREDENTIALS`. Password confirmation exists only at registration. `Account` is the owner-only view; `Role { USER ADMIN }` and `DevicePlatform { IOS ANDROID }` are enums; `SuccessPayload { success }` is shared.
- Alternatives: A separate sign-in after verification and reset (one more step, UX-1); identifying the session for `logout` by an access-token claim only.
- Consequences: The error codes per operation are listed in API_CONTRACT §10. P2-04 adds the public `User` and profile types without changing `Account`.

## D-047 — Revoked sessions and accounts lose access immediately
- Date: 2026-11-28 · By: coordinator · Task: P2-01 (applies to P2-02)
- Status: ACTIVE
- Context: Stateless access tokens stay valid until they expire (15 minutes by default). BR-16.8 (family revocation on reuse), BR-16.9 (sign-out), BR-16.10 (reset and password change revoke other sessions), BR-16.11 (deletion) and suspension would otherwise leave other devices working for up to that long.
- Decision: Access tokens carry the session id (`sid` claim) besides `sub`, `iss`, `exp` and `role`. On every authenticated request the verifier checks that the account exists, is verified and not suspended, and that the session exists and is not revoked; a failed check yields `UNAUTHENTICATED` (or `ACCOUNT_SUSPENDED` where the contract says so). `logout` revokes only a session that belongs to the authenticated caller; an unknown, revoked or foreign refresh token returns `success: true` without touching any other user's session.
- Alternatives: Pure stateless tokens (revocation delayed up to the token lifetime); a revocation list (more moving parts for the same effect).
- Consequences: One indexed lookup per authenticated request (cacheable for a few seconds if load ever requires it, at the cost of that delay).

## D-048 — `EMAIL_NOT_VERIFIED` carries the account email
- Date: 2026-11-29 · By: coordinator (contract change request from mobile-dev) · Task: P2-02
- Status: ACTIVE
- Context: Sign-in accepts a username (BR-16.7), so without the email the app cannot open Verify email for that account and resend the code.
- Decision: `login` raises `EMAIL_NOT_VERIFIED` with `extensions.email` (the normalized account email). It is raised only after a correct password and for a non-suspended account, so it reveals nothing to someone without the password. Every other sign-in failure carries no email (tested).
- Alternatives: Ask the user to type the email again on Verify email.
- Consequences: API_CONTRACT §5 lists `email` as the detail of `EMAIL_NOT_VERIFIED`; the mobile app already reads it.

## D-049 — Identity implementation choices
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev, approved by review) · Task: P2-02
- Status: ACTIVE
- Context: Implementation choices inside the identity contract (D-046, D-047) that someone could have made differently.
- Decision: The access-token `sid` is the refresh-token family id: each rotation inserts a new `user_session` row (columns beyond DATA_MODEL §1: `expires_at`, `rotated_at`) and the session is live while its family head is neither rotated nor revoked; access tokens issued before a refresh keep working until they expire. Every access token also carries a random `jti`. The role is read from `user_account` on every request, never trusted from the token. Code hashes are HMAC-SHA-256 under a key derived from `gezgin.token.secret` with the label `gezgin-code-v1`, bound to user and purpose; failed attempts are committed even when the request fails; a code stays dead once the attempt limit is reached. Mail is sent after commit on a separate executor, so response time does not reveal whether a mail was sent; production startup fails without an SMTP host. Argon2id defaults 19 456 KiB, 2 iterations, 1 lane (OWASP baseline), cheap in tests. Reserved usernames are compared with `.` and `_` removed (list in API_CONTRACT §11). The email grammar is deliberately lenient (`^[^@\s]+@[^@\s.][^@\s]*\.[^@\s.]{2,}$`, consecutive dots allowed): the code proves the mailbox. Admin bootstrap creates a verified ADMIN, or promotes an existing account only if its email is already verified (an unverified one stops startup); it never overwrites a password. Account deletion runs every `AccountDataEraser` bean in one transaction, then deletes the account row.
- Alternatives: One session row per device with in-place rotation; bcrypt; `@Email` validation (caps the local part at 64 characters, contradicting the 254 limit).
- Consequences: Every later module that stores user data adds an `AccountDataEraser` bean (DATA_MODEL §9). The token secret must be identical on all instances; rotating it invalidates open codes and all sessions.

## D-050 — Abuse limits and the residual risks accepted
- Date: 2026-11-29 · By: coordinator (shaped by two review rounds) · Task: P2-02
- Status: ACTIVE
- Context: BR-16.12 needs brute-force protection; the review showed that an in-memory limiter is itself a denial-of-service target.
- Decision: Defaults (typed configuration `gezgin.auth.limits.*`): 10 failed sign-ins per login and per account (email and username forms share one budget) and 50 per address in 15 minutes; 60 code-verification attempts per address and 10 per email and purpose in 15 minutes; 5 code emails per email and purpose and 30 per address per hour; 10 registrations per address per hour; 10 wrong current passwords per account in 15 minutes. Attempts are counted before the password hash is checked. Per-address keys are counted first on every public path. IPv6 clients are keyed by their /64, IPv4-mapped addresses as IPv4. The limiter keeps one bounded map per key family (`login`, `verify`, `code`, `cooldown`, `register`, `password`; 20 000 keys each, `gezgin.rate-limit.max-keys-per-family`); a new key in a full family fails closed, a rate-limited WARN tells operators. At most 10 root fields per GraphQL operation (aliases counted, `gezgin.graphql.max-root-fields`). `/graphql` request bodies are capped at 64 KiB (`gezgin.graphql.max-request-bytes`) with HTTP 413 and a `VALIDATION_FAILED` body — the one exception to "GraphQL stays HTTP 200". Forwarded headers are not trusted unless `SERVER_FORWARD_HEADERS_STRATEGY` is set.
- Accepted residuals: (1) anyone can lock a known login or account out of sign-in for 15 minutes; (2) `verifyEmail` and `resetPassword` answer `TOO_MANY_ATTEMPTS` or `CODE_EXPIRED` only for existing accounts — no new information, because registration already reports a taken email (BR-16.3's own exception), and the limits bound probing; (3) an attacker controlling hundreds of IPv4 addresses or an IPv6 /48 can fill one family and refuse new keys in that family for one window, never across families; (4) limits are per instance (D-022).
- Alternatives: Fail open or evict when full (lets an attacker defeat BR-16.12); emulating code state for unknown emails (complex for no information gain).
- Consequences: P6-05 documents the proxy setting, a shared store for more than one instance, and raising the family cap when scaling.

## D-051 — Mobile authentication flow conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P2-03
- Status: ACTIVE
- Context: Choices in the signed-out flows and the real session that someone could have made differently.
- Decision: If the server cannot be reached while restoring a session at startup, the tokens are kept and the session status becomes `unreachable` with a "Can't reach Gezgin — you are still signed in" screen and a retry; a rejected refresh, `UNAUTHENTICATED` or `ACCOUNT_SUSPENDED` signs out and clears the tokens. Forgot password shows one neutral confirmation on the same screen ("if an account exists, we sent a code; it expires in N minutes", N from the server) and then leads to Reset password. Resend countdowns live in a small Zustand store keyed by purpose and email, so they survive navigation; `RATE_LIMITED` on resend starts the countdown from `retryAfterSeconds`. Zod validation messages are i18n keys translated by the shared `FormField`; server field errors map onto the same fields. Usernames are lowercased on submit. Sign-in sends the user to Verify email with `extensions.email` (D-048), falling back to the typed login when it is an email. The `__DEV__` stub sign-in shortcut is removed with its tests, because real sign-in replaces it.
- Alternatives: Signing out on any restore failure (logs users out on flaky networks); a separate confirmation screen for forgot password.
- Consequences: `SessionStatus` gained `unreachable`. Test conventions learned here are in TESTING §7: transient states are asserted behind a controllable link, and `renderRouter` gets an absolute app path.

## D-052 — Profile, settings and media contract
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P2-04
- Status: ACTIVE
- Context: The profile and settings contract had to fit the privacy model of BR-12.7 before follow logic exists, and be built in parallel by P2-05 and P2-06.
- Decision: Schema files `profile.graphqls`, `settings.graphqls`, `media.graphqls`; `identity.graphqls` only gained `Account.profile: User!` (the viewer's own profile). `User` carries the basic profile and counts (followers, following, unique places, check-ins, earned badges, total points) — always visible, also for private accounts — plus `socialLinks` (empty when hidden), `viewerRelationship { SELF FOLLOWING REQUESTED NONE }` and `isContentHidden` (never true for SELF); later content fields follow the same rule, and blocked or suspended targets are `NOT_FOUND`. `user(id | username)` needs exactly one argument. All five profile mutations (`updateProfile`, `setProfilePrivacy`, `setHometown`, `setSocialLinks`, `setLanguage`) return `ProfilePayload { user, account }`; omitted or null means unchanged, clearing is explicit (empty bio, `clearAvatar`, `clearCover`, null province). `updateNotificationPreference` returns all eight preferences. `staticPage(slug: HELP | PRIVACY_POLICY | TERMS_OF_USE)` is the only new public operation (legal texts before registration); `provinces` is authenticated. Static page bodies are plain text: blank-line paragraphs, `# ` headings. Limits: bio ≤ 160 characters, social links https-only ≤ 200 characters with a host and no credentials, one per platform from `INSTAGRAM X FACEBOOK TIKTOK YOUTUBE LINKEDIN WEBSITE` (any https URL per platform); feedback 1–2000 characters, app version 1–32. REST media: `POST /api/media` (one multipart part `file`, bearer token, JPEG/PNG/WebP) → `201 { id, url, thumbnailUrl, width, height }`; failures `400 MEDIA_INVALID`, `401 UNAUTHENTICATED`, `413 MEDIA_TOO_LARGE {maxBytes}`, `429 RATE_LIMITED`; downloads at `GET /api/media/files/{key}` with unguessable keys that clients never build or parse.
- Alternatives: Separate payloads per mutation (more cache bookkeeping on the client); per-platform URL host checks (brittle).
- Consequences: P2-05 implements this exactly, decides whether downloads need a token (ARCHITECTURE §6), adds a request-size limit for `/api/media`, and puts the BR-12.7 decision for `User` in one visibility component that Phase 4 completes.

## D-053 — Mobile profile and settings conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P2-06
- Status: ACTIVE
- Context: Choices in the own profile, edit profile and settings screens.
- Decision: Photo upload is one request with a busy overlay (fetch reports no progress); a failed upload keeps the prepared photo so retry re-uploads it; the app passes no byte limit to the image service and reacts to `MEDIA_TOO_LARGE.maxBytes` instead (the server owns the limit). Saving edit profile sends only changed fields, `updateProfile` first and `setSocialLinks` second, and a retry never repeats a step that succeeded; the hometown picker saves on tap. Media requests carry the bearer token only to the API host. The language chosen in Settings is applied at once, stored locally (AsyncStorage, D-031) for the next start before sign-in, sent to the server with `setLanguage`, and every request carries `Accept-Language`; a failed `setLanguage` keeps the device choice and shows a toast. Switching to public asks for confirmation (BR-12.6 accepts pending requests). Privacy and notification switches are optimistic with rollback. The app version for feedback comes from `expo-constants`. Profile sections owned by later phases are designed empty panels. Jest runs with `maxWorkers: 50%`; tests that only check logic mock out heavy animation (the celebration queue test mocks `Confetti`) rather than raising timeouts.
- Alternatives: Upload progress through a native upload module; adopting the server's account language at sign-in.
- Consequences: Adopting `account.language` on first sign-in when no local choice exists is a possible refinement (noted for P6-03).

## D-054 — Profile, media and settings implementation choices
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev, refined by review) · Task: P2-05
- Status: ACTIVE
- Context: ARCHITECTURE §6 left the media download access decision to P2-05; several other implementation choices could reasonably have gone another way.
- Decision: Media downloads need a bearer token and are authorized on every request through `VisibilityPolicy` (owner always; avatar or cover for any signed-in user while the owner is visible; check-in photo only when the owner's content is visible to the caller; unattached upload only for its owner; everything else the same 404 as an unknown key), so BR-17.5 still holds after an account turns private; responses carry `private` cache headers. Keys are 256-bit random and different for the display version and the thumbnail. A replaced or cleared avatar or cover is deleted at once (row now, files after commit); re-sending the current media id is a no-op. Media URLs are absolute: `gezgin.media.public-base-url` (`GEZGIN_MEDIA_PUBLIC_BASE_URL`) is required outside `dev` and `test` and startup fails without it; in `dev`/`test` the request origin is used. Uploads: refused early from `Content-Length` above the limit plus 64 KiB, chunked bodies stopped by a 6 MB multipart ceiling; pixel limit 16 000 000 checked from the header before decoding for JPEG, PNG and WebP; at most 2 concurrent decodes (wait 1 s, then `429 RATE_LIMITED`); EXIF orientation applied for JPEG (the client re-encodes to JPEG anyway). Rate limits: uploads 60 per user and 200 per address per hour, feedback 5 per user and 30 per address per hour, address counted first. Route-specific filters and entry points match the decoded, routed path (`RequestPaths.routed`), never the raw request URI (an encoded-path bypass found in review). Static pages are classpath files `static-pages/<slug>.<tr|en>.txt` validated at startup. Feedback is deleted with the account (free text may hold personal data). Unverified accounts are treated like suspended ones (not found). Erasers run media 10, profile 20, notification 30, moderation 40.
- Alternatives: Capability URLs without a token (a URL would outlive a privacy change); relative media URLs (every client must resolve them); static pages in a database table (needs an editing UI); keeping feedback anonymized.
- Consequences: Phase 3 serves check-in photos through the same matrix and must call `MediaService.photos` only behind the policy. Phase 4 fills the policy's follow and block lookups. A file whose deletion fails after commit stays on disk unreachable (no sweeper). P6-05 documents `GEZGIN_MEDIA_PUBLIC_BASE_URL` and the media storage adapter.

## D-055 — API smoke design
- Date: 2026-11-29 · By: coordinator (implemented by backend-dev) · Task: P2-GATE
- Status: ACTIVE
- Context: TESTING §1.4 asks for a scripted journey through the public API that grows each phase, starts and stops everything itself, and ends with `API-SMOKE: PASS` or `FAIL`. How to run the backend, how to write the journey and what to assert about sessions could each have gone another way.
- Decision: `scripts/api-smoke.sh` starts the Compose stack with `dev-up.sh`, builds the `bootJar` and runs it with the `dev` profile (not `bootRun`, so no Gradle daemon or wrapper process stays behind), on port 58080 or a free port found by `scripts/smoke/free-port.mjs` (D-054: Windows may reserve 58080), waits for `/actuator/health`, runs the journey and always stops the backend and the stack (`dev-down.sh`) on every exit path, failing if the port is still held. The journey is plain Node.js (`fetch`, no dependencies) in `scripts/smoke/`: one module per phase exporting named steps, run in order by `run.mjs`, which stops at the first failing step and names it. Requests are hand-written equivalents of the mobile documents. Each run uses a unique identity, so it works against a database holding earlier runs and after `--reset`. Verification codes are read from the Mailpit API. Session assertions follow BR-16.8 and BR-16.9 exactly: replaying a rotated refresh token is rejected and kills the refreshed session too (family revocation, D-047), and `logout` ends only the current session (checked against a third live session). `SMOKE_SABOTAGE=1` flips one assertion to prove the fail path.
- Alternatives: Running the mobile app's generated documents through Apollo in Node (extra dependencies and a build step for the smoke); a Java integration test (already covered by the backend gate; the smoke must exercise the packaged jar and the real stack); leaving the stack running after the smoke (would leave background processes, forbidden).
- Consequences: Each phase gate adds `scripts/smoke/phaseN-<topic>.mjs` to `PHASES` in `run.mjs` and keeps the earlier steps. The smoke stops the local stack even if it was running before; run `bash scripts/dev-up.sh` again afterwards when needed.

## D-056 — Places and check-ins contract
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P3-01
- Status: ACTIVE
- Context: P3-01 fixes the Phase 3 contract (API_CONTRACT §10–§11, schema files `common`, `place`, `checkin`, `visit`, `gamification`). Several shapes could reasonably have been chosen differently.
- Decision: (1) Every `Place` the API returns has an internal id: `nearbyPlaces` and `searchPlaces` store the provider results they return, so `createCheckIn` takes only `placeId`; an unknown place is `PLACE_NOT_FOUND`, a malformed id `VALIDATION_FAILED`. (2) `nearbyPlaces(position, query, limit)` and `searchPlaces(text, near, limit)` are bounded lists (default 20, at most 50), not connections — an explicit exception to §4, because a result that mixes provider and stored data has no stable cursor; the nearby radius is a server rule, not an argument. (3) `Place` carries `viewerVisitCount`, `viewerFirstVisitAt`, `viewerLastVisitAt`, `grantsBadge` and `obtainableBadges` (empty until Phase 5); a place's check-ins come only from `placeCheckIns`. (4) `scoringEligible` and the non-scoring reason are readable only in the author's `CheckInResult` (creation and replay), never on `CheckIn`, so moderation flags stay private; `CheckInResult.isReplay` marks a replay, which returns the original result. (5) Gamification result shapes are fixed now and may only grow: `PointsBreakdown` with `PointLine { reason, amount }` over the full `PointReason` list of SEED_CATALOG §2, `BadgeSummary`, `ChallengeSummary`; `challengeProgress` lists the active challenges this check-in changed; `CheckInResult.user` and `DeleteCheckInPayload.user` return the viewer's refreshed profile. (6) `createCheckIn.position` and `accuracyMeters` are nullable so `LOCATION_REQUIRED` and `LOCATION_INACCURATE` (missing accuracy counts as inaccurate) stay reachable; `isMocked` defaults to false; a bad media id is `VALIDATION_FAILED` (BR-3.3), unlike profile media (`MEDIA_INVALID`). (7) `updateCheckIn` follows the profile convention (null unchanged, empty caption clears); `mediaIds` is the complete new ordered set. For update and delete, `NOT_FOUND` (unknown, deleted or invisible) comes before `FORBIDDEN` (visible, not the viewer's); deleting an already deleted own check-in answers `success: true`. (8) Privacy: `checkIn(id)` is `NOT_FOUND` for anything the viewer may not see; a hidden user's `userCheckIns`, `visitedPlaces` and `visitedRegions` are empty, never null and never an error; a blocked, suspended or unknown user is `NOT_FOUND`; `placeCheckIns` silently leaves out hidden and blocked authors. (9) `visitedPlaces` is a plain list of lean entries (`placeId`, name, category, position, visit count, first and last visit) because the map clusters on the device and needs every marker; the marker sheet reads `place(id)` and `userCheckIns(userId, placeId)`. `visitedRegions` returns cities (key, name, province code, country code, places count, last visit) and countries. (10) Rule values reach the app through `checkInRules { maxPhotos captionMaxLength maxUploadBytes }`; the radius and accuracy limits reach it only inside `TOO_FAR_FROM_PLACE` and `LOCATION_INACCURATE` details. (11) `PlaceCategory { code, name (localized), iconKey }`; radius classes are not exposed. (12) `PageInfo` and `PositionInput` live once in `common.graphqls`. No error code was added.
- Alternatives: Provider references in results resolved at check-in time (two id kinds in the client, harder de-duplication); cursor pagination for search (no stable order across provider pages); exposing `scoringEligible` on every check-in (would reveal moderation flags to followers); a connection for visited places (the map needs all markers at once).
- Consequences: A search writes provider places to the database; P3-02 sets the storage and refresh rules after checking the provider terms (BR-18.3). P3-03 adds a `checkin.edited_at` column (not in DATA_MODEL §3) and returns empty gamification lists and an empty points breakdown until P5-02 to P5-04 fill them. Tasks that replace stubs update the matching `NOT_IMPLEMENTED` cases in `CheckInContractIT`. Phase 4 fills `VisibilityPolicy`'s follow and block lookups, on which the check-in reads depend.

## D-057 — Places implementation, landmark corrections and Google storage policy
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P3-02
- Status: ACTIVE
- Context: P3-02 had to verify the 25 landmark positions before seeding them, check the provider's terms on storing place data (BR-18.3) and make several implementation choices.
- Decision: (1) Landmark positions were compared with Wikidata P625 (and the English Wikipedia coordinates) and an OpenStreetMap Nominatim lookup; a catalog position within about 100 m of the sources or inside their spread is kept, one more than 100 m off and confirmed by two sources is corrected. Corrected in SEED_CATALOG §3.1 in this commit: `LM_TOPKAPI` 41.0115, 28.9833 → 41.0130, 28.9840 (177 m; Wikidata Q170495, en.wikipedia, OSM) and `LM_SAFRANBOLU` 41.2445, 32.6930 → 41.2494, 32.6833 (977 m; the catalog point was the modern town centre, not the old bazaar; Wikidata Q192501, en.wikipedia). The other 23 are kept; the region-like ones (Kapadokya at Göreme, Ölüdeniz between the Blue Lagoon and Belceğiz beach, Uzungöl) sit well inside their zones. Seed localities are best-knowledge district names (cosmetic; the province code is authoritative). (2) Google storage finding (Places API policies, current page): place ids may be stored indefinitely; latitude and longitude may be cached for at most 30 consecutive calendar days; other content only as the Service Specific Terms expressly permit; photos and reviews need their attributions and photo names expire. Policy: store only id, name, address, position, category and region fields with `last_synced_at`; request no photos, reviews, ratings or hours (so `Place.photo` is null for Google places); `places.cacheRefreshDays` (30) is the longest stored provider data is served without refresh — nearby and search leave out stale `GOOGLE` rows and reading one place refreshes it first. Stale rows are not deleted because check-in history references them (a gap against a strict reading of the coordinate rule; H-014). (3) `grantsBadge` is true when the place lies within the zone radius of at least one seeded landmark (provider `SEED`, external id `LM_*`), per D-017; P5-03 reuses those rows. (4) `nearbyPlaces` and `searchPlaces` share one per-user budget, `gezgin.places.limits.searches-per-user-per-minute` (default 60 per fixed minute); requests that fail validation do not count; `place` and `placeCategories` are not limited. (5) Provider failures never reach the client: they are logged (kind and status only, never the key) and stored places answer alone. Google is used only when `gezgin.places.provider=google` and a key is set; the key travels only in the `X-Goog-Api-Key` header. (6) Type mapping: primary type first, then `types` in response order; the generic `tourist_attraction` maps to `TOURIST_AREA` only when nothing specific maps; `ANCIENT_CITY` is set only by seed or admin; `food` is not mapped. (7) Category radii are seeded numbers (200 or 1000) in `place_category` per BR-2; a test fails if they diverge from the setting defaults; a NULL category radius falls back to `checkin.defaultRadiusMeters`; the effective radius (place → category → default) is `EffectiveRadius.resolve`, exposed through `PlaceDirectory.find(id)`. (8) `user_place_visit` follows the account by cascade (no eraser; it holds only the user's own counters). (9) Schema deviations from DATA_MODEL §2: `photo_ref` became `photo_url` and `photo_attribution`; added `name_normalized`, `search_text`, `created_at`, `place_category.sort_order`. Text matching uses folded `LIKE` (Turkish-aware folding, no trigram extension). The nearby name filter matches the stored name; `searchPlaces` also matches English landmark names. Ties are ordered by rounded distance, then name, then id, as the client sees them.
- Alternatives: Keeping the catalog values (Safranbolu's zone would have missed the bazaar); deleting stale provider rows (breaks check-in history); trigram indexes (needs a PostgreSQL extension); per-operation limits.
- Consequences: P3-03 uses `PlaceDirectory` for the radius and region fields and writes `user_place_visit`. `PlaceSeedIT` still carries a map of the two corrections; with the catalog corrected it should compare all 25 rows strictly (P3-03 row). If the `place` table grows into the hundreds of thousands, revisit the `LIKE` scans. The owner confirms the storage reading (H-014) and runs the first real provider calls once a key exists (H-001).

## D-058 — Mobile check-in flow conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P3-04
- Status: ACTIVE
- Context: P3-04 built the check-in flow against the D-056 contract; several behaviors could reasonably have been chosen differently.
- Decision: (1) `clientRequestId` comes from `expo-crypto` `randomUUID()` (wrapped in `src/lib/uuid.ts`), generated once per compose session and reused for every retry. (2) The device position is read fresh on every submit attempt, so a retry after "too far", "inaccurate" or "location required" uses the new position with the same request id. (3) `createCheckIn` is treated as lost after 30 s without an answer (`submitTimeoutMs`, a technical value): the retryable "No connection" notice appears and the retry reuses the id, so a request that did arrive comes back as a replay. (4) Name search on the check-in screen uses `nearbyPlaces(query)`; `searchPlaces` belongs to Explore. The client keeps no minimum-length constant: a server `VALIDATION_FAILED` for a too-short query shows "Keep typing" (the optional contract request to expose the minimum length is declined as unnecessary). (5) The compose session (request id, caption, photos, result) lives in a Zustand store that exists only while the flow is open; the result screen reads the one-time `CheckInResult` from it and, when it is gone (deep link, restart), says so and offers "View check-in". (6) Photos upload as soon as they are chosen, one after another; a failed photo stays as a tile (retry when retryable, replace or remove) and blocks submit with a stated reason; order is the order added and replace keeps the slot (no drag reordering). Replaced or removed uploads stay unattached and are removed by the 24-hour cleanup (D-054). (7) Result replaces Compose with no back and no swipe; "Done" closes the modal, "View check-in" closes it and opens the check-in; empty points, badge and challenge sections are hidden. (8) `Query.place(id)` reads from the Apollo cache when the place is known, so Compose opens without a request. (9) The rate-limit notice counts down `retryAfterSeconds` and keeps its retry disabled until zero. (10) A guard test (`no-rule-values.test.ts`) fails if check-in, places, location or media code binds a number to a rule-like name; remaining numbers are technical timings named `...Ms`.
- Alternatives: A `Math.random` UUID (not a secure source) or the `uuid` package (needs a polyfill); reading the position once when the list opens; uploading photos only at submit (a slow, all-or-nothing share); keeping the result in the Apollo cache only.
- Consequences: `expo-crypto` needs a development-build rebuild (HANDOFF §4). P3-06 replaces the check-in placeholder that "View check-in" opens; P5-08 builds the celebration on this result screen. Closing compose drops the draft without asking (P6-03 may add a discard confirmation with `useLeaveGuard`).

## D-059 — Place detail and map conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P3-05
- Status: ACTIVE
- Context: P3-05 built the place detail and added the first map; the map must build and run without keys (H-002), be mockable, and be reused by P3-08.
- Decision: (1) `react-native-maps` 1.29.11 (the SDK 58 resolution, equal to the ARCHITECTURE §2 pin) is configured only through its config plugin, which reads `GOOGLE_MAPS_ANDROID_API_KEY` and `GOOGLE_MAPS_IOS_API_KEY`; unset or empty means no key. Android always uses the Google provider; iOS uses it only when the non-secret `extra.googleMapsIos` flag says the build carries the Google Maps SDK, otherwise the system map — so a keyless iOS build does not fail. (2) Screens never import `react-native-maps`: the wrapper `MapSurface` lives in `src/features/map/` (it uses `@/ui` tokens) with `interactive`, `points` and `onPointPress` for P3-08; Jest mocks the library globally in `jest.setup.js`. (3) The place preview is static (no pan, zoom, rotate or tilt; touches pass through; Android lite mode) and one labelled image for screen readers. (4) `placeCheckIns` paginates through an Apollo field policy keyed by `placeId` (a page with a cursor is appended, a first page or refetch replaces); P3-06 may give `userCheckIns` the same policy. (5) The place screen refetches the place and its check-ins when it regains focus (`useRefetchOnRefocus`), so counts are current after a check-in without coupling to the compose code. (6) Country names come from `Intl.DisplayNames` with a fallback to the country code (Hermes support is a device-QA item). (7) A place with no landmark badge and no obtainable badges shows a quiet line instead of hiding the section. (8) No "Open in maps" or directions action in this version.
- Alternatives: Setting the keys in `ios.config` / `android.config` fields (two sources of truth); a static map image API (also needs a key); `updateQuery` pagination; hiding the badge area when empty.
- Consequences: The development build must be rebuilt (new native module). P3-08 reuses `MapSurface` and still has to build the designed `MapMarker` and cluster marker (DESIGN_SYSTEM §9.6). P3-06 replaces or extends `PlaceCheckInItem` with `CheckInCard`. Phase 5 swaps the medal glyph in the badge rows for `BadgeArt`.

## D-060 — Check-in lifecycle implementation choices
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev, checked by review) · Task: P3-03
- Status: ACTIVE
- Context: BR-3, BR-5 and BR-6 leave several details open (reason precedence, which check-in the travel check compares with, window edges, replay of deleted check-ins, photo handling on delete), and Phase 5 needs a fixed way to join the check-in transaction.
- Decision: (1) When several non-scoring conditions apply, the reported reason is the most serious: `MOCKED_LOCATION`, then `IMPLAUSIBLE_TRAVEL`, then `SAME_PLACE_COOLDOWN` (BR-3.8 to BR-3.10 do not rank them); each condition is evaluated independently. (2) BR-3.9 compares with the user's most recent check-in **including deleted ones** (deleting must not evade the travel check; BR-6.2 names only cooldown and rate limits, so this is an extension), using the two places' positions, not the unverified device positions; zero elapsed time is unbounded speed; both thresholds are strict (`>`). (3) `checkin.moderation_flag` (`MOCKED_LOCATION` first, else `IMPLAUSIBLE_TRAVEL`) is set whenever BR-3.9 or BR-3.10 applies, whatever reason is reported; a cooldown alone is not flagged; P4-05 and P6-01 read it through `ix_checkin_flagged`. (4) A replay of a since-deleted check-in is `NOT_FOUND` and creates nothing; a normal replay returns the check-in as it is now with the stored eligibility, reason and awards and the current profile. (5) Photos are deleted when a check-in is deleted (rows now, files after commit), so their URLs stop working. (6) `user_place_visit` is recounted from the remaining non-deleted check-ins on delete; a place with no remaining visit has no row. (7) Windows: hourly limit `created_at > now − 1 h`, cooldown `created_at > now − hours`, daily limit `created_at >=` Europe/Istanbul midnight; `retryAfterSeconds` is the time until one slot frees (rounded up, at least 1; the longer wait when both limits apply). (8) City key: the province code in Turkey, otherwise `CC:adminArea` compared case-insensitively; a place without those fields has no city. (9) One global lock order for every path that changes a user's check-ins — `user_account` `FOR NO KEY UPDATE`, then `user_stats` `FOR UPDATE`, then the check-in row, then media — taken by create, delete and edit, so account deletion (which holds `user_account FOR UPDATE`) never deadlocks with them (race tests, sabotage-checked). (10) `CheckInCreated` and `CheckInDeleted` are published inside the transaction through synchronous `@EventListener`s ordered points → badges → challenges; `CheckInCreated` carries eligibility, reason, photo count and the BR-4.4 first-visit flags with `cityKey` and `countryCode`; `CheckInDeleted` carries `wasScoringEligible` and the no-longer-visited flags and is published once per real deletion. Listeners record points lines, new badge ids, completed challenge ids and progress in the event's `CheckInAwards` accumulator (an amount of 0 is a no-op; negative amounts and `REVERSAL` are illegal at creation); the snapshot is stored as `checkin.awards` and rebuilds the result on replay; a failing listener rolls back the check-in. (11) `editedAt` is set only when the caption or the photo list really changes. (12) `placeCheckIns` filters per author through the policy and examines at most 1000 rows per request (a technical bound), then returns what it has with `hasNextPage: true` and a continuation cursor. (13) Cursors encode `(createdAt in microseconds, id)`; `created_at` is truncated to microseconds; a cursor time outside 1970–9999 is `VALIDATION_FAILED`. (14) `ACCOUNT_SUSPENDED` cannot occur on a signed-in check-in, because D-047 rejects the session first (`UNAUTHENTICATED`). (15) Deviations from DATA_MODEL §3 (recorded in §10): `device_mocked`, `moderation_flag`, `awards`, `edited_at`; device columns `NOT NULL`; `checkin_photo` without a surrogate id; `like_count` and `comment_count` exist but are maintained only from Phase 4.
- Alternatives: Reporting the first condition found; excluding deleted check-ins from the travel check (a delete-and-retry loophole); keeping photos of deleted check-ins (D-054's download check does not look at `deleted_at`); after-commit events (would break BR-5's single transaction); recomputing replay results from the ledger.
- Consequences: P5-02 to P5-04 implement listeners against this event and accumulator design and resolve stored ids in `gamification/CheckInRewardsController`. A user who deletes a mistaken check-in can still trigger the travel flag on the next one. P4-02 may replace the `placeCheckIns` scan with a policy-provided predicate; P4-03 must order its erasure before the check-in eraser (order 15) or cascade.

## D-061 — Check-in card, journal, detail and editing conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P3-06
- Status: ACTIVE
- Context: P3-06 built the shared check-in card, the profile journal, the detail, edit and delete, and the photo viewer; several behaviors could reasonably differ.
- Decision: (1) One `CheckInFields` fragment feeds every list and the detail (it replaces `PlaceCheckInFields`); `Query.checkIn(id)` reads from a check-in a list already loaded. (2) `userCheckIns` is cached per `userId` and `placeId` with the append-or-replace policy of `placeCheckIns` (D-059). (3) Edit sends only what changed; when the photos changed it sends the complete ordered `mediaIds`; a caption-only edit omits `mediaIds`; an empty caption clears. (4) Edit and Delete follow `viewerCanEdit` / `viewerCanDelete` separately; a Report action is offered when `viewerCanEdit` is false — the client compares no ids for permissions (it compares the author id with the session user only to pick the own-profile tab when following the author link). (5) The photo viewer is a route (`/check-in/[id]/photos?index=`, full-screen fade modal); zoom limits (4×, double tap 2.5×) and dismiss thresholds (18 % of the height, 900 pt/s) are presentation values in code, not tokens. (6) The delete dialog says points are taken back and counts updated (BR-6.3) without stating numbers; on success the check-in leaves every cached list, counters come from `DeleteCheckInPayload.user`, and the cached entry is evicted when the screen unmounts. (7) The Phase 4 social area is an empty slot (`CheckInSocialSlot`, card `footer`), no placeholder buttons. (8) `react-native-gesture-handler` is a declared dependency at the SDK 58 version (`~3.3.0`, installed with `npx expo install`) and the root layout wraps the app in `GestureHandlerRootView`.
- Alternatives: Separate fragments per list (cache duplication); always sending `mediaIds` (relies on the server's no-op handling); a viewer inside the card (no deep link, harder back handling); placeholder like and comment buttons (fake content).
- Consequences: P4-06 fills the social slot and restores a detail → likers navigation test (the placeholder-based one was replaced); P4-07 reuses `useUserCheckIns(userId)`, `JournalEmpty` and `JournalFooter` and must read `isContentHidden` from the profile query; P4-10 wires the Report action to `reportContent`. The development build needs a rebuild (gesture-handler native code).

## D-062 — Visit map query choices
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P3-07
- Status: ACTIVE
- Context: P3-07 implemented `visitedPlaces` and `visitedRegions` (D-056 shapes) for maps of thousands of check-ins.
- Decision: (1) Both queries live in `checkin` next to `CheckInAccess` (privacy through `VisibilityPolicy`) and read `user_place_visit` joined with `place` through its primary key: `visitedPlaces` is one statement, `visitedRegions` two (cities, countries, grouped in SQL), plus the constant visibility lookup; no new index. A statement-count test over 2 000 places and 4 000 check-ins proves the count does not grow. (2) Order: places by last visit descending, then place id descending; cities and countries by last visit descending, then country code and group. (3) Cities follow BR-1.3 and D-060: Turkey groups by province named from `province`; elsewhere by `lower(btrim(admin_area))` keyed `CC:Name`, the displayed spelling being the first in code-point order; a place without the fields counts for its country only. (4) Country names come from the JDK's CLDR locale data in the request language (Turkish default), falling back to the code. (5) Privacy: own map always; another user's only when that user's content is visible; hidden → empty lists without error; unknown, blocked or suspended → `NOT_FOUND`.
- Alternatives: A country-name table of our own (maintenance); a `place` module home (the privacy decision lives in `checkin`); a connection for markers (rejected in D-056).
- Consequences: The Turkish name of Turkey follows the JDK's CLDR version. P3-08 receives `DateTime` strings with millisecond precision like every other field.

## D-063 — Visit map conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P3-08
- Status: ACTIVE
- Context: P3-08 built the personal visit map and the profile preview on `MapSurface` (D-059) and the D-062 queries.
- Decision: (1) Clustering is an in-house grid in the Web Mercator plane (cells of 56 screen points that move only with zoom, one linear pass, grouping stops at zoom 17), applied only to the places in view plus a margin, so thousands of places never become thousands of native markers; no dependency. (2) A cluster tap animates to the fit region of its members, at most half the current span, so places at identical coordinates still separate. (3) Regions and bounds are computed on the longitude circle (antimeridian-safe); cells do not wrap, so two places exactly at the seam stay separate markers. (4) One `VisitMap` query (`user(id) { isContentHidden }`, `visitedPlaces`, `visitedRegions`) serves the screen and the profile preview; "hidden" comes from `User.isContentHidden`, never from an empty list. (5) The marker sheet shows the map entry at once, `place(id)` adds category name and address, and the visits come from a separate `UserPlaceCheckIns` document. (6) Native markers are not reachable by screen readers, so the regions sheet's Places tab is the accessible route to every place (choosing one moves the map and opens its sheet). (7) Custom markers re-capture for 600 ms after mount (`tracksViewChanges`), a selected pin is rebuilt through its key. (8) The opening fit happens once; a refetch never moves the view. (9) Technical map values live in `src/features/map/maps-settings.ts` (presentation, not rules). (10) Empty copy differs for the own map (with a check-in action) and another user's map. The map never asks for the device location (MAP-8; a source guard test enforces it).
- Alternatives: `supercluster` or a native clustering library (a dependency for what a grid does); clustering all places regardless of the view; deriving "hidden" from an empty list (indistinguishable from no visits).
- Consequences: Phase 4 reuses the screen for other users' maps as is. Map rendering, marker bitmaps and gesture feel are device-QA items (HANDOFF §4).

## D-064 — Social, feed, discovery, notifications and moderation contract
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P4-01
- Status: ACTIVE (item 4, the `unblockUser` answer, refined by D-066)
- Context: P4-01 fixes the Phase 4 contract (schema files `social`, `feed`, `explore`, `notification`, `moderation`; additive `User` and `CheckIn` fields; API_CONTRACT §7, §10, §11) for five backend and five mobile tasks.
- Decision: (1) Every follow operation returns `FollowPayload { user, viewer }`; `user.viewerRelationship` says `FOLLOWING` or `REQUESTED`. Blocking returns `BlockPayload { userId, isBlocked, viewer }` because the blocked user is `NOT_FOUND` afterwards. (2) No outgoing-requests list (cancel happens from the profile in state `REQUESTED`); `incomingFollowRequestCount` feeds the requests badge. (3) `blockedUsers` returns a `BlockedUser` with basic identity, never a `User` — the only place a blocked user is visible. (4) Idempotency: `acceptFollowRequest` succeeds as a no-op when the user already follows the viewer and is `NOT_FOUND` with neither request nor follow; `unblockUser` succeeds for any existing user (never reveals who blocked whom); `blockUser` is `NOT_FOUND` when the target has blocked the viewer. (5) `Notification` is one flat type with nullable references and a `target` enum (`USER`, `CHECKIN`, `BADGE`, `CHALLENGE`, `LEADERBOARD`) covering all eight BR-15.1 types; `badge` and `challenge` reuse `BadgeSummary` / `ChallengeSummary` (null until Phase 5); `MONTHLY_CHAMPION` carries `month`. Notifications whose actor is blocked or suspended or whose check-in or comment is gone are omitted; `notification(id)` serves push taps; push data is `{ notificationId, type }`. `markAllNotificationsRead` takes no input (the one exception to the input-object rule). (6) Push tokens: `ExponentPushToken[...]` or `ExpoPushToken[...]`, at most 255 characters, else `VALIDATION_FAILED` (rule `Format`); a token held by another account moves to the viewer. (7) Reports: a repeat on the same open target returns the existing report with `alreadyReported: true`; the target must be visible (report before blocking); own content is `VALIDATION_FAILED` (rule `OwnContent`); photos are reported by `Photo.id`. (8) Comments are oldest first; an identical comment within 30 s is `VALIDATION_FAILED` (rule `Duplicate`); `commentRules { maxLength }` exposes the length limit, the per-minute limit stays server-side (`RATE_LIMITED`). (9) `likeCount` and `commentCount` are the maintained counters and may exceed the visible likers and comments lists. (10) `searchUsers` and `searchCities` are connections (text 2 to 100, Turkish folding); `exploreSections(position?)` returns previews with `hasMore` and omits `NEARBY` without a position; `exploreSection(kind, position?, first, after)` serves "see all"; `City` has `placeGroups` (`LANDMARKS`, `HISTORIC_TOURIST`, `OTHER`) and paged `places(group)`, and `City.code` equals `VisitedCity.key`. (11) New fields resolve trivially until implemented (counts from the existing columns; `viewerHasLiked`, `followsViewer`, `hasRequestedViewer` false; city and notification badges null) so the current app keeps working. No error code added.
- Alternatives: A notification union or interface (more client code for the same data); an outgoing-requests screen; returning `User` for blocked users (would contradict "blocked → NOT_FOUND"); exposing the comment rate limit.
- Consequences: P4-02 implements `followsViewer` / `hasRequestedViewer` and the follow and block operations; P4-03 computes `viewerHasLiked` and maintains the counters; P4-04 decides push-token storage (DATA_MODEL §3 sketches it per session, but tokens move between accounts); P4-05 needs two new runtime settings (explore preview size, report rate limit) that BR-2 lacks. Each task removes its operations from the `NOT_IMPLEMENTED` cases of `SocialContractIT`.

## D-065 — Mobile feed, likes and comments conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P4-06
- Status: ACTIVE
- Context: P4-06 built the home feed, likes, the likers list and comments against the D-064 contract; several behaviors could reasonably differ.
- Decision: (1) Feed refresh merges instead of replacing: Apollo writes a refetch with overwrite, so pull to refresh fetches page 1 with `no-cache` and writes it itself; the `homeFeed` policy (`keyArgs: false`) merges by position — new items on top, loaded older pages kept, deleted items dropped, a clean start when the new page does not reach the loaded list; `cursorList` also skips nodes already present (benefits every list). (2) Likes bypass Apollo's automatic cache write (`no-cache` plus a manual write) so an answer for an older tap never flashes over a newer one; one request in flight per check-in, taps only change the wish, a differing wish is sent after the answer (three taps → one request, the last tap wins); rollback restores the last server-confirmed state with a localized toast; feedback is a light haptic on like and a 1.3 spring pop (none under reduce motion). (3) Adding a comment uses a pending row, not a blind optimistic one: on failure the text returns to the field with the reason (`NotBlank`, `Size`, `Duplicate`, `RATE_LIMITED` with a countdown, `NOT_FOUND`); the comment is appended to the cache only when no older page is unloaded, otherwise a toast points to the earlier comments. (4) The composer waits for `commentRules`; when the rules fail to load there is a retry panel and no composer — the limit is never guessed. (5) The feed empty state is chosen by the server's `followingCount`: 0 or unknown → "Find people to follow" (search and Explore links), above 0 → "Nothing new yet" with a check-in action. (6) The likers entry is plain "No likes yet" at 0 likes and a link above 0 — always from the counter, never from a list length. (7) `UserRowFields` (id, username, names, avatar) is the minimal person fragment; `UserRow` has a `trailing` slot for follow buttons.
- Alternatives: Plain `refetch` (drops loaded pages); Apollo optimistic responses for likes (an older answer can overwrite a newer tap); blind optimistic comments (out-of-order rows when earlier pages are unloaded); a client-side comment limit fallback.
- Consequences: P4-07 extends `UserRowFields` with follow state and fills the `trailing` slot; P4-08 replaces the search placeholder the empty state links to. When P4-03 lands, check that the real `homeFeed` cursors behave as the merge assumes (keyset on `createdAt, id`).

## D-067 — Mobile profiles and follow flows conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P4-07
- Status: ACTIVE
- Context: P4-07 built other users' profiles, the follow button, followers, following and follow requests against D-064. (D-066 is reserved for P4-02, which its own code already cites; it is recorded when that task's review completes.)
- Decision: (1) Unfollow and cancel-request ask for confirmation; follow, accept and reject do not. (2) Every relationship and visibility on screen comes from the server: `viewerRelationship`, `isContentHidden`, `followsViewer`, `hasRequestedViewer` and error codes; `isPrivate` is never read for visibility, and the only id comparison is the redirect of the own id to the profile tab. The viewer's own followers list (with "Remove") is recognized from the list owner's `SELF` relationship returned by the query, not from ids. (3) The six follow mutations run one at a time per control through `useFollowActions`; Apollo writes the payload's `user` and `viewer`; `follow-cache.ts` removes from cached lists only what the operation removed; accept and reject evict the cached request count; a changed relationship drops that user's cached journal, map and lists so they reload under the new visibility. (4) A follow request's cache identity is its requester (`FollowRequest` has no id). (5) Followers and following tiles of another user are not buttons while `isContentHidden`. (6) Another user's Overview omits owner-only parts (progress, achievements, edit actions, the Badges and Statistics "Open" actions) and the hometown section when none is set. (7) The profile's more menu (Report, Block) shows whenever the profile is not `NOT_FOUND`; P4-10 fills its dialogs.
- Alternatives: Optimistic relationship changes (the client would guess private-account behavior); confirmations on every follow action; detecting the own list by comparing ids.
- Consequences: P4-10 implements the Report and Block dialogs behind the existing menu; P5-09 fills the statistics and badge sections, including the other-user variants.

## D-066 — Follow, privacy and blocking implementation; the privacy core
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev, refined by two review rounds) · Task: P4-02
- Status: ACTIVE
- Context: P4-02 made the social graph real and retrofitted every user-content read onto `VisibilityPolicy` (BR-12.8). The review found an existence oracle in `unblockUser` and several lock-order risks; their outcomes and the remaining design choices are recorded here.
- Decision: (1) `VisibilityPolicy` is the only decision point and exists in two forms that are tested to agree on every relationship: the Java decision table (`of`, `ofAll` batch, `blockState`, `maySeeAvatar`) and SQL predicates (`foundSql`, `contentVisibleSql`, `blockListSql`, always applied to columns qualified with the caller's alias). `placeCheckIns` and later the feed and search filter in SQL with them, so pages are exact (the 1000-row scan of D-060 is gone). (2) Blocking: blocked in either direction is `NOT_FOUND` everywhere, identical to an unknown id. `unblockUser` answers `NOT_FOUND` when the target blocked the viewer and the viewer did not block them (refines D-064 item 4, which had let it succeed and so revealed the block); `NONE`, `BLOCKED_BY_VIEWER` and `BOTH` succeed. `blockUser` is `NOT_FOUND` only in the `BLOCKS_VIEWER` state; a repeat block in `BOTH` is a plain idempotent success. The single exception to "blocked means not found" is that a blocker may fetch the avatar (not the cover) of the user they blocked, for the blocked list. (3) Self on any follow or block operation is `VALIDATION_FAILED` (`userId`, rule `NotSelf`). (4) Counters change only when a row was really inserted or deleted, in the same transaction, and cannot go negative (check constraint); follower counts include suspended followers while lists omit them (BR-12.5 counts approved follows). (5) Lock order for every path (DATA_MODEL §10): the account-deletion advisory lock (taken through the new `AccountDataEraser.prepare` hook, before the account row), the social graph advisory lock (shared for pair operations, exclusive only for a switch to public with pending requests), `user_account` rows `FOR NO KEY UPDATE` in SQL order, `user_stats` rows in SQL order (never `UUID.compareTo`, whose order differs from PostgreSQL's), check-in rows, media. Account deletions are serialized; the password is verified before the deletion lock and the hash is re-checked after the row lock (a changed hash answers `INVALID_CREDENTIALS`), so wrong-password attempts never queue for the lock. A switch to public that finds requests only after locking the owner's row retries once through the exclusive branch (`PrivacyLockRetry`, at most 3 attempts). (6) BR-12.6: switching to public auto-accepts every pending request in the same transaction; going private keeps followers. (7) Events `FollowCreated` (public follow), `FollowRequestCreated` and `FollowRequestAccepted` (explicit and auto-accept; no `FollowCreated` for them) are published inside the transaction only when a row changed; listeners must never let a delivery problem escape. (8) The social eraser runs at order 25 and corrects other users' counters; erasers touching other users' rows follow the lock order or use `prepare`.
- Alternatives: Pure Java filtering with scan bounds (inexact pages); an `unblockUser` that always succeeds for any well-formed id; per-user rather than global serialization of deletions (did not remove the mutual-deletion deadlock); dropping the exclusive graph lock entirely (deadlock between a requester's pair operation and the owner's switch).
- Consequences: P4-03 and P4-05 reuse the SQL predicates and `ProfileDirectory.users()`; P4-03's like and comment erasure runs before the check-in eraser (15) under the same lock order; P4-04 listens to the three social events; P5-03 adds the BR-12.7 badges row to `VisibilityMatrixIT` and `PrivacyEnumerationIT`; P6-01 adds the suspend action; P6-02 re-checks the count-minus-list hint and the manual classification in `PrivacyEnumerationIT`. Account deletions run one at a time (acceptable at the expected volume; revisit with many instances).

## D-068 — Explore, search and city page conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P4-08
- Status: ACTIVE
- Context: P4-08 built Explore, unified search and the city page against D-064; several behaviors could reasonably differ.
- Decision: (1) Explore never prompts for location: it only reads the permission on open; without access it loads the sections without a position and shows an inline "See what is near you" card whose button opens the system dialog; with access it waits for the fix (up to the existing 15 s timeout) and falls back to the position-less sections with a `LocationNotice` after a failed fix. (2) "See all" for a section is a new route `/explore/[kind]` (slugs `nearby`, `popular`, `badge-places`); the nearby list shows the same opt-in card instead of querying without a position. (3) Unified search runs three independent queries (people, places, cities) after a debounce, each group with its own empty and error state; `searchPlaces` is sent without `near` (search reads no position, so place rows carry no distance). A "Keep typing" state appears only when all three groups answer `VALIDATION_FAILED`; one such group shows an inline line. Groups reveal 5 rows at a time and fetch the next server page when the loaded rows run out (UI values in `search-settings.ts`). (4) Recent searches are kept per user id in AsyncStorage (bounded to 8, Turkish-fold-aware de-duplication, removable, clearable), saved on keyboard submit and when a result is opened. (5) The city page shows the three place groups as chips with counts (a segmented control does not fit "Historic and tourist (1)" on narrow screens), selects the first group with places, pages each group, and says "No badge for this city yet" while `City.badge` is null. (6) The copy of the popular section does not name the time window of the server (no rule value in text). (7) Visited cities in the regions sheet of the visit map open the city page.
- Alternatives: A full-screen permission prompt on Explore (blocks discovery); one combined search query (one slow group would stall all); a segmented control for the city groups.
- Consequences: P4-05 implements `searchUsers`, `searchCities`, `exploreSections`, `exploreSection` and `city` against these documents; Phase 5 fills the city badge.

## D-069 — Feed, likes and comments implementation; control characters in free text
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev, checked by review) · Task: P4-03
- Status: ACTIVE
- Context: BR-13 and BR-14 leave several details open (own check-ins in the feed, what happens to likes and comments of a deleted check-in or under a block, delete rights, the duplicate window), the eraser order had to fit the D-066 lock order, and the review found that control characters in free text surfaced as `INTERNAL_ERROR`.
- Decision: (1) The home feed holds the viewer's own check-ins plus those of approved followees (BR-13.1), newest first with a keyset on `(created_at, id)` filtered in SQL by `contentVisibleSql`; pages are exact and stable while items arrive or disappear; a check-in whose transaction commits after a newer one was served appears on refresh, not on later pages. (2) BR-6.7: likes and comments of a deleted check-in stay as inert rows; every read and write looks the check-in up first (`CheckInDirectory.findVisible` / `lockVisible`) and treats a deleted one as unknown; the rows go with the liker's or author's account or with the check-in row. (3) BR-12.9: a block deletes no likes or comments; they are hidden in both directions through `foundSql`, new ones are impossible (`NOT_FOUND`), lifting the block restores them, and counters keep counting them (D-064). (4) Comments are soft-deleted (`deleted_at`): a repeat delete succeeds, the rate limit still counts them, the row stays for reports until the author's account is erased. Delete rights: the comment's author or the check-in's owner; a viewer who sees the live comment otherwise gets `FORBIDDEN`, a comment whose author is hidden from the viewer is `NOT_FOUND`. (5) `Duplicate`: the same trimmed text by the same author on the same check-in while an earlier live comment is strictly younger than 30 s (exactly 30.000 s is allowed; deleted comments do not count, so delete-and-repost is bounded only by the per-minute limit); the rate limit counts deleted comments in a sliding 60 s window; length counts code points after trimming. The 30 s and 60 s windows are technical constants; `comment.maxLength` and `comment.maxPerMinute` come from `RuntimeSettings`. (6) Likers and comment authors are filtered with `foundSql`, so a private account that liked is listed with its basic profile. (7) Locking: `lockVisible` takes the viewer's account `FOR NO KEY UPDATE`, the owner's `FOR KEY SHARE` and the check-in `FOR UPDATE` before deciding visibility (no cycle: `KEY SHARE` conflicts only with an account deletion's `FOR UPDATE`). The feed eraser runs at order 26, after the social eraser (25), because running before the check-in eraser (15) would invert the stats-before-check-in order; the check-in eraser's cascade removes likes and comments on the user's own check-ins. (8) Events `CheckInLiked`, `CheckInUnliked` and `CommentAdded` are published in the transaction only on a real change and never for the owner's own action; the BR-14.2 re-like rule is the notification listener's job. (9) One GraphQL instrumentation (`ControlCharactersInstrumentation`) checks every string argument of every root field, inside input objects and lists, before any resolver: U+0000, the other C0 controls except tab, line feed and carriage return, and DEL are `VALIDATION_FAILED` with rule `Characters` on the field. The REST media upload carries no free text and is not covered.
- Alternatives: Hard-deleting likes and comments on check-in deletion or block (destroys rows that unblocking or moderation may need); per-field control-character checks (copies that a new field would miss); a feed without the viewer's own check-ins.
- Consequences: P4-04 builds notifications on the three events, implements the re-like rule and omits notifications of deleted check-ins. Every future text input is covered by the instrumentation automatically. Page-size logic exists in three places (`FeedPaging`, `CheckInQueries`, `SocialService`); a shared helper can replace them later.

## D-070 — Mobile notification center and push conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P4-09
- Status: ACTIVE
- Context: P4-09 built the notification center, the bell count and push registration against D-064; where to ask for push permission and how taps, sign-out and token rotation behave could reasonably differ.
- Decision: (1) Push permission is asked only from an invitation card at the top of the notification center: it explains first, only its button shows the system dialog; denied offers "Try again", blocked offers "Open settings"; "Not now" is remembered per account (`gezgin.pushOptIn.dismissed.<userId>`). Never at cold start or sign-in. (2) Registration never asks: it runs on sign-in and start, on foreground, on token rotation (the new token is registered and the old removed) and after a grant, and only when permission is already granted; failures are swallowed and retried at the next trigger. Without an EAS project id there is no token and push is silently off. (3) Sign-out order: unregister the token (best effort, bounded to 4 s, while the access token is still valid), then logout, then clear tokens, cache and session; account deletion does not unregister (the server erases its data). (4) Push taps fetch `notification(id)` with `network-only` and open it like a list tap; a gone, hidden or unreachable notification opens the center instead; the cold-start tap is read once after the router exists, cleared, and dropped when nobody is signed in. (5) Targets: `FOLLOW_REQUEST` opens `/follow-requests` (where it can be answered); other `USER` targets open the actor's profile; `CHECKIN_COMMENTED` opens the check-in (no scroll to the comment yet); Phase 5 targets use the existing badge, challenges and leaderboard routes. Unknown types or targets show a neutral row and do not navigate. (6) The bell shows the server's `unreadNotificationCount` (never a list length); marking updates it from the mutation's answer; "Mark all read" updates every cached notification and writes 0; foreground pushes show a silent banner and refresh only the active count and list queries. (7) Push sits behind a mockable `PushService` port (`src/lib/push/`) with one Expo adapter; the global Jest mock has no permission, no token and no launch tap.
- Alternatives: Asking after the first social action (an interruption at a moment the user did something else); asking at sign-in; opening the requester's profile for a follow request.
- Consequences: Real push needs H-003 (EAS project id), H-004 (Firebase for Android) and H-005 (APNs), and a development or release build (not Expo Go). The unused `screens.notifications` placeholder copy can go in P6-03; scrolling to a comment waits for check-in detail support.

## D-071 — Notifications and push implementation
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P4-04
- Status: ACTIVE
- Context: P4-04 turned the social events into notifications and push (BR-15, BR-14.2, BR-16.9). Token storage, how hidden notifications are handled, the re-like memory and how delivery stays out of the business transaction could reasonably have been done differently.
- Decision: (1) Push tokens live in their own `push_token` table keyed by the token (`user_id`, `platform`, `session_family_id`), not in `user_session.push_token` (one column cannot hold several devices, move between accounts or survive rotation; the old column stays unused). Identity publishes `SessionsRevoked` on every revocation (logout, refresh reuse, reset, password change), and the notification module deletes that family's tokens in the same transaction (BR-16.9); rotation keeps the token. (2) Hidden notifications are filtered at read time by one shared SQL predicate — actor blocked either way or suspended, check-in deleted, comment deleted — so the list, `notification(id)`, mark-read and the unread count always agree and unblocking restores rows; `markAllNotificationsRead` marks hidden rows too. (3) BR-14.2: a like creates `CHECKIN_LIKED`; an unlike removes it while unread; the memory `checkin_like_notice(checkin_id, liker_id, notified_at)` is claimed atomically with `INSERT … ON CONFLICT DO UPDATE … WHERE notified_at <= cutoff`, window `gezgin.notification.like-renotify-hours` (24). Read literally, like → unlike → like within 24 h leaves the owner without a notification. (4) Listeners create notifications inside a raw `SAVEPOINT` and roll back to it on any failure, so a notification problem never fails or rolls back the follow, like or comment (the JPA transaction manager supports no nested transactions; `NotificationDirectory.create` is deliberately not `@Transactional`). (5) Push runs after commit on a `PushExecutor` (virtual threads by default, `gezgin.push.async`) — a same-thread send needed a second connection while the caller's was held and deadlocked the pool; the `PushSender` port has a logging adapter (default) and an Expo adapter (`GEZGIN_PUSH_SENDER=expo`, optional `GEZGIN_PUSH_EXPO_ACCESS_TOKEN`), batches of 100, `DeviceNotRegistered` removes the token; receipts are not polled. Preferences control push only (BR-15.5); push text is in the recipient's account language, uses the actor's first name, never quotes comment or caption text, and is not sent when the actor is invisible to the recipient. (6) Anti-flood: `NEW_FOLLOWER`, `FOLLOW_REQUEST` and `FOLLOW_REQUEST_ACCEPTED` are not created again while the recipient has an unread one from the same actor. (7) `registerPushToken` is limited to 30 calls per user and hour (`gezgin.notification.register-per-hour`); `unregisterPushToken` removes only the caller's own token. (8) `NotificationDirectory` is the public entry Phase 5 uses for `BADGE_EARNED`, `CHALLENGE_COMPLETED` and `MONTHLY_CHAMPION`; `badge_id` and `challenge_id` have no foreign key yet. (9) The eraser (order 30) removes notifications as recipient or actor, tokens and the like memory.
- Alternatives: Deleting hidden notifications (an unblock could not restore them); nested transactions (not supported by the transaction manager); pushing inside the transaction (a push failure would roll back the business operation, BR-15.6); polling Expo receipts now.
- Consequences: P5-03 to P5-05 create their notifications through `NotificationDirectory`, add the foreign keys and fill the `Notification.badge` / `challenge` resolvers. P6-05 adds the receipts poll and documents the push switch (`docs/ops/PUSH.md` exists). The live Expo service has never been called (no project in the run).

## D-072 — Mobile blocking, reporting and privacy controls conventions
- Date: 2026-11-29 · By: coordinator (proposed by mobile-dev) · Task: P4-10
- Status: ACTIVE
- Context: P4-10 built block, unblock, the blocked users screen, reports for four target kinds and the privacy copy against D-064 and D-066; the cache cleanup after a block and the shape of the dialogs could reasonably differ.
- Decision: (1) Report and Block stay modal routes (`/report`, `/block/[userId]`, deep-linkable, from D-067) rather than small dialogs; the block confirmation is a full modal screen that states the effects and offers "Report instead" (the target must be visible to be reported). (2) The block cache cleanup is generic: one pass over the root query removes the user from every connection that references them, deletes fields keyed by their id and evicts their check-ins, comments, notifications and user entry, then re-reads the follow-request and unread counters — future lists are covered without code changes (one `cache.extract()` scan per block, acceptable for a rare action). (3) After a block the app closes the modal and goes back once more, falling back to Home when nothing is behind. (4) The report note limit of 500 is a UX constant taken from the schema documentation (the server stays the authority; there is no query for it); `alreadyReported: true` is shown as a success ("You already reported this"). (5) A flag icon beside each comment that is not the viewer's (`author.viewerRelationship !== 'SELF'`) reports it; the photo viewer reports the photo on screen and only when `viewerCanEdit` is false. (6) Unblock asks for confirmation; a `NOT_FOUND` answer removes the row with a neutral toast and reveals nothing. (7) The privacy screen gains one line explaining BR-12.6 (pending requests are accepted when going public); its confirmation already explained the effects (D-053). (8) A pre-existing bug was fixed: the check-in detail's Report action sent `CHECK_IN` instead of the schema enum `CHECKIN`; `routes.report` is now typed with the schema's `ReportTargetType`.
- Alternatives: Per-list cleanup code (every future list would need its own); an in-profile dialog for blocking (no deep link, less room for the effects); folding comment report into a menu.
- Consequences: The real `reportContent` answers are exercised once P4-05 lands; the P4-GATE smoke covers block and report against the real backend.

## D-073 — Search, explore, city page and reports implementation; two new BR-2 settings
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P4-05
- Status: ACTIVE
- Context: P4-05 implemented the last Phase 4 operations (BR-19, BR-20.1, BR-20.2). Ranking, how popularity is computed, the city model, report visibility and two operational limits that BR-2 lacked had to be decided.
- Decision: (1) Folding runs in SQL at query time: a `gezgin_fold` function (tested equal to `TextFolding.fold` on 39 samples) over first name, last name, username and the full name; no maintained search column; `LIKE` scans as in D-057. (2) User search ranks prefix matches before contains matches, then `lower(username)` in the `C` collation, then id, with a generic `RankCursor` (malformed → `VALIDATION_FAILED`, rule `Cursor`); blocked either way, suspended and unverified users are excluded through `foundSql`; private users appear with basic identity. (3) Rate limits: `searchUsers` uses `gezgin.social.searches-per-user-per-minute` (60); city search, explore "see all" and nearby use the existing places search budget; the `exploreSections` preview is not limited; invalid requests are not counted. (4) Popular is computed, not maintained: one grouped subquery over scoring-eligible, non-deleted check-ins of non-suspended accounts in the last 30 days (`created_at >=` now − 30 days) with the partial index `ix_checkin_popular`; hidden (private or blocking) check-ins count, as one global aggregate identical for every viewer, so ordering and cursors are viewer-independent and no identity is revealed; `place.checkin_count_30d` stays unused (how to move to a maintained column is written in DATA_MODEL §10). (5) Badge places use an SQL twin of the landmark-zone rule (`ExploreRepository.GRANTS_BADGE`, tested against `LandmarkZones` on a grid); with a position nearest first, without one by recent check-ins then name; `distanceMeters` is filled for every section when a position is given and never reorders popular. Provider freshness (`places.cacheRefreshDays`) applies to every explore and city list and count. (6) Cities: the 81 provinces always exist; other cities group by country and `lower(btrim(admin_area))`, keyed `CC:<first spelling in C collation>`, exactly as `VisitedCity.key`; `city(code)` accepts any spelling and returns the canonical key; unknown or malformed codes are `NOT_FOUND`, a blank code `VALIDATION_FAILED`. Groups: `LANDMARKS` = grants a badge; `HISTORIC_TOURIST` = not a landmark and historic site, museum, ancient city, monument, place of worship or tourist area; `OTHER` = the rest; counts add up to the city's places. (7) Reports: `report.subject_user_id` (owner of the reported content) is added to the DATA_MODEL §7 sketch so reports about a user's content go with the account and serve P6-01; `target_id` has no foreign key; visibility is decided only through `VisibilityPolicy`, `CheckInDirectory` (including the new `findVisibleByPhoto`) and `FeedDirectory`; a private user can be reported; own content is `VALIDATION_FAILED` (`OwnContent`); one open report per reporter and target (`uq_report_open` plus `ON CONFLICT DO NOTHING`), a repeat answers `alreadyReported: true` before the rate limit and is not counted; reports are serialized per reporter by the reporter's account row (`FOR NO KEY UPDATE`, step 3 of the D-066 lock order). (8) Account deletion: the moderation eraser (order 40) deletes reports filed by the user and reports about the user; reports about soft-deleted content stay until the owner's account goes. (9) Two runtime settings are added to BR-2 (BUSINESS_RULES.md edited in this commit): `explore.previewSize` (10, clamped in code to 1 to 10) and `report.maxPerHour` (10, a sliding hour counted from the `report` rows; `retryAfterSeconds` until the oldest counted report leaves the window). `SettingsRegistryTest` keeps requiring the registry to equal the BR-2 table.
- Alternatives: A maintained `checkin_count_30d` (needs a decaying counter); counting only check-ins visible to the viewer (viewer-dependent order, uncacheable, leaks through differences); trigram indexes (a PostgreSQL extension); keeping the two limits outside BR-2 with an exception list in the test (weakens the doc-to-code check).
- Consequences: P5-03 keeps `GRANTS_BADGE` and `LandmarkZones` in agreement (the grid test covers it) and fills `City.badge`; P6-01 lists reports through `ix_report_status_created` and must set `status`, `resolved_by` and `resolved_at` together (`ck_report_resolution`), and its config editing lists both new keys; P6-02 re-checks the global popular aggregate; the `LIKE` scans and the computed popularity are revisited when data grows.

## D-074 — Gamification contract
- Date: 2026-11-29 · By: coordinator (proposed by backend-dev) · Task: P5-01
- Status: ACTIVE
- Context: P5-01 fixes the Phase 5 contract (schema files `badge`, `challenge`, `leaderboard`, `statistics`, `points`; additive growth of `gamification.graphqls`) for five backend and five mobile tasks.
- Decision: (1) `badgeCollection(userId)` returns the whole page in one call: the 50 `UserBadge` rows (badge, `isEarned`, `earnedAt`, `month`, progress — always present: 0 of target when locked, target of target when earned) in catalog order, `earnedCount` and `totalCount`, the hometown `Province`, and the monthly winner badges outside the collection. (2) A monthly winner badge is one definition earned once per month; `UserBadge.month` tells the months apart and `badge(id, userId?, month?)` selects one. (3) Artwork key = the badge code lowercased with `_` replaced by `-` (`lm-topkapi`, `city-istanbul`, `ach-first-step`, `monthly-champion`); hometown keys stay `hometown-NN`; no image URL exists anywhere (D-011). (4) `User.earnedBadgesCount` and `BadgeCollection.earnedCount` count collection badges only (not monthly or hometown badges). (5) Hidden content (BR-12.7): `badgeCollection` returns empty lists with `isContentHidden: true` while `earnedCount` and the hometown stay visible; `badge` returns catalog data without state or progress; `userStatistics` is nullable and null when hidden; blocked, suspended or unknown users are `NOT_FOUND`. (6) `challenges(section)` is the viewer's own (no `userId`); `ACTIVE`, `COMPLETED` and `PAST` are connections; `remainingSeconds` is computed by the server. (7) `leaderboard(audience, period)` returns a connection with `audience`, `period`, `month`, edges, `pageInfo` and a non-null `viewer { isRanked rank points specialBadge }` in every response; `LeaderboardEntry.user` is a `User`; ranks are dense over the rows the viewer can see, so a block leaves no gap (the point P5-05 may refine with a recorded decision); no user-facing archive query (PRD §22 shows none; the admin archive is P6-01). (8) `pointHistory(first, after)` is the viewer's own ledger, newest first, with amount, reason, reversed reason, month, place name, badge and challenge title, plus `totalPoints` and `monthlyPoints`. (9) `UserStatistics` carries every BR-21.1 figure plus the most visited place and city, the longest streak, the category distribution and `provinces { visited total visitedCodes }`. (10) The check-in result is unchanged: the grown summaries (description, unit, progress) are enough for the celebration. No mutation and no error code were added.
- Alternatives: Paged badge collections (the set is bounded at 50); a separate monthly-badge definition per month; global ranks with gaps for blocked users; a user-facing leaderboard archive.
- Consequences: P5-03 seeds artwork keys in this format and makes `earnedBadgesCount` count collection badges only; P5-05 confirms or refines dense ranks over visible rows; each Phase 5 backend task removes its roots from the `NOT_IMPLEMENTED` cases of `GamificationContractIT` and `PrivacyEnumerationIT` and classifies them; P5-03 adds the badge rows to `VisibilityMatrixIT`; the mobile tasks write their documents against this schema and re-run codegen.
