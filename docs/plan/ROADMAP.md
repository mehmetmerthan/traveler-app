# Roadmap

> **Status: BASELINE.** The ordered list of work. Task definitions here are stable; progress
> is tracked only in `STATE.md`. The Coordinator may add tasks (WORKFLOW §16) but never
> deletes or loosens them without a DECISIONS entry.
>
> **How to read an entry.** *Owner* is who does the work. *Review: required* means an
> independent `reviewer` pass before the task can be `DONE`. *Depends on* lists tasks that
> must be `DONE` first. *Parallel with* is an optional optimization (WORKFLOW §10).
> *References* are the documents the brief must point to. Every task also has to meet the
> Definition of Done in `docs/architecture/TESTING.md` §2.

Phases follow the owner's delivery outline (PRD §32): foundation → profile and check-in →
social → gamification, with a design-system phase in front and hardening and handoff at the end.

---

## Phase 0 — Bootstrap

### P0-01 — Repository bootstrap
- **Owner:** coordinator · **Review:** none · **Depends on:** —
- **References:** CONSTRAINTS C-17, C-20 to C-23; WORKFLOW §6
- **Deliver:** Check the toolchain (`git`, `node`, `npm`, `java`, `docker`, `docker compose`) and
  record versions in the progress log. Check that the `expo` plugin skills and the
  `frontend-design` skill are available; if not, add a HUMAN_TODO item and continue. Run
  `git init` with branch `main`. Add `.gitignore` (Java/Gradle, Node/Expo, env files, OS and
  editor files, build output), `.gitattributes` (LF line endings for text, CRLF only for
  `*.bat`/`*.cmd`), `.editorconfig`. Create `backend/`, `mobile/`, `infra/` placeholders.
  Make the initial commit containing the documentation package.
- **Accept when:**
  - `git log` shows the initial commit and `git status --porcelain` is empty.
  - `bash scripts/status.sh` runs and prints the summary.
  - Tool versions are logged; any missing or too-old tool is in HUMAN_TODO and the tasks it blocks are marked `BLOCKED`.

### P0-02 — Stack confirmation and version pinning
- **Owner:** coordinator · **Review:** none · **Depends on:** P0-01
- **References:** ARCHITECTURE §2–§4, §9; CONSTRAINTS C-1 to C-8; DECISIONS D-001 to D-018
- **Deliver:** For every row of ARCHITECTURE §2, confirm the current stable version from
  official sources (not memory), check mutual compatibility (Expo SDK ↔ React Native ↔ Node;
  Spring Boot ↔ Java ↔ Gradle; PostgreSQL image), settle every open choice (GraphQL client,
  state and form libraries, list component, rate limiting, image library, geo approach,
  confetti approach), and write the result into ARCHITECTURE §2 and §9. One DECISIONS entry
  per choice that differs from the baseline or was left open.
- **Accept when:**
  - No "TBD" remains in ARCHITECTURE §2.
  - Each pinned version cites where it was confirmed (in the DECISIONS entry or §9).
  - No AWS dependency is chosen. Every external service still has a local adapter plan (C-16).

### P0-03 — Local infrastructure
- **Owner:** backend-dev · **Review:** none · **Depends on:** P0-02
- **References:** ARCHITECTURE §2.3, §7; CONSTRAINTS C-3, C-16, C-22
- **Deliver:** `infra/docker-compose.yml` with PostgreSQL (and PostGIS if adopted) and a
  development mail catcher: named volumes, health checks, non-default host ports.
  `infra/.env.example`; git-ignored real env file with local defaults. `scripts/dev-up.sh`
  and `scripts/dev-down.sh`. `docs/ops/LOCAL_DEV.md` describing ports, credentials for local
  use, how to reset the database.
- **Accept when:**
  - `bash scripts/dev-up.sh` ends with all services healthy (`docker compose ps` shown).
  - A query runs against the database from inside the container.
  - `bash scripts/dev-down.sh` stops the stack. No real secret is committed.

### P0-04 — Backend skeleton
- **Owner:** backend-dev · **Review:** none · **Depends on:** P0-03
- **References:** ARCHITECTURE §3, §5, §6; API_CONTRACT §1–§5; TESTING §1.1, §6
- **Deliver:** Spring Boot project in `backend/` with the Gradle wrapper; base package and the
  module skeleton of ARCHITECTURE §3.2 (packages only, no empty classes for show); GraphQL
  endpoint with `ping` and `appInfo`; `DateTime` scalar; central error mapping to the codes
  in API_CONTRACT §5; Flyway baseline migration; typed configuration with the app timezone;
  `Clock` bean; security filter chain that is stateless and leaves only the public operations
  open (token validation may be a stub until P2-02); integration-test base class with
  Testcontainers; health endpoint; profiles `dev` and `test`.
- **Accept when:**
  - `./gradlew check` passes, including an integration test that boots the application on a
    fresh database and calls `ping` over HTTP.
  - The application starts against the Compose database with the `dev` profile and the health endpoint answers (then it is stopped).
  - An unknown error surfaces as `INTERNAL_ERROR` without internal details (tested).

### P0-05 — Mobile skeleton
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P0-04
- **References:** ARCHITECTURE §2.2, §4; API_CONTRACT §1, §9; TESTING §1.2, §4; DECISIONS D-008
- **Deliver:** Expo application in `mobile/` on the pinned SDK: TypeScript strict; Expo Router
  with the folder layout of ARCHITECTURE §4.1; development-build configuration; app config
  with name, slug, scheme and identifiers from D-008; environment handling for the API URL
  and map keys (placeholders); ESLint and Prettier; Jest with React Native Testing Library;
  GraphQL client and code generation reading the backend schema path; i18n scaffolding with
  `tr` default and `en`; npm scripts `typecheck`, `lint`, `test`, `codegen`, `codegen:check`,
  `i18n:check`, `doctor`, `bundle:check`, `verify` (runs all in the order of TESTING §1.2).
- **Accept when:**
  - `npm run verify` passes in `mobile/`.
  - A sample screen calls `ping` through generated typed code and has a passing test with a mocked client.
  - `bundle:check` produces bundles for Android and iOS without a device.
  - The app config contains no secret; map keys are read from environment placeholders.

### P0-06 — Verification scripts and command reference
- **Owner:** coordinator · **Review:** none · **Depends on:** P0-05
- **References:** TESTING §1, §7; WORKFLOW §5
- **Deliver:** `scripts/verify-backend.sh`, `scripts/verify-mobile.sh`, `scripts/verify-all.sh`
  with the output contract of TESTING §1.3. Fill the "Commands" section of `CLAUDE.md` and
  TESTING §7. Update `docs/ops/LOCAL_DEV.md`.
- **Accept when:**
  - `bash scripts/verify-all.sh` ends with `VERIFY-ALL: PASS`.
  - Breaking a test on purpose makes it end with `VERIFY-ALL: FAIL` and a non-zero exit code (then the change is reverted by hand, not with destructive git commands).

### P0-GATE — Phase 0 gate
- **Owner:** coordinator · **Review:** none · **Depends on:** P0-01 to P0-06
- **References:** WORKFLOW §11
- **Deliver:** The phase-gate procedure.
- **Accept when:** WORKFLOW §11 steps are complete and committed.

---

## Phase 1 — Design system and app shell

### P1-01 — Design direction and theme tokens
- **Owner:** mobile-dev · **Review:** required · **Depends on:** P0-GATE
- **References:** DESIGN_SYSTEM §1–§8; PRD §2, OVR-1; CONSTRAINTS C-7, C-9
- **Deliver:** Using the `frontend-design` and Expo design skills: write DESIGN_SYSTEM §3–§8
  in full; implement typed theme tokens, a theme provider and `useTheme` in
  `mobile/src/ui/theme`; load the chosen fonts; add an automated guard (lint rule or test)
  that fails on raw color, font-size or spacing literals outside the theme folder.
- **Accept when:**
  - DESIGN_SYSTEM §3–§8 contain no placeholder text; the chosen direction and its reason are proposed as a decision.
  - A contrast table shows every text/background pair meeting WCAG AA.
  - The guard has a test proving it catches a violation. `npm run verify` passes.
  - Reviewer confirms coherence, accessibility and that tokens in the document match tokens in code.

### P1-02 — Core component library
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P1-01
- **References:** DESIGN_SYSTEM §9 (Primitives, Inputs, Display, Feedback)
- **Deliver:** The primitives, inputs, display and feedback components of DESIGN_SYSTEM §9,
  each with variants, states and accessibility props, documented in §9, with component
  tests. A development-only gallery route that renders every component in every state.
- **Accept when:**
  - Every listed component exists, is exported from one index, and has tests for its variants and states.
  - No component uses raw style values. `npm run verify` passes.

### P1-03 — Navigation shell and route map
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P1-02
- **References:** PRD §3; DESIGN_SYSTEM §10
- **Deliver:** Route groups for signed-out and signed-in areas; the five tabs with the
  prominent central check-in action; Home header with the notification entry point; a route
  for every screen in DESIGN_SYSTEM §10 (placeholder screens built from real components and
  the standard states, not blank views); typed routes; deep-link scheme; an auth gate that
  redirects by session state (session source may be a stub until P2-03).
- **Accept when:**
  - DESIGN_SYSTEM §10 lists the route path of every screen.
  - Tests cover the tab layout, the auth gate in both states and navigation to at least one pushed screen.
  - `npm run verify` passes.

### P1-04 — Application infrastructure
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P1-03
- **References:** ARCHITECTURE §4.2, §6; API_CONTRACT §3, §5, §6; PRD §5, QLT-4 to QLT-8; BR-17.1, BR-23
- **Deliver:** API layer: attach token, refresh once on `UNAUTHENTICATED`, sign out on refresh
  failure, normalized errors with a localized message for every code in API_CONTRACT §5.
  Secure token storage. Offline banner and retry affordances. Global error boundary.
  Permission helper for location, camera, photos and notifications with rationale and denied
  states. Image helper: pick or capture, up to five, resize and compress, convert to JPEG.
  Celebration overlay with confetti honoring reduce-motion. Toasts. Locale-aware date,
  distance and number formatting.
- **Accept when:**
  - Tests cover: token attach, single refresh and replay, sign-out on failed refresh, error-code mapping including the unknown-code fallback, image count and size constraints, formatting in both languages.
  - Every native capability sits behind a small module with a mockable interface (TESTING §5).
  - `npm run verify` passes.

### P1-GATE — Phase 1 gate
- **Owner:** coordinator · **Review:** none · **Depends on:** P1-01 to P1-04
- **References:** WORKFLOW §11
- **Deliver:** The phase-gate procedure.
- **Accept when:** WORKFLOW §11 steps are complete and committed.

---

## Phase 2 — Identity and profile

### P2-01 — Contract: identity
- **Owner:** backend-dev · **Review:** none · **Depends on:** P1-GATE
- **References:** API_CONTRACT §2–§6, §9, §10 "Identity"; PRD §4; BR-16
- **Deliver:** Schema for the identity operations with descriptions, inputs, payloads and the
  error codes each can raise; stub resolvers returning `NOT_IMPLEMENTED`; API_CONTRACT §10 updated.
- **Accept when:** API_CONTRACT §9 step 4 holds (schema valid, backend boots with every operation mapped, mobile code generation succeeds). Both gates pass.

### P2-02 — Backend: identity
- **Owner:** backend-dev · **Review:** required · **Depends on:** P2-01 · **Parallel with:** P2-03
- **References:** PRD §4, TECH-2 to TECH-4; BR-16, BR-2 (auth keys); ARCHITECTURE §6; DATA_MODEL §1, §9; TESTING §3 "Identity"
- **Deliver:** Accounts, atomic profile and stats creation, password hashing, email
  verification and password reset codes through the `MailSender` port (dev mail catcher and
  in-memory test adapter), sign-in by email or username, access tokens, rotating refresh
  tokens with reuse detection, sign-out, password change, account deletion, roles, admin
  bootstrap from configuration, brute-force protection, real token validation in the security chain.
- **Accept when:**
  - Every scenario of TESTING §3 "Identity" is an automated test and passes.
  - No response or log contains a password, token or code (checked by a test or by review).
  - The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P2-03 — Mobile: authentication flows
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P2-01
- **References:** PRD §4, §5 (PERM-1); DESIGN_SYSTEM §10 "Signed out"; BR-16.1 to BR-16.10
- **Deliver:** Intro, sign in, register (with client-side validation mirroring BR-16),
  verify email with resend and cooldown display, forgot and reset password, persistent
  session with silent refresh, sign out, and the auth gate wired to the real session.
- **Accept when:**
  - Screen tests cover success and each relevant error code for every flow.
  - Session survives an app restart in tests (token storage mocked); sign-out clears it.
  - `npm run verify` passes. Device-only checks are listed as DEVICE_QA_ITEMS.

### P2-04 — Contract: profile, media and settings
- **Owner:** backend-dev · **Review:** none · **Depends on:** P2-02
- **References:** API_CONTRACT §7, §8, §10 "Profile and settings"; PRD §12, §19, §25; BR-8, BR-17
- **Deliver:** Schema for user and profile types (including viewer-relative and privacy
  fields, even though follow logic arrives in Phase 4), profile updates, privacy flag,
  hometown, social links, language, provinces, notification preferences, feedback and static
  pages; REST media upload definition; stubs; API_CONTRACT §10 updated.
- **Accept when:** API_CONTRACT §9 step 4 holds. Both gates pass.

### P2-05 — Backend: profile, media and settings
- **Owner:** backend-dev · **Review:** required · **Depends on:** P2-04 · **Parallel with:** P2-06
- **References:** PRD §12, §19, §25; BR-8, BR-16.2, BR-17, BR-20.5; SEED_CATALOG §4, §6; DATA_MODEL §1–§3
- **Deliver:** Profile read and update with username uniqueness; privacy flag storage;
  province seed and hometown; social links; language; notification preference storage;
  feedback; static pages with placeholder legal text in both languages; media upload endpoint
  with validation, re-encoding, metadata stripping, thumbnails, `MediaStorage` port with the
  local adapter, and the cleanup job; avatar and cover attachment.
- **Accept when:**
  - Tests cover: username change conflicts, hometown set/replace/clear, all 81 provinces seeded, media type spoofing rejected, oversize rejected, EXIF location removed, orphan cleanup with a controlled clock.
  - Media URLs are unguessable and the access decision of ARCHITECTURE §6 is recorded.
  - The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P2-06 — Mobile: profile, edit profile and settings
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P2-04, P2-03
- **References:** PRD §12, §19, §25; DESIGN_SYSTEM §10 "Profile", "Settings"
- **Deliver:** Own profile header and the two tabs (sections that depend on later phases show
  designed empty states, not blanks); edit profile with avatar and cover upload; hometown
  picker; social links; settings home and every settings screen (account info, change
  password, privacy toggle, notification preferences, language switch that takes effect
  immediately, help, feedback, privacy policy, terms, sign out, delete account with
  confirmation and password).
- **Accept when:**
  - Every settings entry of SET-1 leads to a working screen. Language switch re-renders in the other language (tested).
  - Screen tests cover loading, error and success for profile and edit profile; delete-account requires confirmation.
  - `npm run verify` passes.

### P2-GATE — Phase 2 gate and first API smoke
- **Owner:** coordinator · **Review:** none · **Depends on:** P2-01 to P2-06
- **References:** WORKFLOW §11; TESTING §1.4
- **Deliver:** The phase-gate procedure, plus `scripts/api-smoke.sh` (delegate its
  implementation to backend-dev) covering register → verify → sign in → refresh → update
  profile → upload avatar → sign out.
- **Accept when:** `bash scripts/api-smoke.sh` ends with `API-SMOKE: PASS`; WORKFLOW §11 steps are complete and committed.

---

## Phase 3 — Places, check-ins and the personal map

### P3-01 — Contract: places and check-ins
- **Owner:** backend-dev · **Review:** none · **Depends on:** P2-GATE
- **References:** API_CONTRACT §4, §6, §7, §10 "Places and check-ins"; PRD §7, §11, §16; BR-3, BR-5, BR-6, BR-18
- **Deliver:** Schema for categories, places, nearby and text search, place detail,
  check-in creation with its result payload (gamification fields present but allowed to be
  empty until Phase 5), update, delete, check-in queries, visited places and regions; stubs;
  API_CONTRACT §10 updated.
- **Accept when:** API_CONTRACT §9 step 4 holds. Both gates pass.

### P3-02 — Backend: places
- **Owner:** backend-dev · **Review:** none · **Depends on:** P3-01 · **Parallel with:** P3-04
- **References:** PRD §7.1–7.3, §11; BR-18, BR-2 (places keys); SEED_CATALOG §1, §3.1; ARCHITECTURE §3.4, §7
- **Deliver:** Category and landmark place seeds, with each landmark position verified
  against an authoritative source first (corrections to SEED_CATALOG §3.1 are proposed as a
  decision); place storage with region fields;
  `PlaceProvider` port with the database-backed adapter and the Google Places adapter
  (selected by configuration; type mapping; upsert and refresh; de-duplication); nearby
  search ordered by distance with text filter; text search; place detail with the viewer's
  visit info; distance helper with tests against known distances.
- **Accept when:**
  - With no API key the app serves nearby and search results from seeded and stored places.
  - The Google adapter is unit-tested against representative response shapes taken from current provider documentation, including error and empty cases; the storage-terms finding (BR-18.3) is proposed as a decision.
  - Duplicate provider references cannot be stored (tested). The backend gate passes.

### P3-03 — Backend: check-in lifecycle
- **Owner:** backend-dev · **Review:** required · **Depends on:** P3-02 · **Parallel with:** P3-05
- **References:** PRD §7.4–7.6, §26; BR-3, BR-5 (steps 1–3), BR-6, BR-22; TESTING §3 "Check-in"
- **Deliver:** Check-in creation with the full validation pipeline, idempotency, photo
  attachment, visit and stats updates, `CheckInCreated` and `CheckInDeleted` events for later
  gamification, update of caption and photos, soft delete with its effects, check-in queries
  by id, user and place.
- **Accept when:**
  - Every scenario of TESTING §3 "Check-in" is an automated test and passes.
  - All BR-2 check-in values are read from configuration, none hard-coded (review).
  - The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P3-04 — Mobile: check-in flow
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P3-01
- **References:** PRD §5, §7; DESIGN_SYSTEM §10 "Check-in"; API_CONTRACT §6
- **Deliver:** Central check-in action → location permission handling → nearby list with
  category, distance and address, name search → compose (caption with counter, up to five
  photos from camera or gallery with preview, replace and remove) → submit with a stable
  `clientRequestId` and safe retry → result screen showing what the server returned
  (points and achievements appear when Phase 5 fills them). Clear states for permission
  denied, location unavailable, too far, inaccurate location, rate limited, offline.
- **Accept when:**
  - Tests cover each state above and the retry-with-same-id behavior.
  - No rule value (radius, limits, points) exists in the client.
  - `npm run verify` passes.

### P3-05 — Mobile: place detail
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P3-01
- **References:** PRD §11; DESIGN_SYSTEM §10 "Places"
- **Deliver:** Place detail with photo, name, category, address, city and country, map
  preview, visited state and visit count, obtainable badges area (filled in Phase 5),
  visible check-ins list with pagination, and the check-in action.
- **Accept when:** Screen tests cover loading, error, never-visited and visited states and pagination. `npm run verify` passes.

### P3-06 — Mobile: check-in history, detail and editing
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P3-04
- **References:** PRD §7.6, §12.2, FEED-2, FEED-5, FEED-6; DESIGN_SYSTEM §9 "Domain"
- **Deliver:** `CheckInCard`, photo carousel and zoomable photo viewer; profile "Check-ins"
  tab as a paginated journal; check-in detail screen; edit caption and photos; delete with
  confirmation; controls shown only when the server says the viewer can edit or delete.
- **Accept when:** Tests cover card rendering variants (no photo, one, many), edit, delete confirmation and permission-based controls. `npm run verify` passes.

### P3-07 — Backend: visited places and regions
- **Owner:** backend-dev · **Review:** none · **Depends on:** P3-03 · **Parallel with:** P3-06
- **References:** PRD §16; BR-1.6; API_CONTRACT §10
- **Deliver:** Queries returning one entry per visited place (coordinates, name, category,
  visit count, first and last visit) and visited cities and countries, for a given user,
  efficient for thousands of check-ins.
- **Accept when:** Tests cover multiple visits collapsing to one entry, deleted check-ins excluded, and correct city and country sets. The backend gate passes.

### P3-08 — Mobile: personal visit map
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P3-06, P3-01
- **References:** PRD §16; DESIGN_SYSTEM §9 "MapMarker"; ARCHITECTURE §2.2 (maps)
- **Deliver:** Map screen and profile map preview: markers for visited places, clustering
  computed in JavaScript, marker sheet with place info and the list of visits, visited
  cities and countries summary, zoom controls, empty state for no visits. The map component
  is wrapped so it can be mocked.
- **Accept when:** Clustering logic has unit tests (zoom levels, single point, dense area). Screen tests cover empty and populated states with the map mocked. `npm run verify` passes. Map rendering is listed in DEVICE_QA_ITEMS.

### P3-GATE — Phase 3 gate
- **Owner:** coordinator · **Review:** none · **Depends on:** P3-01 to P3-08
- **References:** WORKFLOW §11; TESTING §1.4
- **Deliver:** The phase-gate procedure; extend the API smoke with place search, check-in at a seeded landmark, idempotent replay, edit, delete and visited places.
- **Accept when:** `API-SMOKE: PASS`; WORKFLOW §11 steps are complete and committed.

---

## Phase 4 — Social

### P4-01 — Contract: social, feed, discovery, notifications and moderation
- **Owner:** backend-dev · **Review:** none · **Depends on:** P3-GATE
- **References:** API_CONTRACT §4, §7, §10 "Social"; PRD §6, §8–§10, §13–§15, §23, §27; BR-12 to BR-15, BR-19, BR-20
- **Deliver:** Schema for follow and requests, blocking, feed, likes, comments, user/place/city
  search, explore sections, city page, notifications, push token registration and reports;
  stubs; API_CONTRACT §10 updated.
- **Accept when:** API_CONTRACT §9 step 4 holds. Both gates pass.

### P4-02 — Backend: follow, privacy and blocking
- **Owner:** backend-dev · **Review:** required · **Depends on:** P4-01 · **Parallel with:** P4-06
- **References:** PRD §13–§15, §27; BR-12, BR-13.2; ARCHITECTURE §6; TESTING §3 "Privacy and social"
- **Deliver:** Follow, unfollow, remove follower, requests (create, accept, reject, cancel),
  privacy switching effects, blocking and unblocking, lists with pagination, counters, and
  the single visibility policy component. Retrofit **every existing** query that exposes
  user content (profile, check-ins, place check-ins, visited places, media) to use the policy.
- **Accept when:**
  - The full BR-12.7 matrix is one parameterized test suite and passes.
  - A test enumerates every schema field that returns user content and proves a non-follower of a private account and a blocked user cannot obtain it (PRV-5).
  - The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P4-03 — Backend: feed, likes and comments
- **Owner:** backend-dev · **Review:** required · **Depends on:** P4-02 · **Parallel with:** P4-07
- **References:** PRD §6, §8, §9; BR-13, BR-14; TESTING §3 "Privacy and social"
- **Deliver:** Home feed with cursor pagination; like and unlike with counts; likers list;
  comments with validation, spam control, deletion rights and counts; all gated by the
  visibility policy; events for notifications.
- **Accept when:** Tests cover feed composition and ordering, pagination stability while new items arrive, like idempotency, comment rules, and that hidden check-ins cannot be liked, commented or listed. The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P4-04 — Backend: notifications and push
- **Owner:** backend-dev · **Review:** none · **Depends on:** P4-03 · **Parallel with:** P4-08
- **References:** PRD §23, SET-2; BR-15; ARCHITECTURE §7
- **Deliver:** Notification creation for the social types (follow, request, accepted, liked,
  commented), list with pagination, unread count, mark one and all read, preferences applied
  to push, device token registration and removal, `PushSender` port with a logging adapter
  and an Expo push service adapter (unit-tested against documented request and response shapes).
- **Accept when:** Tests cover each trigger, no self-notifications, like/unlike behavior (BR-14.2), blocked-user hiding, preferences, and that a push failure never fails the business operation. The backend gate passes.

### P4-05 — Backend: search, explore, reports and feedback
- **Owner:** backend-dev · **Review:** none · **Depends on:** P4-02 · **Parallel with:** P4-09
- **References:** PRD §10, §27; BR-19, BR-20.1, BR-20.2
- **Deliver:** User search (accent- and case-insensitive, Turkish-aware), place and city
  search, explore sections (nearby, popular, badge places), city page data, popularity
  counter maintenance, report creation with de-duplication.
- **Accept when:** Tests cover Turkish character matching (for example i/İ/ı), exclusion of blocked and suspended users, pagination, popular ordering, duplicate reports. The backend gate passes.

### P4-06 — Mobile: home feed, likes and comments
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P4-01
- **References:** PRD §6, §8, §9; DESIGN_SYSTEM §10
- **Deliver:** Home feed with skeletons, pagination, pull to refresh, discover-people empty
  state, navigation to profile and place; optimistic like with rollback; likers list;
  comments on check-in detail with add, delete and validation.
- **Accept when:** Tests cover feed states, optimistic like success and rollback, comment validation and deletion rights. `npm run verify` passes.

### P4-07 — Mobile: user profiles and follow flows
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P4-01, P2-06
- **References:** PRD §13–§15; BR-12.7; API_CONTRACT §7
- **Deliver:** Other user's profile driven by viewer-relative fields: follow button states
  (Follow, Following, Request Sent), private-account notice with hidden content, followers
  and following lists, incoming follow requests with accept and reject, cancel own request.
- **Accept when:** Tests cover each relationship state and the private notice. The client never infers visibility on its own (review of code against API_CONTRACT §7). `npm run verify` passes.

### P4-08 — Mobile: explore and search
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P4-01, P3-05
- **References:** PRD §10; DESIGN_SYSTEM §10
- **Deliver:** Explore tab with nearby, popular and badge-place sections (working without
  location permission), unified search with Users, Places and Cities groups, debounced input,
  recent searches kept locally, city page.
- **Accept when:** Tests cover sections with and without location, each search group, empty results, pagination. `npm run verify` passes.

### P4-09 — Mobile: notification center and push registration
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P4-01
- **References:** PRD §23, SET-2; BR-15
- **Deliver:** Notification list with localized text per type, read state, unread badge on
  the Home header, mark all read, navigation to the right target per type, refresh on focus;
  push permission prompt at a sensible moment, token registration and removal on sign-out,
  tap handling for push; preference toggles wired to the server.
- **Accept when:** Tests cover rendering and navigation for all eight types (later ones with mocked data), unread badge, mark all read, token register and unregister calls with the native module mocked. `npm run verify` passes.

### P4-10 — Mobile: blocking, reporting and privacy controls
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P4-07
- **References:** PRD §15, §27; BR-12.9, BR-20.1
- **Deliver:** Block and unblock from profiles with confirmation; blocked users screen;
  report dialog for users, check-ins, comments and photos; privacy setting with an
  explanation of its effects; content from a just-blocked user disappears from cached lists.
- **Accept when:** Tests cover each report target, block confirmation, cache cleanup after block, blocked list. `npm run verify` passes.

### P4-GATE — Phase 4 gate
- **Owner:** coordinator · **Review:** none · **Depends on:** P4-01 to P4-10
- **References:** WORKFLOW §11; TESTING §1.4
- **Deliver:** The phase-gate procedure; extend the API smoke with two users: follow public, request and accept private, feed, like, comment, notifications, block, and a privacy probe that must fail.
- **Accept when:** `API-SMOKE: PASS`; WORKFLOW §11 steps are complete and committed.

---

## Phase 5 — Gamification

### P5-01 — Contract: gamification
- **Owner:** backend-dev · **Review:** none · **Depends on:** P4-GATE
- **References:** API_CONTRACT §10 "Gamification"; PRD §17–§22, §24; BR-4, BR-5, BR-7 to BR-11, BR-21
- **Deliver:** Schema for the check-in result extensions, badge collection and detail with
  progress and artwork keys, hometown, challenges by section with progress, leaderboard with
  viewer entry, statistics, point history; stubs; API_CONTRACT §10 updated.
- **Accept when:** API_CONTRACT §9 step 4 holds. Both gates pass.

### P5-02 — Backend: points engine
- **Owner:** backend-dev · **Review:** required · **Depends on:** P5-01 · **Parallel with:** P5-07
- **References:** PRD §17, §26; BR-4, BR-5, BR-6.3, BR-6.4, BR-22; SEED_CATALOG §2; TESTING §3 "Points"
- **Deliver:** Point rules seed and typed access; ledger with the idempotency key; totals
  and monthly totals with tie-break timestamps; awards inside the check-in transaction;
  reversals on deletion; points breakdown in the check-in result; point history query.
- **Accept when:** Every scenario of TESTING §3 "Points" passes, including a concurrency test for duplicate requests. The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P5-03 — Backend: badge engine and catalog
- **Owner:** backend-dev · **Review:** required · **Depends on:** P5-02 · **Parallel with:** P5-08
- **References:** PRD §18, §19; BR-7, BR-8, BR-4.5; SEED_CATALOG §3, §4; TESTING §3 "Badges"
- **Deliver:** Badge definitions as data with every rule type of BR-7.3; the 50-badge seed,
  with landmark zones using the positions verified in P3-02; evaluation after scoring events; earned
  badges with points and notification; collection and detail queries with progress; badges
  obtainable at a place; hometown in profile responses.
- **Accept when:** Every scenario of TESTING §3 "Badges" passes. A test asserts exactly 50 active collection badges with unique codes. The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P5-04 — Backend: challenge engine
- **Owner:** backend-dev · **Review:** required · **Depends on:** P5-03 · **Parallel with:** P5-09
- **References:** PRD §20; BR-9, BR-6.6, BR-4.6; SEED_CATALOG §5; TESTING §3 "Challenges"
- **Deliver:** Templates seed; monthly instance generation job with startup catch-up; every
  rule type of BR-9.3; progress updates inside the check-in transaction; completion with
  reward, optional badge and notification; expiry; listing by section; recompute on deletion.
- **Accept when:** Every scenario of TESTING §3 "Challenges" passes with a controlled clock. The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P5-05 — Backend: leaderboards and monthly close
- **Owner:** backend-dev · **Review:** required · **Depends on:** P5-03 · **Parallel with:** P5-10
- **References:** PRD §21, §22; BR-10, BR-11; TESTING §3 "Leaderboards and monthly close"
- **Deliver:** The four leaderboard views with pagination, viewer entry, tie-break and
  exclusions; monthly close job with archive, winner badges, notification, idempotency and
  catch-up; archive query for admins.
- **Accept when:** Every scenario of TESTING §3 "Leaderboards and monthly close" passes. Ranking queries are checked for index use on a generated data set of at least ten thousand users (documented in DATA_MODEL §10). The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P5-06 — Backend: statistics
- **Owner:** backend-dev · **Review:** none · **Depends on:** P5-04 · **Parallel with:** P5-11
- **References:** PRD §24; BR-21, BR-12.7
- **Deliver:** Statistics query with every figure of BR-21.1, privacy-gated.
- **Accept when:** Tests cover each figure, streak calculation across month boundaries, the 81-province progress, and privacy gating. The backend gate passes.

### P5-07 — Mobile: badge artwork system
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P5-01
- **References:** DESIGN_SYSTEM §11; SEED_CATALOG §3, §4; PRD ADM-9, HMT-3
- **Deliver:** `BadgeArt` rendering any badge from artwork key, group and tier; glyphs for all
  50 collection badges; hometown badge rendering for all 81 provinces; monthly winner
  styling; locked and in-progress states; fallback for unknown keys; DESIGN_SYSTEM §11 completed.
- **Accept when:** A test renders every seeded artwork key and all 81 province codes without falling back, and proves an unknown key falls back gracefully. `npm run verify` passes.

### P5-08 — Mobile: check-in result and celebration
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P5-07, P3-04
- **References:** PRD CHK-12, CHK-13, UX-3; BR-5 (result payload)
- **Deliver:** Result screen showing the points breakdown, "no points" explanation for
  non-eligible check-ins, newly earned badges and completed challenges with celebration and
  confetti (sequenced when several occur), updated challenge progress, and onward actions.
- **Accept when:** Tests cover: eligible with breakdown, non-eligible with each reason, one badge, several achievements in sequence, reduce-motion. `npm run verify` passes.

### P5-09 — Mobile: badges, hometown, statistics and profile overview
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P5-07
- **References:** PRD §12.1, §18.4, §19, §24; DESIGN_SYSTEM §10
- **Deliver:** Badge collection with earned and locked states and the "x / 50" progress;
  badge detail with condition, date, progress and related place; hometown badge on profile
  headers; statistics screen; profile Overview tab composed of badges, progress, hometown,
  map preview, key statistics and special achievements — for own and other profiles, honoring hidden content.
- **Accept when:** Tests cover collection states, detail for earned and unearned badges, overview for own, public and hidden profiles. `npm run verify` passes.

### P5-10 — Mobile: challenges
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P5-01
- **References:** PRD §20, NAV-4; BR-9.6
- **Deliver:** Challenges screen with Active, Completed and Past sections, cards with
  progress bars and remaining time, reward display, entry points from Home and Profile,
  celebration when a completion arrives outside the check-in flow.
- **Accept when:** Tests cover each section, progress rendering at 0, partial and complete, and empty sections. `npm run verify` passes.

### P5-11 — Mobile: leaderboard
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P5-01
- **References:** PRD §21, §22; BR-10
- **Deliver:** Leaderboard tab with audience and period filters, podium styling for the top
  three, rows with rank, avatar, username, points and special badge, pinned own-rank row,
  pagination, empty states (no friends, no points this month).
- **Accept when:** Tests cover the four filter combinations, own row when outside the page, unranked viewer, empty states. `npm run verify` passes.

### P5-GATE — Phase 5 gate
- **Owner:** coordinator · **Review:** none · **Depends on:** P5-01 to P5-11
- **References:** WORKFLOW §11; TESTING §1.4
- **Deliver:** The phase-gate procedure; extend the API smoke with points on check-in, a landmark badge, a city badge, challenge progress, leaderboard order, and deletion reversal.
- **Accept when:** `API-SMOKE: PASS`; WORKFLOW §11 steps are complete and committed.

---

## Phase 6 — Administration, hardening and handoff

### P6-01 — Backend: admin API
- **Owner:** backend-dev · **Review:** required · **Depends on:** P5-GATE · **Parallel with:** P6-03
- **References:** PRD §30; BR-20.3, BR-20.4, BR-2; API_CONTRACT §10 "Admin"
- **Deliver:** Contract and implementation of the admin operations (this task may change the
  schema for admin types only): users list and suspend, badges, challenge templates and
  instances, point rules, configuration, places, reports and content removal, monthly
  archive, usage statistics, feedback; audit log; `docs/ops/ADMIN_API.md` with example requests.
- **Accept when:** Tests prove every admin operation rejects non-admins, writes an audit row, and that a badge and a challenge created through the API become effective without redeploy (ADM-9). The backend gate passes; reviewer has no open `BLOCKER` or `MAJOR`.

### P6-02 — Security and privacy audit
- **Owner:** coordinator · **Review:** required · **Depends on:** P6-01
- **References:** ARCHITECTURE §6; PRD §15, §26, §27, TECH-4; BR-12, BR-3.11, BR-17, BR-22; TESTING §3 "Admin and hardening"
- **Deliver:** Delegate a whole-backend audit to `reviewer` (authorization on every
  operation, privacy leaks through any path including media and counts, rate limits, query
  depth and complexity limits, input validation, secrets in repository and logs, dependency
  risks, idempotency). Delegate fixes to `backend-dev`. Re-review the fixes.
- **Accept when:** No open `BLOCKER` or `MAJOR` finding; the hardening tests of TESTING §3 exist and pass; a secrets scan of the repository history finds nothing; remaining `MINOR` items are listed in the handoff.

### P6-03 — Mobile: completeness and consistency pass
- **Owner:** mobile-dev · **Review:** required · **Depends on:** P5-GATE
- **References:** PRD §31; DESIGN_SYSTEM (all); TESTING §4
- **Deliver:** Walk every screen of DESIGN_SYSTEM §10 against the PRD: every control does
  something real (QLT-1), every screen is reachable (QLT-2), loading, empty, error and
  offline states exist (QLT-4 to QLT-7), lists paginate (QLT-9), accessibility labels exist,
  both languages are complete and natural, layouts tolerate small and large screens and
  larger font scales, no leftover placeholder or development-only entry point in production paths.
- **Accept when:** A checklist with one line per screen is added to DESIGN_SYSTEM §10 with all items satisfied or converted into fixed issues. `npm run verify` passes; reviewer confirms consistency with the design system and has no open `BLOCKER` or `MAJOR`.

### P6-04 — End-to-end API journey and fixes
- **Owner:** coordinator · **Review:** none · **Depends on:** P6-02, P6-03
- **References:** TESTING §1.4; PRD (all)
- **Deliver:** Extend `scripts/api-smoke.sh` into a full multi-user journey touching every
  feature area including admin operations and a month rollover with the development clock
  control. Compare every GraphQL document used by the mobile app against the running backend
  (each must execute without schema or runtime error). Delegate fixes for anything found.
- **Accept when:** `API-SMOKE: PASS` on a freshly reset database; every mobile document executes successfully against the backend; `VERIFY-ALL: PASS`.

### P6-05 — Backend: packaging and operations guide
- **Owner:** backend-dev · **Review:** none · **Depends on:** P6-04 · **Parallel with:** P6-06
- **References:** ARCHITECTURE §7; HUMAN_TODO
- **Deliver:** Production `Dockerfile` and a production-like Compose example; production
  profile with all secrets from environment variables; `docs/ops/DEPLOYMENT.md` (environment
  variable reference, database migration behavior, backups note, how to enable each
  production adapter — Google Places, SMTP, push, cloud media storage — and how to verify each one).
- **Accept when:** The image builds locally and the container starts against the Compose database and answers the health endpoint. Every HUMAN_TODO credential item points to the exact variable and document section. The backend gate passes.

### P6-06 — Mobile: build configuration and device run guide
- **Owner:** mobile-dev · **Review:** none · **Depends on:** P6-04
- **References:** ARCHITECTURE §2.2; HUMAN_TODO; DESIGN_SYSTEM
- **Deliver:** Build profiles for development, preview and production (configuration only —
  no cloud build is started); permissions strings in both languages for iOS and Android;
  app icon and splash generated from the design system; `docs/ops/MOBILE_RUN.md`: how the
  owner runs a development build on an Android phone or emulator and on iOS, where to put
  Google Maps keys and push credentials, how to point the app at the backend on a local
  network, and known limitations.
- **Accept when:** The native project configuration can be generated without error for both platforms (prebuild check in a temporary directory, not committed). `npm run verify` passes. The guide is complete enough to follow without asking anyone.

### P6-07 — Final review and handoff
- **Owner:** coordinator · **Review:** required · **Depends on:** P6-05, P6-06
- **References:** PRD (all); HANDOFF template; WORKFLOW §11
- **Deliver:** Delegate to `reviewer` a requirement-by-requirement trace of the PRD: for
  each requirement id, where it is implemented and tested, or that it is missing. Fix or
  record every gap. Then write `docs/plan/HANDOFF.md` from its template: what was built,
  how to run it, the device QA checklist assembled from all DEVICE_QA_ITEMS, unverified
  areas, known issues, HUMAN_TODO summary, suggested next steps. Run the full gate and the
  API smoke one last time. Final commit.
- **Accept when:**
  - The trace table is in HANDOFF and every PRD requirement is `IMPLEMENTED`, `PARTIAL` (with reason) or `NOT DONE` (with reason) — none unaccounted for.
  - `VERIFY-ALL: PASS` and `API-SMOKE: PASS` are shown in the final turn.
  - `git status --porcelain` is empty and `bash scripts/status.sh` reports `REMAINING: 0`.
