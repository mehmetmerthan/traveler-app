# Progress Log

> **Status: APPEND-ONLY.** Only the Coordinator writes here. Add entries at the bottom; never
> edit earlier ones. Templates are in `docs/process/WORKFLOW.md` §7.2. Take timestamps from
> the shell (`date "+%Y-%m-%d %H:%M"`), never from memory.

---

## 2026-11-28 17:00 — PLANNING
- By: planning session (outside this repository), together with the project owner.
- Summary: Documentation package created — product requirements, business rules, seed
  catalog, constraints, architecture baseline, data model, API contract rules, design system
  brief, testing strategy, workflow, roadmap, state board, decisions D-001 to D-018, human
  to-do H-001 to H-013, agent definitions, settings, prompts and `scripts/status.sh`.
- State: no code exists yet; the folder is not a git repository yet. First task: P0-01.
- Notes for the first session: the owner installed Git for Windows, Node.js, a JDK, Docker
  Desktop and the Claude Code plugins `expo` and `frontend-design`. Verify all of this in
  P0-01 rather than assuming it.

## 2026-11-28 18:20 — SESSION START
- State: STATE: DONE 0/58 | SKIPPED 0 | BLOCKED 0 | IN_PROGRESS 0 | IN_REVIEW 0 | TODO 58
- In flight: none
- Notes: First Coordinator session. Folder is not a git repository yet; working tree contains only the documentation package (`CLAUDE.md`, `docs/`, `scripts/status.sh`, `.claude/`). Starting P0-01.

## 2026-11-28 18:22 — P0-01 — DONE
- Owner: coordinator · Fix rounds: 0 · Review: none
- Summary: Toolchain verified. `git init -b main`; added `.gitignore` (Java/Gradle, Node/Expo, env files and key material, OS and editor files, build output, generated native projects `mobile/android` and `mobile/ios`), `.gitattributes` (LF everywhere, CRLF for `*.bat`/`*.cmd`, binaries marked), `.editorconfig`; placeholder folders `backend/`, `mobile/`, `infra/` (each holds a `.gitkeep` that the scaffolding task may delete). Initial commit holds the documentation package.
- Tool versions: git 2.53.0.windows.1 · Node.js v24.14.0 · npm 11.9.0 · Java Temurin 25.0.5+8 LTS (javac 25.0.5, JAVA_HOME set) · Docker 29.9.2 (Docker Desktop, Linux engine, 16 CPUs, ~11 GiB) · Docker Compose v5.6.1 · GNU bash 5.2.37 · curl 8.18.0 · Python 3.10.3. Not installed: `jq` (scripts parse JSON with Node instead) and a global `gradle` (the Gradle wrapper is used).
- Skills: the `expo` plugin skills (expo-overview, expo-project-structure, expo-router, expo-design-system, expo-native-ui, expo-data-fetching, expo-animation, expo-dev-client and others) and `frontend-design` are available.
- Key paths: `.gitignore`, `.gitattributes`, `.editorconfig`
- Verification: `git log` shows the initial commit; `git status --porcelain` empty; `bash scripts/status.sh` prints the summary.
- Decisions: none · Human to-do: none
- Follow-ups: none

## 2026-11-28 18:36 — P0-02 — DONE
- Owner: coordinator · Fix rounds: 0 · Review: none
- Summary: Every row of ARCHITECTURE §2 confirmed against official sources and pinned. Backend: Java 25 (Temurin 25.0.5), Spring Boot 4.2.0 (Framework 7.1.0, Security 7.2.0, Spring for GraphQL 2.1.0, graphql-java 26.1, Hibernate 7.4.15, Jackson 3.1.8, Flyway 12.11.0, Testcontainers 2.0.5, JUnit 6.1.3 — all Boot-managed), Gradle 9.9.3, PostgreSQL 18.7, Mailpit v1.34.0. Mobile: Expo SDK 58 (`expo` 58.1.0, React Native 0.88.1, React 19.3.0, Node 24.14.0), TypeScript ~6.0.3, Apollo Client 4.3.8 with GraphQL Code Generator 8 and `graphql` 16.15.0, Zustand, React Hook Form with Zod, FlashList, react-native-maps 1.29.11, Reanimated 4.7.1, Jest 30 with jest-expo and RNTL 14, ESLint 9.39.5. Open choices settled: geo with plain coordinates and haversine, in-house rate limiter, Thumbnailator with TwelveMonkeys, JOSE access tokens with Argon2id passwords, in-house `DateTime` scalar, custom Reanimated confetti.
- Key paths: `docs/architecture/ARCHITECTURE.md` §2, §2.3, §3.4, §9
- Verification: no "TBD" left in ARCHITECTURE.md; every version cites its source in §9; no AWS dependency; ARCHITECTURE §7 keeps a local adapter for every external service.
- Decisions: D-019 to D-032 · Human to-do: none
- Follow-ups: P0-04 must confirm Testcontainers 2.0.5 works with Docker Engine 29.9.2 on this machine (TESTING §1.1 fallback otherwise). The PostgreSQL 18 image keeps data under `/var/lib/postgresql/18/docker` (volume mounted at `/var/lib/postgresql`), noted in ARCHITECTURE §2.3 for P0-03.

## 2026-11-28 18:42 — P0-03 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Docker Compose stack in `infra/` (project `gezgin`): PostgreSQL `postgres:18.7-trixie` with the named volume at `/var/lib/postgresql` and a `pg_isready` health check; Mailpit `axllent/mailpit:v1.34.0` in memory with a `readyz` health check; host ports on 127.0.0.1 only (55432, 51025, 58025). `infra/.env.example` holds local-only defaults; the real `infra/.env` is git-ignored and created by the scripts. `scripts/dev-up.sh` waits for health and prints `docker compose ps`; `scripts/dev-down.sh` stops, `--reset` also removes the volume. Guide in `docs/ops/LOCAL_DEV.md`.
- Key paths: `infra/docker-compose.yml`, `infra/.env.example`, `scripts/dev-up.sh`, `scripts/dev-down.sh`, `docs/ops/LOCAL_DEV.md`
- Verification (Coordinator run): dev-up ended with both services `(healthy)`; `psql` in the container returned `PostgreSQL 18.7 (Debian 18.7-1.pgdg13+5)`; Mailpit API `/api/v1/info` answered v1.34.0; dev-down removed everything (0 containers running); `git check-ignore` confirms `infra/.env` is ignored. The worker also verified that `--reset` yields an empty database on the next start.
- Decisions: D-033 · Human to-do: none
- Follow-ups: `infra/.gitkeep` remains (harmless; the worker's `rm` was blocked by its sandbox and the Coordinator did not delete it on the worker's behalf). CLAUDE.md "Start/Stop local services" rows filled.

## 2026-11-28 21:08 — SESSION START
- State: STATE: DONE 3/58 | SKIPPED 0 | BLOCKED 0 | IN_PROGRESS 1 | IN_REVIEW 0 | TODO 54
- In flight: P0-04
- Notes: Resumed after the P0-04 worker terminated early with an API error (no response from the API). Recovery per WORKFLOW §13: no containers or Java/Gradle processes were left running; the working tree holds a partial backend (Gradle 9.9.3 wrapper with checksum, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `GezginApplication.java`); `./gradlew check` succeeds with no tests yet. A continuation brief is delegated to backend-dev.

## 2026-11-28 21:31 — P0-04 — DONE
- Owner: backend-dev · Fix rounds: 0 (one continuation after the first worker was cut off by an API error) · Review: none
- Summary: Spring Boot 4.2.0 application in `backend/` (Gradle 9.9.3 wrapper with checksum, Java 25, daemon disabled). Module packages with `package-info.java`; real code in `com.gezgin.common` (config, error, graphql, security, settings, system, web). Schema `system.graphqls` with the in-house `DateTime` scalar, `ping`, `appInfo` (both public). Central error mapping to the API_CONTRACT §5 codes with correlation ids and `INTERNAL_ERROR` hiding internals; graphql-java rejections mapped to `VALIDATION_FAILED`. Stateless security: bearer filter with an HS256 verifier port, deny-by-default via `@PublicOperation`, anonymous continuation on bad tokens. Flyway `V1` creates `app_config`; `RuntimeSettings` serves all 21 BR-2 keys with defaults and DB overrides. `Clock` bean and a mutable test clock. Depth 15 and complexity 500 limits; introspection and GraphiQL only in `dev`. Testcontainers `postgres:18.7-trixie` base class; profiles `dev` (port 58080) and `test`; `scripts/backend-run.sh`.
- Key paths: `backend/build.gradle.kts`, `backend/src/main/java/com/gezgin/common/`, `backend/src/main/resources/{application*.yml,graphql/system.graphqls,db/migration/V1__baseline_app_config.sql}`, `backend/src/test/java/com/gezgin/support/IntegrationTestBase.java`, `scripts/backend-run.sh`
- Verification (Coordinator run): `./gradlew cleanTest check` → BUILD SUCCESSFUL, 79 tests, 0 failures, 0 errors, 0 skipped. Dev profile against the Compose database: health `UP`, `ping` → `pong`, `appInfo` returned version, languages and server time, unknown path → 401; backend stopped (port closed) and stack stopped afterwards. Testcontainers 2.0.5 works with Docker 29.9.2 without extra configuration. Worker claims checked and found wrong: no CRLF files exist, Spring for GraphQL resolves to 2.1.0 as pinned.
- Decisions: D-034, D-035, D-036 · Human to-do: H-013 updated (variable names)
- Follow-ups: noted in STATE rows P2-01, P2-02, P6-05. CLAUDE.md "Run backend locally" filled; backend gate command is set by P0-06.

## 2026-11-28 21:46 — P0-05 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Expo SDK 58 app in `mobile/` (`expo` ~58.1.0, React Native 0.88.1, React 19.3.0, TypeScript ~6.0.3 strict, Expo Router with routes in `mobile/app/`, `expo-dev-client`). App config per D-008 with map keys read from environment variables. Apollo Client 4 in `src/lib/apollo.ts`; GraphQL Code Generator client preset reads the backend schema files and writes the committed `src/graphql/`. i18n with i18next (tr default, en) and a key-parity check. ESLint 9 flat config with Prettier, Jest 30 with jest-expo and RNTL 14. Sample status screen runs the typed `ping` query with loading, error-with-retry and success states. npm scripts `typecheck`, `lint`, `test`, `codegen`, `codegen:check`, `i18n:check`, `doctor`, `bundle:check`, `verify`.
- Key paths: `mobile/package.json`, `mobile/app.config.ts`, `mobile/codegen.ts`, `mobile/scripts/`, `mobile/src/lib/`, `mobile/src/features/system/`, `mobile/src/locales/`, `mobile/README.md`
- Verification (Coordinator run): `npm ci` from the committed lockfile (1486 packages), then `npm run verify` exit 0 — typecheck and lint clean, 3 suites / 10 tests passed, codegen up to date, 8 keys in both locales, expo-doctor 20/20, Hermes bundles exported for Android and iOS. The worker also demonstrated that `codegen:check` and `i18n:check` fail on stale code and on a missing key.
- Decisions: D-037 · Human to-do: H-002 and H-010 updated (where they plug in)
- Device QA: launch a development build to the "Gezgin" status screen with no red screen; with the backend running, the screen shows "Server replied: pong" and the server version (on a phone set `EXPO_PUBLIC_API_URL` to the host's LAN address); Android cleartext HTTP to the dev backend works in the dev build; stop the backend → error state and "Try again", restart → retry recovers; device language Turkish / English / another (Turkish unless the device is English); readable at large font scale and in dark mode; icon, name "Gezgin" and splash on both platforms.
- Follow-ups: STATE rows P1-01 (migrate sample screen styles to tokens; pin expo-doctor), P1-04 (sample screen offline state), P6-06 (template icon and splash placeholders). CLAUDE.md "Regenerate mobile GraphQL code" filled.

## 2026-11-28 21:51 — P0-06 — DONE
- Owner: coordinator · Fix rounds: 0 · Review: none
- Summary: `scripts/verify-backend.sh` (Docker check, `./gradlew cleanTest check`, test summary from JUnit XML, last line `VERIFY-BACKEND: PASS|FAIL`), `scripts/verify-mobile.sh` (`npm ci` when needed, `npm run verify`, bundle cleanup, last line `VERIFY-MOBILE: PASS|FAIL`), `scripts/verify-all.sh` (both gates always, last line exactly `VERIFY-ALL: PASS|FAIL`, matching exit code). CLAUDE.md "Commands" gate rows, TESTING §7 and `docs/ops/LOCAL_DEV.md` ("Mobile app", "Verification") filled.
- Key paths: `scripts/verify-backend.sh`, `scripts/verify-mobile.sh`, `scripts/verify-all.sh`
- Verification: `bash scripts/verify-all.sh` → exit 0, last line `VERIFY-ALL: PASS` (backend 79 run / 0 failed; mobile 10 tests, codegen and i18n OK, expo-doctor 20/20, bundles) in 1m23s. Failure path: changed one expectation in `ErrorCodeTest` (30L → 31L) → `VERIFY-BACKEND: FAIL`, mobile still ran and passed, last line `VERIFY-ALL: FAIL`, exit code 1; the edit was reverted by hand and `git diff` on the file is empty.
- Decisions: D-038 · Human to-do: none
- Follow-ups: none

## 2026-11-28 21:53 — P0-GATE — DONE
- Owner: coordinator · Fix rounds: 0 · Review: none
- Phase 0 summary — what exists: git repository on `main` with the documentation package; stack confirmed and pinned (ARCHITECTURE §2, §9; D-019 to D-032); local Docker stack with PostgreSQL 18.7 and Mailpit (`dev-up.sh`/`dev-down.sh`); Spring Boot 4.2.0 backend skeleton on Java 25 with GraphQL `ping`/`appInfo`, error mapping, deny-by-default security, runtime settings for every BR-2 key, Testcontainers tests (79); Expo SDK 58 mobile skeleton with Apollo, codegen, i18n, lint, Jest (10 tests) and bundle checks; gate scripts with the PASS/FAIL contract; command reference in CLAUDE.md, TESTING §7 and `docs/ops/LOCAL_DEV.md`.
- Verification: `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 79 run / 0 failed; mobile 10 passed). No API smoke yet (P2-GATE).
- Living documents checked: ARCHITECTURE §2, §6, §9 (Phase 0 conventions added), §10 unchanged and accurate; DATA_MODEL §10 (V1); API_CONTRACT §3, §10, §11; TESTING §7; CLAUDE.md commands (only "API smoke" waits for P2-GATE). DESIGN_SYSTEM is untouched until P1-01.
- Deferred, each tracked on its task row: sample-screen style migration and `expo-doctor` pin (P1-01), sample-screen offline state (P1-04), `type Mutation` convention (P2-01), token issuance claims, account-state check and `app_config.updated_by` FK (P2-02), docs path needed by `SettingsRegistryTest` in image builds (P6-05), template icon and splash images (P6-06). The empty placeholders `backend/.gitkeep` and `infra/.gitkeep` are kept: harmless, not worth a delete. No MINOR review findings exist (no reviews were required in Phase 0).
- Risks for Phase 1: design quality cannot be checked on a device, so the reviewer pass in P1-01 and the contrast table carry the weight; the raw-style guard must not break the existing sample screen; one worker was cut off by an API error in P0-04 — keep briefs focused, ask for small command output, recover per WORKFLOW §13 when it happens; workers writing through PowerShell produced CRLF files once — check `git ls-files --eol` before committing.

## 2026-11-28 22:22 — P1-01 — DONE
- Owner: mobile-dev · Fix rounds: 2 · Review: APPROVE (0 BLOCKER, 0 MAJOR, 8 MINOR, 6 NOTE)
- Summary: Visual direction "Çini" (Çini blue `#0A5C7A`, pomegranate accent `#C23B4E`, canvas `#F2F6F6`, passport-stamp motif), light theme only. DESIGN_SYSTEM §3–§8 written in full. Typed tokens in `mobile/src/ui/theme/` (colors with 49 checked contrast pairs and a composited scrim pair, typography with Bricolage Grotesque and Figtree, spacing, radii, borders, elevation as `boxShadow`, motion, sizes, icons for all 16 categories), `ThemeProvider` and `useTheme`, font loading with a 4 s fallback. Local ESLint rule `gezgin/no-raw-style-values` with 76 RuleTester cases. Doc-parsing tests keep every token table equal to the code. Sample screen migrated to tokens; `doctor` pinned to `expo-doctor@1.21.9`.
- Review handling: MINOR-1 (missing contrast pairs), MINOR-2 (text over photos below AA → scrim 72 %), MINOR-3 (untested documented values), MINOR-4 (guard false negatives), MINOR-5 (no `boxShadow` below Android API 28 → documented, ring fallback), MINOR-7 (font timeout and tests), NOTE-2, NOTE-4, NOTE-5 fixed in round 1. A Coordinator probe found one more guard gap (`fontWeight: '700' as const`), fixed in round 2. MINOR-6 moved to P1-02 (shared Text applies the font-scale cap); NOTE-3 moved to P5-07 and P5-11 (rank colors need a ring); MINOR-8 and NOTE-1 done by the Coordinator (decisions, HANDOFF device QA list, ARCHITECTURE doctor cell). No second review: the fixes were targeted and the Coordinator re-checked the guard with stdin probes.
- Key paths: `docs/architecture/DESIGN_SYSTEM.md` §3–§8, `mobile/src/ui/theme/`, `mobile/eslint-rules/`, `mobile/app/_layout.tsx`
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (12 suites, 182 tests; codegen and i18n OK; expo-doctor 20/20; bundles). Guard probe: all review counterexamples and the TS-wrapped forms reported; `0` and `'transparent'` allowed.
- Decisions: D-039, D-040, D-041, D-042 · Human to-do: none
- Device QA: 14 items added to HANDOFF §4 "Collected during the run" (fonts, Turkish glyphs, tabular figures, sunlight contrast, shadows and the API 28 floor, check-in ring, photo scrim, dark-mode phones, font scaling, palette impression, category icons, splash color, font timeout, status screen).
- Follow-ups: STATE rows P1-02 (MINOR-6), P5-07 and P5-11 (NOTE-3).

## 2026-11-28 22:41 — P1-02 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: 41 shared components in `mobile/src/ui/components/` behind one index `mobile/src/ui/index.ts`: primitives (Text with the 1.6× font-scale cap, Icon, Touchable, Surface, Divider, Spacer, Screen), inputs (Button, IconButton, TextField, TextArea, SearchField, Switch, SegmentedControl, Chip, Checkbox, Radio), display (Avatar with Turkish-aware initials, CoverImage, Card, ListItem, StatTile, Tag, ProgressBar, CounterBadge, RankMedal, Tabs), feedback (Skeleton, SkeletonGroup, EmptyState, ErrorState, OfflineBanner, ToastProvider/`useToast`, Dialog, BottomSheet, ActionSheet, ThemedRefreshControl) and hooks (`useReduceMotion`, `useInsets`). `expo-image` installed. DESIGN_SYSTEM §9 specifies every component; development-only gallery at `/dev/gallery` (redirects to `/` when not `__DEV__`). Sample status screen now built from the library.
- Key paths: `mobile/src/ui/components/`, `mobile/src/ui/index.ts`, `mobile/src/features/dev/`, `mobile/app/dev/gallery.tsx`, DESIGN_SYSTEM §9
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (18 suites, 302 tests; codegen OK; i18n 32 keys each; expo-doctor 20/20; bundles). No style-guard disables outside generated code; every §9 component exported (`Toast` through `ToastProvider`/`useToast`); no placeholder in §9.
- Decisions: D-043 · Human to-do: none
- Device QA: 12 items added to HANDOFF §4 (gallery walkthrough, keyboard, press feedback, Dialog, sheets, Toast, Skeleton and reduce motion, large fonts, Switch, no-shadow Android, photos, sunlight).
- Follow-ups: STATE rows P1-04 (toast over `Modal`, connectivity for `OfflineBanner`, Reanimated) and P6-03 (sheet swipe-to-dismiss, gallery unreachable in production).

## 2026-11-28 22:58 — P1-03 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Route groups `(auth)` (Intro, Sign in, Register, Verify email, Forgot and Reset password) and `(app)` with `(tabs)` (Home, Explore, Check-in action, Leaderboard, Profile) and every pushed or modal screen of DESIGN_SYSTEM §10 — 6 signed-out and 43 signed-in paths, typed builders in `src/lib/routes.ts`, deep links through `gezgin://`. Custom `TabBar` with the dominant center action opening the `/new-check-in` modal flow; `ScreenHeader`; Home bell to the Notification center; Challenges reachable from Home and Profile; settings home reaches all 11 settings screens. Auth gate with `Stack.Protected` over a Zustand session store (`useSession()`, `SessionSource` stub for P2-03). Placeholder screens use real components with truthful empty states. The `ping` sample moved to the development-only `/dev/status`. DESIGN_SYSTEM §10.1 lists every route path and file.
- Key paths: `mobile/app/(auth)/`, `mobile/app/(app)/`, `mobile/src/features/*`, `mobile/src/lib/routes.ts`, `mobile/src/ui/components/tab-bar.tsx`, DESIGN_SYSTEM §10.1
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (22 suites, 405 tests; codegen OK; i18n 177 keys each; expo-doctor 20/20; bundles). No style-guard disables; the §10 task note is replaced by the route map.
- Decisions: D-044 · Human to-do: none
- Device QA: 10 items added to HANDOFF §4 (tab bar and center disc, icons, modal presentation, Android back, cold-start redirect, deep links, native header, Home header, Profile tabs, Explore search key).
- Follow-ups: STATE row P2-03 (replace the stub session source).

## 2026-11-28 23:27 — P1-04 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: `TokenStore` on `expo-secure-store` (memory variant for tests). Apollo 4 auth link with token attach, single-flight refresh through an injected refresher, one replay and sign-out on rejected refresh; `AppError` normalization with Turkish and English messages for every API_CONTRACT §5 code plus `NETWORK_ERROR` and `UNKNOWN`; an authenticated `fetch` helper for the REST media upload. `Connectivity` on NetInfo with the global offline banner, `useOnReconnect` refetching and `ApiErrorState`. Root error boundary. Permission helpers (location, camera, photos, notifications) with `PermissionPrompt`. Image service: pick or capture up to a caller-given count, resize and re-encode to JPEG, optional byte limit. Reanimated 4.7.1 installed; custom confetti and a queued `Celebration` overlay that honors reduce motion. Toasts visible above every Modal overlay. Locale-aware formatting of dates, relative times, distances, numbers and plurals in both languages.
- Key paths: `mobile/src/lib/{api,connectivity,format,media,permissions,storage}/`, `mobile/src/features/auth/api-runtime.ts`, `mobile/src/features/system/`, `mobile/src/ui/components/{celebration,confetti,permission-prompt,toast}.tsx`, DESIGN_SYSTEM §7.4b, §9.5, §9.6a
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (35 suites, 515 tests; codegen OK; i18n 254 keys each; expo-doctor 20/20; bundles with Reanimated). No business numbers in app code (photo count and byte limit are parameters). One justified `react-hooks/exhaustive-deps` disable in `celebration.tsx` (one-shot choreography). `mobile/package.json` was written with CRLF by a tool and normalized to LF.
- Decisions: D-045 · Human to-do: none
- Device QA: 8 items added to HANDOFF §4 (permissions, picker and image quality, secure store, offline banner layout, toast above overlays, celebration, error boundary, Turkish dates on Hermes).
- Follow-ups: STATE rows P2-03 (real refresher and session restore) and P6-06 (bilingual native permission texts).

## 2026-11-28 23:29 — P1-GATE — DONE
- Owner: coordinator · Fix rounds: 0 · Review: none
- Phase 1 summary — what exists: the "Çini" design system (DESIGN_SYSTEM §3–§10 complete; §11 waits for P5-07) with typed tokens, bundled fonts, WCAG-checked colors and a raw-style ESLint guard (P1-01); 43 shared components behind `@/ui` with a development gallery (P1-02); the navigation shell with every §10 screen routed, the custom tab bar and the auth gate over a Zustand session store (P1-03); the application infrastructure — secure tokens, Apollo auth link with refresh, localized errors, connectivity, error boundary, permissions, image service, Reanimated celebration, toasts above overlays, formatting (P1-04).
- Verification: `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 79 run / 0 failed; mobile 35 suites, 515 tests). No API smoke yet (P2-GATE).
- Review findings: P1-01's MINORs were fixed in its two fix rounds or moved (MINOR-6 done in P1-02; NOTE-3 on P5-07 and P5-11). The P1-02 issues (toast under overlays, connectivity, Reanimated) were resolved in P1-04. No open MINOR remains for Phase 1.
- Living documents checked: ARCHITECTURE §9 (Phase 1 conventions added) and §10 (no shadows below Android 9, no swipe on sheets, Hermes `Intl` limits, per-instance rate limiter added); DESIGN_SYSTEM §3–§10 complete; TESTING §7 (mobile test infrastructure facts); DATA_MODEL and API_CONTRACT unchanged in Phase 1; CLAUDE.md commands current.
- Deferred, tracked on rows: P2-01 (`type Mutation` convention), P2-02 (token claims, account-state check, `app_config.updated_by` FK), P2-03 (real session source, refresher and restore), P5-07 and P5-11 (rank-color rings), P6-03 (sheet swipe, gallery unreachable in production), P6-05 (docs path in image builds), P6-06 (icon and splash, bilingual permission texts).
- Risks for Phase 2: the identity contract is the first real contract and both sides build on it in parallel (P2-02 with P2-03) — keep it complete and stable; token refresh must match the mobile auth link's expectations (D-045); brute-force protection and code rules need careful clock-controlled tests; the first API smoke (P2-GATE) depends on Mailpit and a running backend on Windows.

## 2026-11-28 23:37 — P2-01 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Identity contract in `backend/src/main/resources/graphql/identity.graphqls` (declares `type Mutation`): `register`, `verifyEmail`, `resendVerificationCode`, `login`, `refreshSession`, `requestPasswordReset`, `resetPassword` (public) and `logout`, `changePassword`, `deleteAccount`, `me` (authenticated); types `Account`, `AuthPayload`, `CodeRequestPayload`, `SuccessPayload`, enums `Role`, `DevicePlatform`; validation limits and error codes in every description. Stub resolvers in `com.gezgin.identity.IdentityController` throw `NOT_IMPLEMENTED`; `IdentityContractIT` proves public reachability and authentication of the protected ones; `SchemaMappingTest` inventory updated (unmapped-field checks unchanged). API_CONTRACT §10 and §11 updated. Mobile codegen re-run (no diff: the app has no identity documents yet).
- Key paths: `backend/src/main/resources/graphql/identity.graphqls`, `backend/src/main/java/com/gezgin/identity/IdentityController.java`, `backend/src/test/java/com/gezgin/identity/IdentityContractIT.java`, API_CONTRACT §10–§11
- Verification (Coordinator run): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 94 run / 0 failed; mobile 515 tests). One file normalized from CRLF to LF before commit.
- Decisions: D-046 (identity contract), D-047 (immediate revocation through a `sid` claim; `logout` never touches foreign sessions) · Human to-do: none
- Follow-ups: STATE row P2-02 (typed inputs and validation, email-keyed limits, D-047).

## 2026-11-29 00:29 — P2-02 — DONE
- Owner: backend-dev · Fix rounds: 2 · Review: CHANGES_REQUIRED (1 MAJOR: email regex ReDoS; 8 MINOR) → focused re-review CHANGES_REQUIRED (1 MAJOR: fail-closed limiter cap as a DoS lever) → final check APPROVE (3 MINOR, 2 NOTE)
- Summary: Flyway `V2__identity.sql` (`user_account`, `user_profile`, `user_stats`, `verification_code`, `user_session`; FK `app_config.updated_by`). Typed, validated identity resolvers; atomic registration; Argon2id; HMAC-hashed six-digit codes with TTL, attempts and cooldown; `MailSender` port with SMTP (Mailpit in dev) and in-memory adapters, sent after commit; sign-in by email or username with a decoy hash; HS256 access tokens with `sub`, `sid`, `role`, `jti`; rotating hashed refresh tokens with family revocation on reuse; per-request account and session check (D-047); logout, password change, reset, deletion through `AccountDataEraser` beans; admin bootstrap; in-memory limiter with per-family caps, per-address-first counting, IPv6 /64 keys; root-field limit 10; 64 KiB `/graphql` body cap. `EMAIL_NOT_VERIFIED` carries `extensions.email` (D-048).
- Key paths: `backend/src/main/java/com/gezgin/identity/`, `backend/src/main/java/com/gezgin/common/{mail,ratelimit,security,web}/`, `backend/src/main/resources/db/migration/V2__identity.sql`, `backend/src/test/java/com/gezgin/identity/`
- Verification (Coordinator run): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS` (197 run, 0 failed, 0 errors, 0 skipped). The worker's dev-profile check registered, read the code from Mailpit, verified, signed in and called `me`. Committed separately from the parallel P2-03 (path-limited add); the committed mobile part is unchanged since P2-01, whose full gate passed.
- Decisions: D-048, D-049, D-050 · Human to-do: H-006 (SMTP variables) and H-013 (admin bootstrap variables) updated
- Follow-ups: deferred review MINORs and media erasers on STATE row P2-05; deployment notes on P6-05. Every later backend module that stores user data adds an `AccountDataEraser` (D-049).

## 2026-11-29 00:38 — P2-03 — DONE
- Owner: mobile-dev · Fix rounds: 1 · Review: none
- Summary: Identity GraphQL documents with generated types; Intro, Sign in (email or username), Register (React Hook Form + Zod mirroring BR-16 and the D-046 limits, server field errors mapped), Verify email (six-digit entry, resend countdown from the server's `resendCooldownSeconds` or `retryAfterSeconds`), Forgot password (neutral confirmation) and Reset password (signs in). Real session: tokens in the `TokenStore`, refresher through a client without the auth link, restore through `me` with silent refresh, an `unreachable` state that keeps the tokens on network failure, sign-out with best-effort `logout`, token wipe and Apollo cache reset. The `__DEV__` stub shortcut is gone. Shared `FormField` added to `@/ui`.
- Fix round: the Coordinator's gate caught a flaky loading-state test (a 10 ms `MockLink` delay raced under the load of the parallel backend build). The worker made every transient-state assertion deterministic with a held request released by the test, and also fixed a deterministic failure in two navigation tests caused by a relative `renderRouter` path resolved against a lower-case drive letter (now an absolute path from `__dirname`). Both rules are now in TESTING §7.
- Key paths: `mobile/src/features/auth/`, `mobile/src/ui/components/form-field.tsx`, `mobile/app/_layout.tsx`, `mobile/src/graphql/`
- Verification (Coordinator run, after both parallel tasks): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 197 run / 0 failed; mobile 41 suites, 603 tests). The worker ran the suite four times, including under both drive-letter casings and with one worker.
- Decisions: D-051 · Human to-do: none
- Device QA: 11 items added to HANDOFF §4 (end-to-end flow with the real backend, keyboard, password managers, one-time-code autofill, headers, Intro layout, countdown, cold start and the unreachable screen, sign-out, deep links, wording).
- Follow-ups: none.

## 2026-11-29 00:50 — P2-04 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Schema files `profile.graphqls` (`User` with viewer-relative and privacy fields, `Province`, `SocialLink`, `ViewerRelationship`, `user(id|username)`, `provinces`, five profile mutations returning `ProfilePayload { user, account }`), `settings.graphqls` (`NotificationType` with the eight BR-15.1 types, `notificationPreferences`, `updateNotificationPreference`, `staticPage` — public — and `sendFeedback`) and `media.graphqls` (`Photo`); `Account.profile` added to identity. REST media definition (`POST /api/media`, `GET /api/media/files/{key}`) with JSON error bodies; stubs everywhere (`NOT_IMPLEMENTED` / HTTP 501); only the two media paths opened in the security chain. API_CONTRACT §3, §7, §8, §10, §11 updated. Mobile codegen re-run (no diff).
- Key paths: `backend/src/main/resources/graphql/{profile,settings,media}.graphqls`, `backend/src/main/java/com/gezgin/{profile,notification,moderation,media}/`, `backend/src/test/java/com/gezgin/{profile,media}/`
- Verification (Coordinator run): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 231 run / 0 failed; mobile 603 tests). The identity schema change is additive only.
- Decisions: D-052 · Human to-do: none
- Follow-ups: STATE row P2-05 (typed stubs, cleanup helper, single visibility component, upload size limit).

## 2026-11-29 01:35 — P2-06 — DONE
- Owner: mobile-dev · Fix rounds: 1 · Review: none
- Summary: Own profile (header with cover, avatar, names, bio, hometown chip, counts and points; Overview and Check-ins tabs with designed empty panels for later phases), Edit profile (fields with `USERNAME_TAKEN` mapping, bio counter, avatar and cover upload through `POST /api/media` with every media error mapped, social links, unsaved-changes guard), Hometown picker with Turkish-aware search, and all SET-1 settings screens: account info, change password, privacy with confirmation, notification preferences (optimistic), language (immediate, persisted, `Accept-Language` on every request), blocked users (empty until P4-10), help, privacy policy and terms (static pages), feedback, sign out, delete account (confirmation and password). Shared data-state, single-flight and leave-guard helpers; media requests send the token only to the API host.
- Fix round: the worker had raised one celebration test's timeout to 30 s; on the Coordinator's request the cause was fixed instead (the order-only tests mock the confetti burst; the motion tests keep the real paths) and the default timeout restored.
- Key paths: `mobile/src/features/profile/`, `mobile/src/features/settings/`, `mobile/src/lib/{api/runtime-context.tsx,media/upload-media.ts,i18n/language-preference.ts,text/fold.ts}`
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (51 suites, 699 tests; codegen OK; i18n 424 keys each; expo-doctor 20/20; bundles). No inflated test timeouts remain. `mobile/package.json` normalized from CRLF to LF before commit. Committed separately from P2-05 (still in review); the backend schema is unchanged.
- Decisions: D-053 · Human to-do: none
- Device QA: 9 items added to HANDOFF §4 (photo upload end to end, profile header, edit profile keyboard and back handling, hometown search, language switch, optimistic switches offline, delete account, static pages, accessibility).
- Follow-ups: STATE row P6-03 (adopt the account language on first sign-in).

## 2026-11-29 01:56 — P2-05 — DONE
- Owner: backend-dev · Fix rounds: 1 · Review: CHANGES_REQUIRED (1 MAJOR: route filters matched the raw request URI, so percent-encoded paths skipped the media rate limits and size refusal and probably the `/graphql` size cap; 6 MINOR) → fixed and verified by regression tests for the reproduced vectors (no second review: targeted fixes, each pinned by a test)
- Summary: Flyway V3–V5 (`media_object`; `province` with the 81 SEED_CATALOG rows, profile FKs, `social_link`; `notification_preference`, `feedback`). `VisibilityPolicy` in `social` as the single decision point (Phase 2 rows; follow and block lookups stubbed for Phase 4). Profile read and the five mutations (username uniqueness with the database guard, explicit clearing, owner-only unattached media, immediate deletion of replaced media); provinces; notification preferences; feedback with limits; static pages as validated classpath files with marked placeholder texts in Turkish and English. Media: `POST /api/media` (magic-byte type check, 16M-pixel header check, 2 concurrent decodes, re-encode to JPEG without metadata, display version and thumbnail, `MediaStorage` local-disk adapter, 256-bit keys, rate limits) and `GET /api/media/files/{key}` (token plus per-request visibility). Hourly cleanup of unattached media older than 24 h. Account erasers for media, profile, notification and moderation data. Route protections now match the decoded routed path (`RequestPaths`). Deferred P2-02 MINORs done.
- Key paths: `backend/src/main/java/com/gezgin/{social,media,profile,notification,moderation}/`, `backend/src/main/java/com/gezgin/common/web/RequestPaths.java`, `backend/src/main/resources/db/migration/V3__..V5__`, `backend/src/main/resources/static-pages/`
- Verification (Coordinator run): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS` (366 run, 0 failed, 0 errors, 0 skipped). No raw-URI comparison left in `src/main`; encoded-path regression tests in `MediaUploadIT` and `RequestLimitsIT`. The worker's dev check uploaded an image, attached it as avatar and downloaded it with the token (200, `image/jpeg`, `nosniff`), 401 without it.
- Decisions: D-054 · Human to-do: H-009 updated (legal text files and format)
- Follow-ups: STATE rows P3-03 (wire check-in media, gate `MediaService.photos` behind the policy, check-in eraser), P4-02 (fill policy lookups, batch form, BR-12.6 auto-accept), P4-04 (push preference check ready), P6-05 (`GEZGIN_MEDIA_PUBLIC_BASE_URL`, port 58080 reservations, production media adapter). ARCHITECTURE §6 media bullet updated with the access decision.

## 2026-11-29 11:37 — SESSION START
- State: STATE: DONE 18/58 | SKIPPED 0 | BLOCKED 0 | IN_PROGRESS 1 | IN_REVIEW 0 | TODO 39
- In flight: P2-GATE
- Notes: Previous session was interrupted during P2-GATE. Uncommitted: ARCHITECTURE §9–10 Phase 2 conventions, HUMAN_TODO H-007 plug-in point, STATE marking; untracked `scripts/api-smoke.sh` and `scripts/smoke/` from the backend-dev worker. Recovering per WORKFLOW §13.

## 2026-11-29 11:47 — P2-GATE — DONE
- Owner: coordinator (API smoke by backend-dev) · Fix rounds: 1 (continuation after the interrupted session) · Review: none
- Phase 2 summary — what exists: the identity contract and backend: registration, six-digit email codes, sign-in by email or username, rotating refresh tokens with family revocation, a session and account re-check on every request, logout, password change and reset, deletion through erasers, admin bootstrap and abuse limits (P2-01, P2-02). The mobile sign-in flows and the real session (P2-03). The profile, settings and media contract (P2-04) and backend: profile, provinces and hometown, social links, language, notification preferences, feedback, static pages, `VisibilityPolicy`, checked media upload and token-gated download, orphan cleanup, erasers (P2-05). The mobile own profile, edit profile, hometown picker and every settings screen (P2-06). The first API smoke, `scripts/api-smoke.sh`, with the Phase 2 journey (P2-GATE).
- Smoke recovery: the interrupted worker's script failed its last step because it expected a session to stay valid after its old refresh token had been replayed. BR-16.8 revokes the whole family on replay, so the backend was right. The continuation now asserts that family revocation after the replay and checks sign-out against a third live session. The worker proved two consecutive passes, a `--reset` pass and the `SMOKE_SABOTAGE=1` fail path, with no container or port listener left afterwards.
- Verification (Coordinator run): `bash scripts/api-smoke.sh` → `API-SMOKE: PASS` (10 steps); `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 366 run / 0 failed; mobile 51 suites, 699 tests).
- Review findings: P2-02's deferred MINORs were done in P2-05; P2-05's review items were fixed or moved onto STATE rows P3-03, P4-02, P4-04 and P6-05. No open MINOR remains for Phase 2.
- Living documents checked: ARCHITECTURE §9 (Phase 2 conventions added) and §10 (limiter residual, unreachable files after a failed deletion, local-disk media until P6-05); DATA_MODEL §10 (V1–V5); API_CONTRACT §10–§11 (identity, profile, settings and media final); DESIGN_SYSTEM §10.2; TESTING §7 (Phase 2 determinism rules, API smoke row); `docs/ops/LOCAL_DEV.md` (API smoke section); CLAUDE.md commands (API smoke).
- Decisions: D-055 · Human to-do: H-007 plug-in point filled (`MediaStorage` port)
- Deferred, tracked on rows: P3-03 (check-in media attach, policy-gated `MediaService.photos`, check-in eraser), P4-02 (policy follow and block lookups, batch form, BR-12.6 auto-accept), P4-04 (push preference check), P5-07 and P5-11 (rank-color rings), P6-03 (sheet swipe, gallery unreachable in production, account language on first sign-in), P6-05 (deployment notes, production media adapter, port reservations), P6-06 (icon and splash, bilingual permission texts).
- Risks for Phase 3: the check-in pipeline (BR-3 order, idempotency, the single BR-5 transaction) is the core of the product and needs clock-controlled tests for every scenario; landmark coordinates must be verified against an authoritative source (P3-02); Google's terms on storing place data (BR-18.3) must be checked and recorded; check-in photos must go through `VisibilityPolicy` (D-054); the result payload must already carry the gamification fields Phase 5 fills; maps cannot be checked without a device.

## 2026-11-29 12:06 — P3-01 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Phase 3 contract in five new schema files: `common.graphqls` (`PageInfo`, `PositionInput`), `place.graphqls` (16-code `PlaceCategoryCode`, `PlaceCategory`, `Place` with viewer visit fields and `grantsBadge`, `PlacePhoto`, `nearbyPlaces`, `searchPlaces`, `place`), `checkin.graphqls` (`CheckIn` without any device position, `CheckInConnection`, `checkInRules`, `checkIn`, `userCheckIns` with an optional place filter, `placeCheckIns`, `createCheckIn` returning `CheckInResult` with replay flag, eligibility, points breakdown and gamification lists, `updateCheckIn`, `deleteCheckIn`), `visit.graphqls` (`visitedPlaces`, `visitedRegions`), `gamification.graphqls` (point reasons, breakdown, badge and challenge summaries). Stub controllers in `place`, `checkin`, `gamification` (`obtainableBadges` resolves to an empty list). Existing schema files untouched; no error code added. API_CONTRACT §10 final table and §11 "Places and check-ins decisions (P3-01)". Mobile codegen re-run: no diff, because no mobile document uses the new operations yet.
- Key paths: `backend/src/main/resources/graphql/{common,place,checkin,visit,gamification}.graphqls`, `backend/src/main/java/com/gezgin/{place,checkin,gamification}/`, `backend/src/test/java/com/gezgin/checkin/CheckInContractIT.java`, `SchemaMappingTest` (inventory, and a check that no output type exposes the device position)
- Verification (Coordinator run): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 402 run / 0 failed; mobile 51 suites, 699 tests).
- Decisions: D-056 · Human to-do: none
- Housekeeping: two hung processes from the interrupted session (a `python3 -` heredoc started at 02:05 by the earlier smoke worker, never executed) were found and ended; nothing else of this run was left running.
- Follow-ups: STATE rows P3-02 (store provider results on search, BR-18.3 terms), P3-03 (`checkin.edited_at`, empty gamification until Phase 5), P3-07 (lean visited list, place filter); each replaces its `NOT_IMPLEMENTED` cases in `CheckInContractIT`.

## 2026-11-29 12:40 — P3-02 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Flyway V6 (`place_category` with the 16 SEED_CATALOG rows and per-category radii, `place` with region, folded-name and search-text columns, the partial unique provider reference, a lat/lng index, `user_place_visit`) and V7 (25 `SEED` landmark places with zone radii). `PlaceProvider` port with the default database adapter and a Google Places (New) adapter chosen by configuration (upsert with sync time, refresh after `places.cacheRefreshDays`, 150 m same-name de-duplication, type mapping). Nearby search (bounding box plus haversine, Turkish-aware name filter), text search, place detail with the viewer's visit fields, `grantsBadge` from landmark zones, localized categories, a per-user search limit. `common.geo` distance helper with its SQL twin, `TextFolding`, `EffectiveRadius` and `PlaceDirectory` for P3-03.
- Landmark verification: every position checked against Wikidata and OpenStreetMap; Topkapı (177 m) and Safranbolu (977 m) corrected in SEED_CATALOG §3.1 by the Coordinator in this commit (D-057).
- Key paths: `backend/src/main/java/com/gezgin/place/`, `backend/src/main/java/com/gezgin/common/{geo,text}/`, `backend/src/main/resources/db/migration/V6__place.sql`, `V7__seed_landmark_places.sql`, `docs/ops/PLACES.md`
- Verification (Coordinator run): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS` (533 run, 0 failed, 0 errors, 0 skipped). The worker's dev-profile run returned Sultanahmet Camii and Ayasofya near Sultanahmet with province 34 and `grantsBadge` true, and stopped everything. Committed alone with a path-limited add while P3-04 runs: no schema file changed, so the committed mobile part is unchanged since P3-01's full gate.
- Decisions: D-057 · Human to-do: H-001 updated (environment variables, first live calls), H-014 added (confirm the storage reading)
- Follow-ups: STATE rows P3-03 (`PlaceDirectory`, write `user_place_visit`, make `PlaceSeedIT` strict now that the catalog is corrected) and P4-05 (`checkin_count_30d` is not maintained). ARCHITECTURE §10 lists the unverified live adapter, kept stale rows and `LIKE` scans.

## 2026-11-29 12:44 — P3-04 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: The check-in flow end to end: central action → foreground location permission (rationale, denied, blocked with settings, services off) → nearby list with name search → compose (caption with live counter, camera and library photos up to the server's limit with preview, replace and remove, immediate per-photo upload with retry) → submit with a per-session `clientRequestId`, a 30 s lost-request timeout and safe retry with the same id → result screen showing exactly what the server returned (eligibility reason, points lines, badge and challenge lists hidden while empty). Designed, localized states for too far, inaccurate, location required, place not found, rate limited with countdown, offline and validation. Mockable `LocationService` with an Expo adapter, `expo-crypto` UUIDs, a shared `Notice` component, `PlaceRow`, a `Query.place` cache redirect. Rule values come only from `checkInRules` and error details, enforced by a guard test.
- Key paths: `mobile/src/features/checkin/`, `mobile/src/features/places/`, `mobile/src/lib/location/`, `mobile/src/lib/{uuid,timeout,use-countdown,use-debounced-value}.ts`, `mobile/src/ui/components/notice.tsx`, DESIGN_SYSTEM §9.5, §9.6, §9.6a, §10.1, §10.3
- Verification (Coordinator run, full gate once after both parallel tasks): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 533 run / 0 failed; mobile 62 suites, 813 tests; codegen OK; i18n 522 keys each; expo-doctor 20/20). Double submission and a failed photo upload are covered by tests.
- Decisions: D-058 · Human to-do: none
- Device QA: 8 items added to HANDOFF §4 (permission flow, GPS and mocked location, camera and gallery, small screens and large fonts, keyboard, navigation after sharing, flaky network and replay, notice legibility).
- Follow-ups: STATE rows P3-06 ("View check-in" target), P5-08 (celebration on this result screen), P6-03 (discard confirmation on compose close).

## 2026-11-29 12:58 — P3-05 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Place detail (PLC-1, PLC-2) as one list: hero with photo and attribution or a designed fallback (Google places have no photo, D-057), name, category tag, address, city, province and country, a "Check in here" action into the existing flow, a visit card (never visited / visited n times with first and last visit), a static map preview, a badge area driven by `grantsBadge` and `obtainableBadges` (empty until Phase 5, stated honestly), and the viewer-visible check-ins with cursor pagination (end-of-list and "Show more", one request at a time, failed page with retry), pull-to-refresh and refetch on refocus. `react-native-maps` 1.29.11 added behind `MapSurface` (`src/features/map/`), keys only through the config plugin, iOS falls back to the system map without the Google SDK; `formatCountry` via `Intl.DisplayNames`.
- Key paths: `mobile/src/features/places/`, `mobile/src/features/map/`, `mobile/src/lib/apollo.ts` (`placeCheckIns` field policy), `mobile/app.config.ts`, `mobile/jest.setup.js`, DESIGN_SYSTEM §9.6, §10.4
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (67 suites, 848 tests; codegen OK; i18n 552 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P3-03 runs: the committed backend is unchanged since P3-04's full gate and no schema file changed.
- Decisions: D-059 · Human to-do: H-002 updated (config plugin, iOS fallback, rebuild)
- Device QA: 8 items added to HANDOFF §4 (map with and without keys, scroll over the preview, country names on Hermes, photo attribution, pagination and refresh, refetch after a check-in, screen readers, header and back gesture).
- Follow-ups: STATE rows P3-06 (`PlaceCheckInItem` → `CheckInCard`, field-policy pattern), P3-08 (reuse `MapSurface`; build `MapMarker` and the cluster marker), P5-07 (`BadgeArt` in the badge rows).

## 2026-11-29 13:22 — P3-03 — DONE
- Owner: backend-dev · Fix rounds: 1 · Review: APPROVE (0 BLOCKER, 0 MAJOR, 4 MINOR, 8 NOTE) → MINORs and NOTE-1 fixed in one round, each pinned by a test (no second review: targeted fixes)
- Summary: Flyway V8 (`checkin` with audit-only device columns, eligibility, `moderation_flag`, `awards` snapshot, `edited_at`, soft delete; `checkin_photo`; the DATA_MODEL §3 indexes plus cooldown, flagged and feed indexes). `createCheckIn` runs BR-3.1 to BR-3.10 in order (replay before every later check, effective radius from `PlaceDirectory`, Istanbul-day limits, cooldown, travel and mocked-location flags), attaches photos, writes `user_place_visit` and the `user_stats` counters in one transaction under one global lock order, and publishes `CheckInCreated` in the transaction with a `CheckInAwards` accumulator for Phase 5. Edit (caption, complete ordered photo set, `editedAt` on real change), idempotent soft delete with counter recount and `CheckInDeleted`, reads by id, user (optional place filter) and place with cursors and `VisibilityPolicy` shaping, `checkInRules`, and the check-in account eraser.
- Review fixes: one lock order `user_account` → `user_stats` → check-in → media for create, delete and edit (account-deletion race tests, sabotage-checked); the `placeCheckIns` 1000-row scan cap tested with a small cap and a continuation cursor; extreme cursor times rejected as `VALIDATION_FAILED`; a zero award line is a no-op; a dangling comment fixed. The reviewer's forward notes are on STATE rows P3-07, P4-02, P4-03, P4-05, P5-02, P5-03, P5-04 and P6-01.
- Key paths: `backend/src/main/java/com/gezgin/checkin/`, `backend/src/main/resources/db/migration/V8__checkin.sql`, `backend/src/test/java/com/gezgin/checkin/`, `backend/src/test/java/com/gezgin/identity/CheckInErasureIT.java`
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS` before review (642) and after the fix round (648 run, 0 failed, 0 errors, 0 skipped). The device position appears in no response of any operation (tested). Committed alone with a path-limited add while P3-06 runs: no schema file changed, so the committed mobile part is unchanged since P3-05's gate.
- Decisions: D-060 · Human to-do: none
- Follow-ups: STATE rows listed above; ARCHITECTURE §10 notes the scan bound and the travel check over deleted check-ins.

## 2026-11-29 13:37 — P3-06 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Shared `CheckInCard` (list and detail variants; no-photo, one-photo and many-photo layouts; "Edited" marker; Phase 4 footer slot) with `PhotoCarousel` and a route-based full-screen `PhotoViewer` (pinch, double tap, bounded pan, swipe between photos, swipe-down dismiss; pure zoom maths unit-tested). The profile Check-ins tab is a paginated journal (`userCheckIns`, append policy, "Show more", pull-to-refresh, refetch on focus, designed empty and error states), reusable for other users in P4-07. Check-in detail with server-driven Edit and Delete, a Report action for others' check-ins, and a designed "not available" state. Edit (caption, keep/remove/add/replace photos in order, limits from `checkInRules`, leave guard, every error mapped) and delete (confirmation, removal from every cached list, counters from the payload). The place screen now uses the card. `react-native-gesture-handler` declared at the SDK version with `GestureHandlerRootView`.
- Tests changed on purpose: the placeholder-based "likes" navigation test became a check that the detail offers no likes control yet (P4-06 restores a likers navigation test); the old journal placeholder tests became the journal tests; fixtures widened to the new fragment.
- Process incidents (no loss): the worker found two Jest processes started at 12:26 by the P3-04 worker and still running an hour later; they held a native-binding lock that broke `npm ci`, so the worker ended them and the next gate reinstalled `node_modules` cleanly. The worker also ran `git stash` / `git stash pop` once while the parallel P3-07 backend files were uncommitted; the pop was clean, the stash list is empty and the Coordinator's gates afterwards saw P3-07's complete work (656 backend tests). Future briefs forbid working-tree-wide git commands.
- Key paths: `mobile/src/features/checkin/` (card, carousel, viewer, detail, edit, journal parts, hooks), `mobile/src/features/profile/profile-screen.tsx`, `mobile/src/lib/{apollo,routes}.ts`, `mobile/app/_layout.tsx`, DESIGN_SYSTEM §9.6, §10.1, §10.2, §10.4, §10.5
- Verification (Coordinator run, full gate once after both parallel tasks): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 656 run / 0 failed; mobile 72 suites, 930 tests; codegen OK; i18n 601 keys each; expo-doctor 20/20). Committed separately from P3-07 with a path-limited add.
- Decisions: D-061 · Human to-do: none
- Device QA: 7 items added to HANDOFF §4 (viewer gestures, carousel, card layout, journal, detail, edit, place cards).
- Follow-ups: STATE rows P4-06 (social slot, likers test), P4-07 (journal reuse, `isContentHidden`), P4-10 (Report action).

## 2026-11-29 13:37 — P3-07 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: `visitedPlaces(userId)` (one lean entry per place with at least one non-deleted valid check-in: id, name, category, position, visit count, first and last visit) and `visitedRegions(userId)` (cities per BR-1.3 and D-060 with places count and last visit; countries with CLDR names in the request language), both through `CheckInAccess` privacy shaping (hidden → empty, unknown, blocked or suspended → `NOT_FOUND`). One and two SQL statements over `user_place_visit` joined with `place`; no new index. `CheckInContractIT` no longer has a not-implemented case: every Phase 3 operation is real; its anonymous cases stay.
- Key paths: `backend/src/main/java/com/gezgin/checkin/VisitMap{Queries,Repository}.java`, `backend/src/test/java/com/gezgin/checkin/VisitMapIT.java`
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS` (656 run, 0 failed); then the full gate once with P3-06 → `VERIFY-ALL: PASS`. Tests cover collapsing visits, deleted check-ins, city and country sets equal to the `user_stats` counters, privacy, and a constant statement count for 2 000 places. Committed separately from P3-06 with a path-limited add.
- Decisions: D-062 · Human to-do: none
- Follow-ups: none.

## 2026-11-29 13:56 — P3-08 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: The visit map screen (`/user/[userId]/map`): one marker per visited place, in-house grid clustering in the Mercator plane for the region in view, cluster taps that zoom to their members, designed `MapMarker` and `ClusterMarker`, zoom controls with limits, a marker sheet with the place facts and that user's paginated visits there, a regions sheet with places, cities and countries (also the accessible route to every place), antimeridian-safe fitting, refetch on focus without moving the view, loading, empty (own and other), hidden, not-found, error and offline states. The profile Overview now shows a static clustered preview with the counts. `MapSurface` gained markers, region callbacks and a programmatic zoom handle; it is still the only importer of `react-native-maps`. A source guard keeps the map free of location requests (MAP-8).
- Key paths: `mobile/src/features/map/`, `mobile/src/features/profile/profile-overview.tsx`, `mobile/jest.setup.js`, DESIGN_SYSTEM §9.6, §10.2, §10.6
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (77 suites, 994 tests; codegen OK; i18n 641 keys each; expo-doctor 20/20). Clustering has 19 unit tests (zoom levels, single point, 4 000 dense points, far apart, antimeridian, poles).
- Decisions: D-063 · Human to-do: none
- Device QA: 8 items added to HANDOFF §4 (rendering with and without keys, marker bitmaps, cluster behavior and performance, zoom controls, sheets and screen readers, lite-mode preview, reduce motion and font scale, growth after a check-in).
- Follow-ups: none.

## 2026-11-29 14:06 — P3-GATE — DONE
- Owner: coordinator (API smoke extension by backend-dev) · Fix rounds: 0 · Review: none
- Phase 3 summary — what exists: the places and check-ins contract (P3-01, D-056); places with 16 seeded categories, 25 landmark places at verified positions (two catalog corrections), the database and Google Places adapters, nearby and text search, place detail, the distance helper (P3-02, D-057); the check-in lifecycle — BR-3 pipeline, idempotency, counters under one lock order, edit, soft delete, reads, in-transaction events with the awards accumulator for Phase 5 (P3-03, D-060, reviewed); visited places and regions with a constant statement count (P3-07, D-062); on mobile the check-in flow with every failure state (P3-04, D-058), place detail with the first map (P3-05, D-059), the check-in card, viewer, journal, detail, edit and delete (P3-06, D-061) and the personal visit map with in-house clustering (P3-08, D-063).
- API smoke: `scripts/smoke/phase3-places-checkins.mjs` (signs in again, then 11 Phase 3 steps; 22 steps in all). The worker proved two consecutive passes, a `--reset` pass and the sabotage fail path, with nothing left running. Choices: a fresh sign-in keeps each phase module self-contained; device values chosen so they cannot appear as substrings of seeded coordinates; a deleted photo is asserted as "not 200".
- Verification (Coordinator runs): `bash scripts/api-smoke.sh` → `API-SMOKE: PASS` (22 steps); `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 656 run / 0 failed; mobile 77 suites, 994 tests).
- Review findings: P3-03's four MINORs and NOTE-1 were fixed in its fix round; its other NOTEs moved to rows P3-07, P4-02, P4-03, P4-05, P5-02, P5-03, P5-04 and P6-01. No other phase task had a review. No open MINOR remains for Phase 3.
- Living documents checked: ARCHITECTURE §9 (Phase 3 conventions added) and §10 (unverified live Google adapter, kept stale provider rows, `LIKE` scans, the `placeCheckIns` scan bound, travel check over deleted check-ins); DATA_MODEL §10 (V6–V8); API_CONTRACT §10–§11 (every Phase 3 operation implemented, with notes per task); DESIGN_SYSTEM §9.6 and §10.3–§10.6; TESTING §7 (Phase 3 test infrastructure, API smoke row); `docs/ops/LOCAL_DEV.md` and `docs/ops/PLACES.md`; CLAUDE.md commands unchanged.
- Deferred, tracked on rows: P4-02 (policy lookups, a policy SQL predicate for `placeCheckIns`), P4-03 (likes and comments erasure order and counters), P4-05 (popular places, flagged check-ins), P4-06, P4-07, P4-10 (social slot, journal reuse, Report action), P5-02 to P5-04 (event and accumulator contract), P5-07 (badge art in place rows), P5-08 (celebration on the result screen), P5-GATE (Phase 3 smoke assertions on empty rewards), P6-01 (moderation flag), P6-03 (compose discard confirmation), P6-05, P6-06.
- Risks for Phase 4: `VisibilityPolicy`'s follow and block lookups are still stubs and every check-in read, the map and media downloads depend on them — the full BR-12.7 matrix must be tested through every query (TESTING §3); the social contract (P4-01) is large and serves five mobile tasks; the feed needs efficient fan-in under privacy; likes and comments must keep the check-in counters right and erase in the right order; push stays behind a port with the logging sender.

## 2026-11-29 14:24 — P4-01 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Phase 4 contract in five new schema files: `social.graphqls` (follow, unfollow, remove follower, cancel, accept and reject requests, block and unblock, followers, following, incoming requests and their count, blocked users), `feed.graphqls` (home feed, like and unlike, likers, comments, add and delete comment, `commentRules`), `explore.graphqls` (user and city search, explore sections and "see all", city page with place groups), `notification.graphqls` (notifications for all eight BR-15.1 types with navigation targets, one by id, unread count, mark one and all read, push token register and unregister), `moderation.graphqls` (`reportContent`). Additive fields `User.followsViewer`, `hasRequestedViewer`, `CheckIn.likeCount`, `commentCount`, `viewerHasLiked` with trivial real resolvers so the app keeps working; every new operation is a `NOT_IMPLEMENTED` stub. API_CONTRACT §7 refined, §10 "Social" final tables and the notification-type table, §11 "Social contract decisions (P4-01)". No error code added. Mobile codegen re-run: no diff (no mobile document uses the new operations yet).
- Key paths: `backend/src/main/resources/graphql/{social,feed,explore,notification,moderation}.graphqls`, `backend/src/main/java/com/gezgin/{social,feed,place,notification,moderation}/*Controller.java`, `backend/src/test/java/com/gezgin/social/SocialContractIT.java`, `backend/src/test/java/com/gezgin/checkin/CheckInSocialFieldsIT.java`
- Verification (Coordinator run): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 732 run / 0 failed; mobile 77 suites, 994 tests).
- Decisions: D-064 · Human to-do: none
- Follow-ups: STATE rows P4-02, P4-03, P4-04, P4-05, P4-09.

## 2026-11-29 15:03 — P4-06 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Home feed (`homeFeed` cards with a footer of like control and comments entry, skeletons, cursor paging with "Show more" and retry, pull to refresh that merges new items on top, refetch on focus, error and offline states, a "find people" or "nothing new" empty state chosen by `followingCount`); race-safe optimistic likes with rollback, haptic and spring feedback; the likers list with paging and profile navigation (the detail → likers navigation test restored through the real control); comments on the check-in detail (oldest first, paging, composer limited by `commentRules`, pending row with every error mapped, delete only with `viewerCanDelete` and confirmation); counts only from server counters; deleting a check-in also leaves the feed cache.
- Tests changed on purpose: the detail test asserting an empty social slot was replaced by three like tests; fixtures widened with the three new `CheckInFields` fields. The no-rule-values guard now also scans `features/feed` and `features/social`.
- Key paths: `mobile/src/features/feed/`, `mobile/src/features/social/`, `mobile/src/features/checkin/check-in-social-slot.tsx`, `mobile/src/lib/{apollo,haptics}.ts`, DESIGN_SYSTEM §7.3, §9.6, §10.1, §10.5, §10.7
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (82 suites, 1082 tests; codegen OK; i18n 691 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P4-02 is in its fix round: no schema file changed, so the committed backend (P4-01) is the one this was verified against.
- Process incident: the worker left a hung shell (a `python3 -` heredoc started 14:27 that never ran, because the Windows Store alias of python3 waits) whose queued remainder would rewrite `mobile/src/features/social/social-operations.ts` and other files with early drafts if it ever resumed. The Coordinator's attempt to end it was refused by the permission classifier; it is idle and the finished files are committed, so any clobbering would show in `git status` and be restored from HEAD. Reported to the owner.
- Decisions: D-065 · Human to-do: none
- Device QA: 6 items added to HANDOFF §4 (like feedback, rapid taps, feed scrolling and refresh, accessibility of the footer, composer and dialogs, contrast and font scales).
- Follow-ups: STATE rows P4-07 (`UserRowFields`, `trailing` slot), P4-08 (search target), P6-03 (unused placeholder copy).

## 2026-11-29 15:27 — P4-07 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none (the acceptance criterion "the client never infers visibility" was checked by the Coordinator: `isPrivate` is read only by the profile query selection and fixtures; the only id comparison redirects the own id)
- Summary: Other user's profile (`/user/[userId]`) with the shared header, server-driven follow button (Follow, Follow back, Following with unfollow confirmation, Request sent with cancel confirmation), a "Follows you" tag, inline accept and reject for their pending request, Overview with the read-only map preview, the Check-ins journal, a designed private notice and a "not available" state; followers and following lists with follow buttons and "Remove" on the own followers list; the incoming follow requests screen with accept and reject and a badge on the own profile; cache updates only from the mutation payloads; relationship changes drop the user's cached journal, map and lists.
- Key paths: `mobile/src/features/profile/user-profile-screen.tsx`, `mobile/src/features/social/{follow-button,request-actions,follow-cache,follow-operations,use-follow-actions,use-follow-requests,use-people,people-list-screen,follow-requests-screen}.ts(x)`, `mobile/src/ui/components/stat-tile.tsx`, DESIGN_SYSTEM §9.4, §9.6, §10.2, §10.8
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (85 suites, 1157 tests; codegen OK; i18n 733 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P4-02 is in its second fix round; the generated code does not depend on P4-02's uncommitted `unblockUser` description edit (the generated files never mention `unblock`).
- Decisions: D-067 · Human to-do: none
- Device QA: 6 items added to HANDOFF §4 (row layouts at small widths and large fonts, stat tiles as buttons, dialogs and busy state, header and own-id redirect, back from requests, private and not-available states).
- Follow-ups: STATE rows P4-10 (Report and Block dialogs behind the existing menu), P5-09 (other-user statistics and badges).

## 2026-11-29 15:32 — P4-02 — DONE
- Owner: backend-dev · Fix rounds: 2 · Review: CHANGES_REQUIRED (1 MAJOR: `unblockUser` revealed that another user had blocked the viewer; 4 MINOR: lock order between Java and SQL, a global lock on every switch to public, untested cursor, the blocker exception covering covers) → focused re-review APPROVE (3 new MINOR: repeat block in the mutual state, the deletion lock held during password hashing, a narrow switch-versus-requester-deletion deadlock) → all fixed in round 2, each pinned by a test
- Summary: Flyway V9 (follows, follow requests, blocks with unique and self-reference constraints, both-direction indexes, a non-negative counter check). Follow, unfollow, remove follower, request create, accept, reject and cancel, block and unblock, followers, following, incoming requests and their count, blocked users; BR-12.6 privacy-switch effects with auto-accept; BR-12.9 block effects both ways; counters maintained under concurrency. `VisibilityPolicy` now has real follow and block lookups, a batch form and SQL predicates, and every user-content read decides through it — profiles, check-ins, place check-ins (now exact pages), the visit map, media downloads, people lists. In-transaction social events for P4-04. Social account eraser at order 25 correcting other users' counters; account deletions serialized through a new `AccountDataEraser.prepare` hook.
- Acceptance: `VisibilityMatrixIT` is the BR-12.7 matrix as one parameterized suite (14 relationships × 10 rows through GraphQL and REST, plus a test that the Java table and the SQL predicates agree); `PrivacyEnumerationIT` reads the live schema and REST mappings, fails on any unclassified type, field or path, and probes 18 roots in four scenarios (stranger of a private account, blocked either way, suspended owner) for any trace of the owner's content. Sabotaging the policy made 78 tests fail. A real mutual-deletion deadlock (40P01) was reproduced by the new race tests and removed.
- Key paths: `backend/src/main/java/com/gezgin/social/` (`SocialGraph`, `SocialRepository`, `SocialService`, `VisibilityPolicy`, `SocialAccountEraser`, events), `backend/src/main/java/com/gezgin/identity/{AccountDataEraser,AuthService}.java`, `backend/src/main/resources/db/migration/V9__social.sql`, `backend/src/test/java/com/gezgin/social/` (`VisibilityMatrixIT`, `PrivacyEnumerationIT`, `FollowIT`, `BlockIT`, `PrivacySwitchIT`, `SocialConcurrencyIT`), `common/graphql/TimeIdCursor.java`
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → PASS before review (1009) and after round 1 (1017); after round 2 the full gate `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1020 run / 0 failed; mobile 85 suites, 1157 tests, with P4-06 and P4-07 committed). The `unblockUser` schema description was corrected (text only; generated code unchanged).
- Decisions: D-066 (D-064 item 4 refined) · Human to-do: none
- Follow-ups: STATE rows P4-03 (SQL predicates, eraser order), P4-04 (social events), P4-05 (`searchUsers`), P5-03 (badges row in the matrix and enumeration), P6-01 (suspend action), P6-02 (count-minus-list hint, manual classification). ARCHITECTURE §10 lists serialized deletions and counts that exceed lists.

## 2026-11-29 16:03 — P4-08 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Explore tab with the sections of the server in order (popular and badge places always; nearby only with a position), an inline opt-in instead of a forced permission prompt, and "see all" lists on a new `/explore/[kind]` route; unified search (`/search?q=`) with debounced input and independent People (with follow buttons), Places and Cities groups, per-group empty and error states, a designed no-results state and per-user recent searches on the device; the city page (`/city/[cityCode]`) with hero, place groups as chips with counts, paged places per group and an honest badge area. Visited cities in the visit map open the city page. A racy existing test (offline state under load) was fixed at the cause with a held request; no assertion changed.
- Key paths: `mobile/src/features/explore/`, `mobile/src/features/search/`, `mobile/src/features/city/`, `mobile/app/(app)/explore/[kind].tsx`, `mobile/src/lib/{apollo,routes}.ts`, DESIGN_SYSTEM §9.6, §10.1, §10.9
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (90 suites, 1210 tests; codegen OK; i18n 800 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P4-03 is in its fix round; no schema file changed.
- Decisions: D-068 · Human to-do: none
- Device QA: 7 items added to HANDOFF §4 (first launch without a prompt, deny and block flows, Explore visuals, search keyboard and Turkish folding, recent searches across restarts and accounts, the city page, offline and accessibility).
- Follow-ups: none (P4-05 implements the operations these screens call).

## 2026-11-29 16:07 — P4-03 — DONE
- Owner: backend-dev · Fix rounds: 1 · Review: APPROVE (0 BLOCKER, 0 MAJOR, 3 MINOR, 6 NOTE) → the three MINORs and one documentation note fixed in one round, each pinned by a test (no second review: targeted fixes)
- Summary: Flyway V10 (`checkin_like` with a user-and-check-in primary key; `comment` with soft delete; list and author indexes). The home feed (own plus followees, keyset on `(created_at, id)`, filtered in SQL by the policy, exact pages), like and unlike (idempotent, counters only on real changes), the likers list, comments (oldest first, `NotBlank`, `Size` in code points, `Duplicate` under 30 s, `RATE_LIMITED` with exact `retryAfterSeconds`, delete by author or check-in owner, soft delete), `commentRules`, `viewerHasLiked` in one statement per page, in-transaction events for P4-04, the feed account eraser at order 26. A new `CheckInDirectory` is the public entry other modules use for check-ins. Review fix: one GraphQL instrumentation rejects control characters in every string argument (`VALIDATION_FAILED`, rule `Characters`) instead of an `INTERNAL_ERROR` from the database.
- Key paths: `backend/src/main/java/com/gezgin/feed/`, `backend/src/main/java/com/gezgin/checkin/CheckInDirectory.java`, `backend/src/main/java/com/gezgin/common/graphql/ControlCharactersInstrumentation.java`, `backend/src/main/resources/db/migration/V10__likes_comments.sql`, `backend/src/test/java/com/gezgin/feed/`
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → PASS before review (1091); after the fix round the full gate `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1098 run / 0 failed; mobile 90 suites, 1210 tests, with P4-08 committed). `PrivacyEnumerationIT` now probes the feed, likers, comments and the four mutations in all four scenarios.
- Decisions: D-069 · Human to-do: none
- Follow-ups: STATE row P4-04 (events, re-like rule, deleted check-ins).

## 2026-11-29 16:33 — P4-09 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Notification center (paged, localized Turkish and English sentences for all eight types, actor avatars, read and unread styling, tap marks read and opens the target, "Mark all read", pull to refresh, refresh on focus, skeleton, empty, error and offline states); the Home bell with the server's unread count; push behind a mockable `PushService` port with an Expo adapter: registration only when permission is already granted, the only permission prompt in an invitation card in the center, token rotation, unregister on sign-out before the session is cleared (bounded to 4 s), warm and cold push taps resolved through `notification(id)`, foreground banners refreshing the count. The P2-06 preference switches already called the server; the settings copy now says they control push only (BR-15.5).
- Key paths: `mobile/src/features/notifications/`, `mobile/src/lib/push/`, `mobile/app/_layout.tsx`, `mobile/src/features/auth/auth-service.ts` (`beforeSignOut`), DESIGN_SYSTEM §9.6, §9.6a, §10.2, §10.10
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (97 suites, 1293 tests; codegen OK; i18n 823 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P4-04 runs; no schema file changed.
- Decisions: D-070 · Human to-do: H-003, H-004, H-005 updated (EAS project id, Firebase, APNs, development build)
- Device QA: 5 items added to HANDOFF §4 (permission flow, real push taps in every app state, sign-out, visuals and accessibility, refresh and offline).
- Follow-ups: STATE row P6-03 (unused placeholder copy, scroll to a commented comment).

## 2026-11-29 16:36 — P4-04 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Flyway V11 (`notification` with one nullable column per reference, cascading check-in and comment keys, a no-self check, list and partial unread indexes; `checkin_like_notice` for the BR-14.2 memory; `push_token` keyed by token with the session family). Notifications for `NEW_FOLLOWER`, `FOLLOW_REQUEST`, `FOLLOW_REQUEST_ACCEPTED`, `CHECKIN_LIKED`, `CHECKIN_COMMENTED` from the in-transaction events (inside savepoints, never failing the business operation), the BR-14.2 unlike and re-like rule, an anti-flood rule for the user-only types, reads with one hiding predicate (blocked, suspended, deleted check-in or comment), the unread count, mark one and all read, token register and unregister with a rate limit, tokens removed with their sessions (`SessionsRevoked`), push after commit through the `PushSender` port (logging by default, Expo adapter with batching and `DeviceNotRegistered` handling) respecting per-type preferences, the account eraser for notifications, tokens and like memory, and `NotificationDirectory` for Phase 5.
- Key paths: `backend/src/main/java/com/gezgin/notification/`, `backend/src/main/java/com/gezgin/identity/SessionsRevoked.java`, `backend/src/main/java/com/gezgin/feed/FeedDirectory.java`, `backend/src/main/resources/db/migration/V11__notifications.sql`, `docs/ops/PUSH.md`
- Verification (Coordinator run): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS` (1158 run, 0 failed, 0 errors, 0 skipped). Tests cover each trigger, no self-notification, BR-14.2, blocked and suspended hiding and its reversal, deleted check-ins and comments, preferences, the unread count against the visible list, token removal on logout, password change and refresh reuse, push after commit, a throwing sender and a failing notification insert leaving the business operation committed, and the Expo adapter against documented shapes. Committed alone with a path-limited add while P4-10 runs; no schema file changed. The worker once started a hanging `python -` call and stopped it itself; only the older 14:27 processes remain.
- Decisions: D-071 · Human to-do: H-003 updated (backend push variables)
- Follow-ups: STATE rows P5-03, P5-04, P5-05 (create through `NotificationDirectory`, foreign keys, resolvers), P6-05 (receipts poll). ARCHITECTURE §10 notes the unpolled receipts and the never-called live Expo service.

## 2026-11-29 16:53 — P4-10 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: Block from a profile through a full modal that states the effects (with "Report instead", one request for a double tap, errors with retry, `NOT_FOUND` as "no longer available"); after a block the user leaves every cached list through one generic cleanup pass and the counters are re-read; the blocked users screen in Settings (paginated, unblock with confirmation, neutral handling of `NOT_FOUND`); one report modal for a user, a check-in, a comment (flag beside others' comments) and a photo (flag in the viewer), with reasons, an optional 500-character note and "already reported" shown as a success; one more line on the privacy screen explaining BR-12.6. A pre-existing bug was fixed: the check-in Report action sent `CHECK_IN` instead of `CHECKIN`; the report route is now typed with the schema enum. A new shared `IconList` component; `Button` accepts an accessibility label.
- Key paths: `mobile/src/features/safety/`, `mobile/app/(app)/{report,block/[userId],settings/blocked-users}.tsx`, `mobile/src/ui/components/icon-list.tsx`, DESIGN_SYSTEM §9, §10.2, §10.5, §10.11
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (103 suites, 1340 tests; codegen OK; i18n 880 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P4-05 runs; no schema file changed.
- Decisions: D-072 · Human to-do: none
- Device QA: 5 items added to HANDOFF §4 (report entry points and states, block from every entry and cache cleanup, blocked list and unblock, the photo viewer flag, privacy copy and modal back handling).
- Follow-ups: none (P4-05 makes `reportContent` real; the P4-GATE smoke covers block and report end to end).

## 2026-11-29 17:06 — P4-05 — DONE
- Owner: backend-dev · Fix rounds: 1 (the Coordinator added the two new runtime settings to BR-2 and had the registry test restored to strict equality, instead of the exception list the worker had added) · Review: none
- Summary: Flyway V12 (the SQL folding function `gezgin_fold`, the partial index `ix_checkin_popular`, the `report` table with `subject_user_id` and one open report per reporter and target). User search (Turkish-aware folding, prefix before contains, blocked, suspended and unverified users excluded, private users with basic identity, `RankCursor` paging, a rate limit); city search over the 81 provinces and cities known from stored places, keyed like `VisitedCity.key`; explore sections (nearby with a position, popular computed from the last 30 days as a viewer-independent aggregate, badge places from the landmark zones) and "see all" lists; the city page with place groups, counts and paged places; content reports for users, check-ins, comments and photos with visibility checks, own-content refusal, `alreadyReported` for repeats (exactly one row under 8 concurrent requests) and an hourly limit; the moderation eraser for reports by and about the user. Every Phase 4 operation is now implemented.
- Key paths: `backend/src/main/java/com/gezgin/social/UserSearch.java`, `backend/src/main/java/com/gezgin/place/{ExploreRepository,ExploreService}.java`, `backend/src/main/java/com/gezgin/moderation/`, `backend/src/main/java/com/gezgin/common/graphql/RankCursor.java`, `backend/src/main/resources/db/migration/V12__search_reports.sql`, `docs/product/BUSINESS_RULES.md` (BR-2: `explore.previewSize`, `report.maxPerHour`)
- Verification (Coordinator run, full gate once after the parallel pair): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1229 run / 0 failed; mobile 103 suites, 1340 tests, with P4-10 committed). Tests cover i/İ/ı matching for users and cities, exclusions, pagination, popular ordering at the 30-day edge, duplicate and concurrent reports; `PrivacyEnumerationIT` probes `searchUsers` and `reportContent` in all four scenarios and asserts no probe creates a report.
- Decisions: D-073 (BR-2 extended) · Human to-do: none
- Follow-ups: STATE rows P5-03 (`GRANTS_BADGE` agreement, `City.badge`), P6-01 (report listing and resolution, config editing of the two keys), P6-02 (the global popular aggregate).

## 2026-11-29 17:17 — P4-GATE — DONE
- Owner: coordinator (API smoke extension by backend-dev) · Fix rounds: 0 · Review: none
- Phase 4 summary — what exists: the social contract (P4-01, D-064); follow, requests, privacy switching and blocking with the single visibility policy in Java and SQL, the BR-12.7 matrix suite and the schema-driven privacy enumeration (P4-02, D-066, reviewed twice); the home feed, likes and comments (P4-03, D-069, reviewed) with a control-character check for every text argument; notifications from in-transaction events inside savepoints and push after commit through the `PushSender` port (P4-04, D-071); user and city search with Turkish folding, explore sections, the city page and de-duplicated reports (P4-05, D-073, two settings added to BR-2); on mobile the home feed with race-safe likes and comments (P4-06, D-065), other users' profiles and follow flows driven by server fields (P4-07, D-067), Explore, search and the city page (P4-08, D-068), the notification center and push registration (P4-09, D-070), and blocking, reporting and privacy controls (P4-10, D-072).
- API smoke: `scripts/smoke/phase4-social.mjs` (three new users per run; 16 steps, 37 in all) — follow public, request and accept private, a privacy probe that must be refused before the acceptance and succeed after, feeds, like, comment, notifications, folded search, reports, block and unblock. The worker proved two consecutive passes, a `--reset` pass and the sabotage fail path, with nothing left running.
- Verification (Coordinator runs): `bash scripts/api-smoke.sh` → `API-SMOKE: PASS` (37 steps); `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1229 run / 0 failed; mobile 103 suites, 1340 tests).
- Review findings: P4-02 (1 MAJOR, 7 MINOR over two rounds) and P4-03 (3 MINOR) were all fixed in their fix rounds; their NOTEs moved to rows P5-03, P6-01 and P6-02. No open MINOR remains for Phase 4.
- Living documents checked: ARCHITECTURE §9 (Phase 4 conventions added) and §10 (serialized deletions, counts above lists, unpolled Expo receipts, never-called live services); DATA_MODEL §10 (V9–V12 with the complete lock order); API_CONTRACT §10–§11 (every Phase 4 operation implemented; two stale stub sentences corrected); DESIGN_SYSTEM §10.7–§10.11; TESTING §7 (Phase 4 test infrastructure, API smoke row); `docs/ops/LOCAL_DEV.md`, `docs/ops/PUSH.md`; BUSINESS_RULES BR-2 (two settings, D-073); CLAUDE.md commands unchanged.
- Deferred, tracked on rows: P5-02 to P5-05 (event and accumulator contract, notifications through `NotificationDirectory`, foreign keys, resolvers, the badges row in the privacy suites, `GRANTS_BADGE` agreement, `City.badge`), P5-07 to P5-09 and P5-11 (badge art, celebration, other-user statistics), P5-GATE (Phase 3 smoke assertions on rewards), P6-01 (suspend action, moderation flag, report resolution, config editing of the new keys), P6-02 (count-minus-list hints, manual enumeration classification, popular aggregate), P6-03 (cleanups and small UX items), P6-05 (deployment notes, production media adapter, Expo receipts poll), P6-06 (icons, permission texts).
- Process notes: one hung shell left by the P4-06 worker (a `python3` heredoc from 14:27) is still idle; ending it was refused by the permission classifier and it is reported to the owner; the committed files protect against its queued writes. Briefs now forbid `python`, working-tree-wide git commands and leftover processes.
- Risks for Phase 5: points, badges and challenges join the check-in transaction through the D-060 event and accumulator contract — awards must be exactly-once under concurrency and replay (BR-4.3, BR-22.4); reversal on delete and the finalized-month rule (BR-6.3, BR-6.4); 50 badges and challenge templates seeded from SEED_CATALOG; monthly close with a controlled clock and catch-up (BR-11); leaderboards with tie-breaks and the viewer row; the badge artwork system is original work (D-011); the Phase 3 smoke's empty-reward assertions must change at P5-GATE.

## 2026-11-29 17:34 — P5-01 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: Phase 5 contract in five new schema files: `badge.graphqls` (`badgeCollection(userId)` with the 50 `UserBadge` rows, counts, hometown and monthly badges; `badge(id, userId?, month?)`), `challenge.graphqls` (`challenges(section)` for the viewer's active, completed and past challenges), `leaderboard.graphqls` (`leaderboard(audience, period)` with dense ranks and a non-null viewer entry), `statistics.graphqls` (`userStatistics(userId)` with every BR-21.1 figure), `points.graphqls` (`pointHistory`); `gamification.graphqls` grew only additively (`BadgeSummary` description and `inCollection`; `ChallengeSummary` progress, unit, rule type, dates, remaining seconds; new enums `ChallengeRuleType`, `ChallengeUnit`). Six stub queries answer `NOT_IMPLEMENTED`; existing resolvers unchanged. API_CONTRACT §7 refined, §10 "Gamification" final table, §11 "Gamification contract decisions (P5-01)". Mobile codegen re-run: no diff (no mobile document uses the new operations yet).
- Key paths: `backend/src/main/resources/graphql/{badge,challenge,leaderboard,statistics,points,gamification}.graphqls`, `backend/src/main/java/com/gezgin/gamification/{GamificationController,GamificationViews}.java`, `backend/src/test/java/com/gezgin/gamification/GamificationContractIT.java`
- Verification (Coordinator run): `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1253 run / 0 failed; mobile 103 suites, 1340 tests). A test pins that the P3-01 types only grew and that Java and schema enums match.
- Decisions: D-074 · Human to-do: none
- Follow-ups: STATE rows P5-02 to P5-06 (remove their stub cases, classify roots), P5-03 (artwork keys, collection-only count, badge rows in the privacy suites), P5-05 (dense ranks over visible rows).

## 2026-11-29 17:59 — P5-07 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: `BadgeArt`, the original SVG artwork system: 50 collection glyphs in three group frames with SPECIAL tier styling, monthly winner medals with an ink ring and month banner, the hometown plate for all 81 provinces, locked and in-progress states that read without color, graceful fallbacks for unknown keys and groups, screen-reader labels with progress values. Seven non-text contrast pairs added (the medal ring closes the P1-01 rank-color note). The place screen's medal placeholder now uses `BadgeArt`. DESIGN_SYSTEM §11 completed.
- Key paths: `mobile/src/ui/components/badge-art/`, `mobile/src/ui/theme/colors.ts`, `mobile/src/features/places/place-badges.tsx`, DESIGN_SYSTEM §4.2, §9.6, §10.4, §11
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (104 suites, 1442 tests; codegen OK; i18n 889 keys each; expo-doctor 20/20). The art test parses SEED_CATALOG §3 and §4 and proves every seeded key (25, 12, 13 and 3) and all 81 provinces render without falling back, and seven unknown-key cases fall back. Committed alone with a path-limited add while P5-02 is in review; no schema file changed.
- Decisions: D-075 · Human to-do: H-011 updated (where custom art plugs in)
- Device QA: 6 items added to HANDOFF §4 (glyph legibility, SVG fonts and Turkish monograms, progress arc and padlock, medals and sparkle, screen readers, grid performance and outdoor contrast).
- Follow-ups: STATE row P5-09 (place rows may switch to `locked` once viewer state exists).

## 2026-11-29 18:13 — P5-02 — DONE
- Owner: backend-dev · Fix rounds: 1 · Review: CHANGES_REQUIRED (1 MAJOR: the finalized-month check was one statement that could miss a close committed while it waited, and the recommended close contract contradicted BR-11.2; 5 MINOR: concurrency tests that pass without the lock, untested constraints, a wrong javadoc, a stale schema description and an unfiltered helper, a tie-break time that could move backwards; 4 NOTE) → all fixed in one round; the two-step lock-then-check is tested in both race orders with two connections and two sabotage checks proved the new tests fail without the lock or the check (no second review: the fix follows the reviewer's prescription and is pinned)
- Summary: Flyway V13 (`point_rule` with the seven fixed amounts, `point_transaction` with the BR-4.3 unique key, reversal shape checks and `affects_month`, `user_monthly_points`, `monthly_close`, a non-negative total check). `PointLedger` as the only writer with a public idempotent award API for P5-03 and P5-04; check-in awards (base, photo, first visit to place, city and country) in the points listener (order 100) from the event flags, only for scoring-eligible check-ins, recorded in `CheckInAwards` so the result and its replay show them; reversals on deletion with first-visit generations that allow re-earning; months in Europe/Istanbul with finalized months never changing; `pointHistory`; the points account eraser (order 12).
- Key paths: `backend/src/main/java/com/gezgin/gamification/` (`PointLedger`, `PointRepository`, `PointRules`, `CheckInPointsListener`, `PointHistoryService`, `PointsAccountEraser`, `GamificationOrder`), `backend/src/main/resources/db/migration/V13__points.sql`, `backend/src/test/java/com/gezgin/checkin/PointsIT.java`, `backend/src/test/java/com/gezgin/gamification/PointLedgerConcurrencyIT.java`
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → PASS before review (1293) and after the fix round (1303 run, 0 failed, 0 errors, 0 skipped). Committed alone with a path-limited add while P5-08 runs; the only schema change is a description, and the generated mobile code never references the type. Tests changed on purpose: two `CheckInCreateIT` assertions now expect 175 points instead of 0.
- Decisions: D-076 · Human to-do: none
- Follow-ups: STATE rows P5-03 and P5-04 (award API, listener orders, history labels), P5-05 (the close contract and the late-award choice), P5-GATE (the smoke now sees points).

## 2026-11-29 18:20 — P5-08 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: The check-in result screen now shows the server's points breakdown with a counting total, a friendly per-reason card for non-eligible check-ins (never celebrated), one celebration per new badge and completed challenge in sequence (badges, then challenges) with "1 of n", "Next" and "Skip all", the reward and progress sections after the last celebration, onward actions to the badge and the challenges, quiet replays, once-per-result celebration, reduce-motion cross-fades without confetti, and ordered screen-reader announcements. The shared `Celebration` component gained a detail line, steps, skip-all and scrim skipping.
- Key paths: `mobile/src/features/checkin/{result-screen,result-parts,use-result-celebration,use-count-up,result-settings,compose-store}.ts(x)`, `mobile/src/ui/components/celebration.tsx`, DESIGN_SYSTEM §7.4, §9.5, §9.6, §10.3, §10.3a, §11.4
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (104 suites, 1460 tests; codegen OK; i18n 897 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P5-03 runs; no schema file differs from HEAD. Tests changed on purpose: the old reason-copy assertions follow the reworded texts; the flow test runs with reduce motion so the total is final at once.
- Decisions: D-077 · Human to-do: none
- Device QA: 6 items added to HANDOFF §4 (overlay stacking, timing and haptics, skipping, screen readers, large badge art at large fonts, reduce motion and replays).
- Follow-ups: STATE row P5-10 (reuse the celebration for completions outside the check-in flow).

## 2026-11-29 18:41 — P5-09 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: The badge collection (`/badges`, `?userId=` for others) with the "x / 50" summary, the hometown plate, monthly winner badges as special achievements, groups and an All / Earned / Locked filter, tiles in three labelled states and every loading, error, empty, hidden and not-found state; the badge detail with large art, condition, earned date or progress, reward and the related place or city; the statistics screen with every `UserStatistics` figure and an 81-cell province grid, private when the server answers null; the composed profile Overview for own and other profiles (badges preview, progress, hometown, map preview, key statistics, special achievements) with per-section states driven only by server fields; the hometown plate on profile headers.
- Key paths: `mobile/src/features/badges/`, `mobile/src/features/statistics/`, `mobile/src/features/profile/{profile-overview,overview-section,profile-header}.tsx`, `mobile/src/lib/routes.ts`, DESIGN_SYSTEM §10.2, §10.8, §10.12
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (108 suites, 1492 tests; codegen OK; i18n 970 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P5-03 runs; no schema file differs from HEAD.
- Decisions: D-078 (refines D-067 point 6) · Human to-do: none
- Device QA: 5 items added to HANDOFF §4 (grid at small widths and large fonts, medal and plate sizes, the province grid, refresh after a new badge, copy and screen readers).
- Follow-ups: STATE row P6-03 (viewer state for obtainable badges as an optional contract addition; five files Prettier would reformat).

## 2026-11-29 19:10 — P5-10 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: The Challenges screen (`/challenges`) with Active, Completed and Past tabs as paged lists, challenge cards (rule glyph, title, description, month, `current / target unit` with a clamped progress bar, one state line, reward points and badge art), a countdown only from the server's `remainingSeconds`, designed empty states per tab, loading, error, offline, pull to refresh and refetch on focus and reconnect; celebrations for completions that arrive outside the check-in flow, once each, through a per-user device record shared with the check-in result screen. Placeholder copy removed.
- Key paths: `mobile/src/features/challenges/`, `mobile/src/features/checkin/use-result-celebration.tsx`, `mobile/app/(app)/_layout.tsx`, `mobile/src/lib/apollo.ts`, DESIGN_SYSTEM §9.6, §10.1, §10.13
- Verification (Coordinator runs): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (111 suites, 1536 tests), then the full gate once with P5-03 → `VERIFY-ALL: PASS`. The worker saw six router-test timeouts (`social-navigation`, `check-in-flow`) under machine load in one run, passing on rerun — noted for P6-03 (fix at the cause, never by raising timeouts). Committed separately from P5-03 with a path-limited add.
- Decisions: D-079 · Human to-do: none
- Device QA: 4 items added to HANDOFF §4 (celebration on open, notification taps in every app state, countdown and accessibility, refresh and offline).
- Follow-ups: STATE row P6-03 (router-test speed under load).

## 2026-11-29 19:10 — P5-03 — DONE
- Owner: backend-dev · Fix rounds: 1 · Review: CHANGES_REQUIRED (1 MAJOR: the Coordinator's anti-abuse decision — flagged check-ins earned landmark and city badges; 7 MINOR: engine-level concurrency, cooldown count rules, the notification-failure path, two documentation gaps, fragile seed edits in tests, dead assertions) → all fixed in one round (no second review: targeted changes, each pinned by a test)
- Summary: Flyway V14 (`badge` and `earned_badge` with the once-only constraint, the foreign key on `notification.badge_id`, `checkin.photo_count`, the seed of the 50 collection and 3 monthly badges with zones from the verified landmark rows). The badge engine evaluates every BR-7.3 rule type in the check-in transaction after points, earns each badge once with its points and a `BADGE_EARNED` notification (inside a savepoint), never revokes, and offers `reevaluate`, `grantReward` and `grantMonthlyWinner` to P5-04 and P5-05. Reads: `badgeCollection` and `badge` with the D-074 shaping, `Place.obtainableBadges`, `City.badge`, `Notification.badge`, the new badges of the check-in result and its replay, `PointTransaction.badge`. Flagged check-ins (mocked, implausible travel) earn no landmark or city badge (BR-7.4 clarified). The badge eraser at order 13.
- Tests changed on purpose: `PointsIT`, `CheckInCreateIT` and `NotificationTestBase` deactivate the seeded badges so their exact point and notification assertions keep their meaning (the review judged this legitimate isolation); `CityIT` and `PlaceQueriesIT` now expect real badges; `NotificationsIT` uses a seeded badge id (new foreign key); the badge operations left the `NOT_IMPLEMENTED` contract cases; the test that pinned badges for flagged check-ins was inverted.
- Key paths: `backend/src/main/java/com/gezgin/gamification/` (`BadgeEngine`, `BadgeQueries`, `BadgeCatalog`, `BadgeRule`, `BadgeRepository`, `CheckInBadgeListener`, `BadgeAccountEraser`, `BadgeController`), `backend/src/main/resources/db/migration/V14__badges.sql`, `backend/src/test/java/com/gezgin/checkin/BadgesIT.java`, `docs/product/BUSINESS_RULES.md` (BR-7.4)
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → PASS before review (1368); after the fix round the full gate once with P5-10 → `VERIFY-ALL: PASS` (backend 1376 run / 0 failed; mobile 111 suites, 1536 tests). `VisibilityMatrixIT` has the badges and badge-progress rows over all 14 relationships; `PrivacyEnumerationIT` probes both badge roots.
- Decisions: D-080 (BR-7.4 clarified) · Human to-do: none
- Follow-ups: STATE rows P5-04 (`grantReward`, `reevaluate`), P5-05 (`grantMonthlyWinner`, `MONTHLY_CHAMPION`), P6-01 (zone sync, deactivation counters), P5-GATE (badge points in the smoke).

## 2026-11-29 19:29 — P5-11 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary: The leaderboard tab with in-screen audience and period controls (the last choice kept per user), a podium for server ranks 1 to 3 with ink-ringed medals, rows with rank, identity, points and the special achievement badge, the viewer's own row in place or pinned from the viewer entry (or "Not ranked yet"), cursor paging with retry, refresh on pull, focus and reconnect, and four designed empty states. The `/leaderboard-filters` modal route was removed (with its placeholder copy and tests) in favor of the in-screen controls.
- Key paths: `mobile/src/features/leaderboard/`, `mobile/src/lib/{apollo,routes}.ts`, `mobile/app/(app)/_layout.tsx`, DESIGN_SYSTEM §9, §10.1, §10.14
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (112 suites, 1561 tests; codegen OK; i18n 1032 keys each; expo-doctor 20/20). Committed alone with a path-limited add while P5-04 runs; no schema file differs from HEAD.
- Decisions: D-081 · Human to-do: none
- Device QA: 5 items added to HANDOFF §4 (podium and large fonts, screen readers, the pinned row, paging and refresh, empty-state actions and the saved view).
- Follow-ups: none.

## 2026-11-29 20:01 — P5-04 — DONE
- Owner: backend-dev · Fix rounds: 1 · Review: APPROVE (0 BLOCKER, 0 MAJOR, 4 MINOR, 6 NOTE) → the MINORs fixed in one round (instances created inside a check-in when missing, deletion-cap and per-type deletion tests, a `userId` refusal test, a documentation typo)
- Summary: Flyway V15 (`challenge_template` with the 12 seeded templates, `challenge` instances with rule and reward snapshots and a unique template-period key, `user_challenge` with progress and completion checks, the foreign key on `notification.challenge_id`). An idempotent instance job with startup catch-up and on-check-in generation; all eight BR-9.3 rule types in the app time zone; progress recounted inside the check-in transaction (order 300) and on deletion; completion exactly once with reward points, the optional reward badge and a notification; read-time expiry; `challenges(section)` for the viewer's active, completed and past challenges; the result's completed challenges and progress; `Notification.challenge`; `PointTransaction.challengeTitle`; the challenge eraser at order 14.
- Key paths: `backend/src/main/java/com/gezgin/gamification/Challenge*.java`, `backend/src/main/resources/db/migration/V15__challenges.sql`, `backend/src/test/java/com/gezgin/checkin/ChallengesIT.java`, `ChallengeInstanceJobIT`, `ChallengeLazyInstancesIT`
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → PASS before review (1420) and after the fix round (1423 run, 0 failed, 0 errors, 0 skipped). Tests changed on purpose: `NotificationsIT` uses a real instance (new foreign key); the contract and enumeration suites reclassify `challenges`; `IntegrationTestBase` clears challenge rows.
- Decisions: D-082 · Human to-do: none
- Follow-ups: STATE rows P5-06 (`challenge_completed_count`), P6-01 (one-off instances), P6-02 (resolver batching).

## 2026-11-29 21:17 — P5-05 — DONE
- Owner: backend-dev · Fix rounds: 2 · Review: CHANGES_REQUIRED (1 MAJOR: the BR-2 setting `leaderboard.pageSize` was ignored; 3 MINOR: the end cursor of a page with policy-dropped rows, guidance on `viewer.rank` versus row ranks in API_CONTRACT, two missing tests — (a) the catch-up stopping at a failed month, (b) a check-in-level race against the close) → the MAJOR and MINOR-1, -2 and -3(a) fixed in round 1, a planner-dependent index assertion fixed in round 2 (no second review: targeted changes, each pinned by a test)
- Summary: Flyway V16 (`monthly_leaderboard_entry` without a foreign key on `user_id`, its partial user index, `ix_user_stats_rank`). The four live views (`GLOBAL`/`FRIENDS` × `THIS_MONTH`/`ALL_TIME`) with dense ranks over the rows the viewer can see (D-074 confirmed), the viewer entry in every response, keyset cursors that carry the rank, and the BR-2 default page size. The monthly close (`MonthlyClose`, `MonthlyCloseJob`): month gate, marker, frozen ranking, winner badges and `MONTHLY_CHAMPION` notifications in one transaction, retry when the top changed, startup catch-up oldest first stopping at the first failure. Late awards for a closed month reach the ledger and the total only. `LeaderboardArchive` for P6-01. Account deletion clears the archive reference.
- Key paths: `backend/src/main/java/com/gezgin/gamification/` (`LeaderboardService`, `LeaderboardRepository`, `LeaderboardArchive`, `MonthlyClose`, `MonthlyCloseJob`, `MonthlyCloseRepository`, `PointLedger`, `PointRepository`), `backend/src/main/resources/db/migration/V16__leaderboard.sql`, `backend/src/test/java/com/gezgin/gamification/` (`LeaderboardIT`, `LeaderboardIndexIT`, `LeaderboardEdgesTest`, `MonthlyCloseIT`), `backend/src/test/java/com/gezgin/identity/LeaderboardErasureIT.java`, DATA_MODEL section 10, API_CONTRACT section 11
- Verification (Coordinator runs): `bash scripts/verify-backend.sh` → PASS before review; after the first fix round `LeaderboardIndexIT` failed once because the planner chose `ix_user_follow_follower` over `user_follow_pkey`; the assertion now accepts either index of `user_follow` and still forbids sequential scans of the ranked tables (run three times in a row). After the second round the full gate → `VERIFY-ALL: PASS` (backend 1471 run, 0 failed, 0 errors, 0 skipped; mobile 112 suites, 1561 tests; codegen OK after a description-only schema edit). Tests changed on purpose: `GamificationContractIT` and `PrivacyEnumerationIT` reclassify `leaderboard` (a probed query in every privacy scenario).
- Deferred: the review's optional MINOR-3(b), a check-in-level race test against the close, was not added; the ledger-level race tests in `MonthlyCloseIT` and `LeaderboardErasureIT` exercise the same locks (recorded in D-083).
- Decisions: D-083 (confirms D-074 item on ranks, refines the D-076 close contract) · Human to-do: none
- Follow-ups: STATE row P6-01 (`adminMonthlyLeaderboard` over `LeaderboardArchive`).

## 2026-11-29 21:42 — P5-06 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary: `userStatistics(userId)` returns every BR-21.1 figure from one read-only snapshot:
  - the seven counters from `user_stats`;
  - the monthly points of the current app-time-zone month;
  - the most visited place;
  - the most visited city, using the visit map's single city-key definition, now shared through `VisitMapDirectory`;
  - the longest streak of app-time-zone days;
  - the category distribution;
  - the 81-province progress.

  Hidden content is null; unknown, blocked or suspended users are `NOT_FOUND`; the viewer always gets their own statistics. Non-scoring and flagged check-ins count, as in the profile counters.
- Key paths: `backend/src/main/java/com/gezgin/gamification/{StatisticsService,StatisticsRepository}.java`, `backend/src/main/java/com/gezgin/checkin/{VisitMapDirectory,VisitMapRepository}.java`, `backend/src/test/java/com/gezgin/checkin/StatisticsIT.java`, `backend/src/test/java/com/gezgin/gamification/StatisticsIndexIT.java`, DATA_MODEL section 10 "Statistics (P5-06)", API_CONTRACT section 11
- Verification (Coordinator run): `bash scripts/verify-backend.sh` → `VERIFY-BACKEND: PASS`
  - 1528 run, 0 failed, 0 errors, 0 skipped.
  - `StatisticsIT`: 38 cases in 8 s. `StatisticsIndexIT`: 7 s on 180 000 generated check-ins; it accepts any index with the user's key first.
  - No schema change, so no codegen.
- Tests changed on purpose:
  - `GamificationContractIT` lost its stub test: `userStatistics` was its last NOT_IMPLEMENTED case. The same full document now runs against the real resolver in a new test, with the anonymous, unknown and malformed cases.
  - `PrivacyEnumerationIT` probes `userStatistics` in every scenario.
  - `VisibilityMatrixIT` has the statistics row over all 14 relationships.
- Decisions: D-084 · Human to-do: none
- Follow-ups: none. DATA_MODEL records the streak index as the next step if one user's check-ins grow very large. `StatisticsIndexIT` reads the private city-group SQL by reflection, in test code only.

## 2026-11-29 22:12 — P5-GATE — DONE
- Owner: coordinator (API smoke extension and the check-in close race test by backend-dev) · Fix rounds: 0 · Review: none
- Phase 5 summary — what exists:
  - Backend:
    - the gamification contract (P5-01, D-074);
    - the points ledger: idempotent awards, reversals that allow re-earning, and finalized months that never change (P5-02, D-076, corrected by review);
    - the badge engine: 50 collection badges and 3 monthly winner badges seeded, earned once and never revoked, and no place badge for a flagged check-in (P5-03, D-080, BR-7.4 clarified, reviewed);
    - the challenge engine: 12 templates, monthly instances, eight rule types, completion exactly once, expiry at read time (P5-04, D-082, reviewed);
    - four live leaderboards with dense ranks over the rows the viewer can see, and the monthly close with a month gate, a frozen archive and winner badges (P5-05, D-083, reviewed);
    - statistics with every BR-21.1 figure (P5-06, D-084).
  - Mobile:
    - the badge artwork system (P5-07, D-075);
    - the check-in result and its celebration (P5-08, D-077);
    - badges, statistics and the profile Overview (P5-09, D-078);
    - challenges, with celebrations outside the check-in flow (P5-10, D-079);
    - the leaderboard (P5-11, D-081).
- API smoke: 49 steps in total.
  - The Phase 3 module now asserts the exact first check-in result: 480 points on seven lines; LM_SULTANAHMET, CITY_ISTANBUL and ACH_FIRST_STEP; the completed BADGE_COMPLETION challenge. Its replay and the cooldown check-in that earns nothing are asserted exactly too.
  - The Phase 4 module expects the four award notifications of each first check-in as an exact set.
  - The new `phase5-gamification.mjs` (12 steps, four fresh users) covers:
    - point lines and totals agreeing across the ledger, the profile, statistics and both leaderboard periods;
    - the badge collection and badge detail, hidden for a private stranger;
    - active, completed and past challenges;
    - exact `FRIENDS` rankings and a paged `GLOBAL` check;
    - statistics;
    - deletion reversal (three REVERSAL lines, the friends order flipping, badges and the completed challenge staying);
    - cleanup.
  - A shared model file holds the seeded amounts and rules (D-085).
- Race test: `CheckInMonthlyCloseRaceIT` (4 cases) races a real check-in creation and deletion against `MonthlyClose`, in both orders, at the January edge. This resolves the P5-05 review's MINOR-3(b).
- Verification (Coordinator runs):
  - `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1532 run / 0 failed; mobile 112 suites, 1561 tests).
  - `bash scripts/api-smoke.sh` → `API-SMOKE: PASS` (49 steps, on a database kept from earlier runs).
  - The worker passed the smoke with `--reset` and again without it, with nothing left running.
  - The two `java.exe` processes still running belong to the editor's Java extension, not to this run.
- Review findings: all fixed in their fix rounds:
  - P5-02: the finalized-month race (MAJOR).
  - P5-03: 1 MAJOR, 7 MINOR.
  - P5-04: 4 MINOR.
  - P5-05: 1 MAJOR, 3 MINOR. MINOR-3(b) is closed by this gate's race test.

  Their NOTEs moved to rows P6-01 and P6-02. No open MINOR remains for Phase 5.
- Living documents checked:
  - ARCHITECTURE: §9 (Phase 5 conventions added) and §10 (close timing, dense ranks and the cost of the rank count, the statistics streak, the per-device celebration record, the in-house badge art).
  - DATA_MODEL §10: V13–V16 and statistics, with plans, and the race test.
  - API_CONTRACT §10–§11: every Phase 5 operation is implemented. The stub sentence and the `userStatistics` marker were corrected.
  - DESIGN_SYSTEM: §9–§11 and §10.14 (from the mobile tasks).
  - TESTING: §3 (leaderboard and statistics lines added), §1.4 and §7 (the Phase 5 smoke and the test infrastructure of this gate).
  - BUSINESS_RULES: BR-2 unchanged; BR-7.4 clarified (D-080).
  - CLAUDE.md commands unchanged.
- Deferred, tracked on rows:
  - P6-01: zone sync, badge deactivation counters, one-off challenge instances, `adminMonthlyLeaderboard` over `LeaderboardArchive`, plus the earlier admin items.
  - P6-02: resolver batching for notifications and check-in rewards, plus the Phase 4 items.
  - P6-03: viewer state for obtainable badges, Prettier drift in five files, router-test speed under load.
  - P6-05 and P6-06: unchanged.
- Process notes:
  - Two idle `python` processes left by the P4-06 worker remain; their shells are gone. Ending them was refused by the permission classifier and is reported to the owner.
  - Smoke totals follow the seed catalog. A seed change must be mirrored in `scripts/smoke/gamification-model.mjs` (D-085).
- Risks for Phase 6:
  - The admin API must use the single visibility policy and the public engine entry points (no direct writes to the ledger, badges or archive), and no client operation may change points (ABU-8).
  - Query depth and complexity limits and the rate limits need proof.
  - The security and privacy audit spans every phase.
  - The end-to-end journey must stay deterministic.
  - Packaging must not need credentials.
  - Device behaviour remains unverified (HANDOFF §4).

## 2026-11-30 00:04 — P6-01 — DONE
- Owner: backend-dev · Fix rounds: 2 · Review: CHANGES_REQUIRED
  - Findings: 2 MAJOR, 8 MINOR, 3 NOTE. The MAJORs:
    - a hidden place was still listed by the remote-provider search path;
    - `SchemaMappingTest` was weakened by an admin-name filter, including on the BR-3.11 check of `CheckIn`. The Coordinator's pre-check found this and the review confirmed it.
  - Round 1 fixed every MAJOR and MINOR item and two NOTEs.
  - Re-review: APPROVE, with 2 new MINOR items (unsuspending an account that was not suspended revoked its sessions; two administrators could form a lock cycle). Both were fixed in round 2. There was no third review: the changes are targeted and each is pinned by a test.
- Summary:
  - Flyway V17:
    - `admin_audit_log`, with an append-only trigger;
    - `place.active`, `admin_edited` and `admin_fields`;
    - `place_category.icon_key` and `active`;
    - `report.resolution_note`;
    - three indexes.
  - `admin.graphqls`: 15 queries and 13 mutations on the existing endpoint.
  - Authorization: one central gate. Every root named `admin…` needs role `ADMIN`, checked against the account's current role.
  - Audit: one row per admin write, in the same transaction.
  - Users: list and search; suspend and unsuspend.
  - Badges: rules are typed and validated by the engine's own parser. Holder counters cover the active collection, and the lock protocol keeps them exact.
  - Challenges: templates and one-off instances.
  - Point rules, and BR-2 configuration within bounds.
  - Places and categories: edits, hidden places, and a per-field freeze for edited provider places.
  - Moderation: reports, flagged check-ins, and content removal through the owner deletion paths.
  - Also: the monthly archive, usage statistics, feedback and the audit-log read.
  - `docs/ops/ADMIN_API.md` has one example request per operation and an ADM-9 walkthrough.
- Key paths:
  - Admin code: `backend/src/main/java/com/gezgin/admin/` and the per-module admin classes: `identity/AccountAdmin`, `gamification/{BadgeAdmin,ChallengeAdmin,PointRuleAdmin}`, `common/settings/AdminSettings`, `place/PlaceAdmin`, `moderation/ReportAdmin`, `checkin/CheckInModeration`, `feed/CommentModeration`.
  - `common/graphql/DenyByDefaultInstrumentation`.
  - `backend/src/main/resources/db/migration/V17__admin.sql` and `backend/src/main/resources/graphql/admin.graphqls`.
  - Tests: `backend/src/test/java/com/gezgin/admin/`, including `AdminAuthorizationIT`, `AdminAuditIT` and `AdminRaceIT`; `place/AdminPlaceIT` and `place/AdminPlaceRemoteIT`.
  - Docs: `docs/ops/ADMIN_API.md`; DATA_MODEL section 10 "Admin (V17, P6-01)"; API_CONTRACT sections 10 and 11; BUSINESS_RULES BR-2 (Min and Max).
- Verification (Coordinator runs):
  - Before review: `bash scripts/verify-all.sh` → PASS. Backend 1610; mobile 1561; codegen unchanged, because no mobile document uses an admin type.
  - After round 2: `bash scripts/verify-backend.sh` → PASS (1626 run, 0 failed, 0 errors, 0 skipped) and `bash scripts/api-smoke.sh` → PASS (49 steps).
  - Committed alone with a path-limited add while P6-03 runs. Nothing under `mobile/` changed.
- Tests changed on purpose:
  - `PrivacyEnumerationIT`: new admin kind. `Admin*` types may be reached only from `admin*` roots.
  - `IntegrationTestBase`: cleanup.
  - `PointsIT`: admin mutations are scanned again, with a five-entry allow-list.
  - `SchemaMappingTest`: the admin roots are pinned as exact lists, and the filter is removed from the BR-3.11 test.
  - `SettingsRegistryTest`: the bounds are compared with BR-2.
  - `AdminPlaceIT`: per-field freeze.
- Decisions: D-086 (narrows D-074 on `badge_count`; adds the BR-2 Min and Max columns) · Human to-do: none new (H-013 is referenced; H-014 concerns edited provider places)
- Follow-ups:
  - P6-02: the validation-error probing of admin names.
  - P6-04: an admin journey; a development clock control for the month rollover.
  - P6-05: a session cleanup must keep the rows the active-user statistic needs.

## 2026-11-30 00:33 — P6-03 — DONE
- Owner: mobile-dev · Fix rounds: 1 · Review: APPROVE (0 BLOCKER, 0 MAJOR, 7 MINOR, NOTEs). The MINOR findings:
  - a leftover old Turkish term;
  - checklist cells that claimed tests which did not exist;
  - a route-level accessibility audit that could pass without checking anything;
  - a source scan that accepted any prop spread;
  - the untested 10-page cap on the comment search;
  - an adopted account language that stuck to the next user;
  - an untokenized sheet animation, and two Turkish wordings.

  All were fixed in one round, together with four NOTEs (among them a real-router save-then-leave test). There was no second review: the changes are targeted, and each is pinned by a test.
- Summary: every route of DESIGN_SYSTEM §10.1 was checked against the PRD. §10.15 "Completeness checklist (P6-03)" has one line per route (41 signed-in, 6 signed-out) with the fixes F1–F14. Fixes:
  - `useLeaveGuard` is rebuilt on `usePreventRemove` (the old listener never fired on SDK 58).
  - A discard confirmation when closing a compose draft.
  - Swipe-to-dismiss for the bottom sheet, with `motion.sheetDrag` tokens.
  - A localized not-found screen.
  - Offline states in the search groups and on six screens, plus two more found by the review.
  - The account language is adopted on first sign-in.
  - A `CHECKIN_COMMENTED` notification scrolls to its comment.
  - A Turkish copy pass.
  - Placeholder screens and copy removed.
  - Faster router suites.
  - `format:check` in the gate.

  The review round also fixed duplicate comment-page requests and a reveal that did not re-run.
- Key paths: `mobile/src/features/system/use-leave-guard.ts`, `mobile/src/ui/components/bottom-sheet.tsx`, `mobile/app/+not-found.tsx`, `mobile/src/lib/i18n/language-preference.ts`, `mobile/src/features/social/comments-section.tsx`, `mobile/src/features/checkin/reveal-comment.ts`, `mobile/src/ui/a11y-source.test.ts`, `mobile/src/features/shell/route-map.test.tsx`, `mobile/src/locales/{tr,en}.json`, DESIGN_SYSTEM §7.3c, §9, §10.15
- Verification (Coordinator runs): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (118 suites, 1616 tests; i18n 1024 keys each; codegen OK; `format:check` clean; expo-doctor 20/20).
  - The first run failed only because expo-doctor's schema check timed out reaching the Expo API (`exp.host`, a network timeout). The doctor alone then passed, and the full gate passed on the rerun.
  - Committed alone with a path-limited add while the P6-02 fixes run. No backend file is included, and no schema file differs from HEAD.
- Tests changed on purpose (each judged by the review as not a weakening):
  - The `beforeRemove` mocks became `usePreventRemove` mocks, with a real-router test added.
  - The compose close test was split into the no-draft and draft cases.
  - `notificationHref` now expects `?commentId=`.
  - The screens-copy test pins title-only entries.
  - A params mock was added to the detail test.
- Process note: the worker staged a file deletion with `git rm --cached`. The Coordinator unstaged it before the P6-01 commit, and later briefs forbid any index-changing git command.
- Decisions: D-087 (refines D-043, D-053, D-058, D-070) · Human to-do: none
- Device QA: one block added to HANDOFF section 4 (bottom-sheet swipe, unsaved-changes guards, the comment scroll offset, screen readers, the largest font scale on 320 pt, account language, unknown links, the new Turkish copy, production dev routes).
- Follow-ups: STATE row P6-07 (the declined `Place.obtainableBadges` viewer state, which needs a contract addition, goes to HANDOFF section 7).

## 2026-11-30 01:38 — P6-02 — DONE
- Owner: coordinator (audit by reviewer, fixes by backend-dev) · Fix rounds: 2 · Review:
  - Audit: CHANGES_REQUIRED (0 BLOCKER, 1 MAJOR, 8 MINOR, 11 NOTE). The MAJOR: follows had no rate limit, although ARCHITECTURE §6 requires one. The MINORs: count-minus-list hint, unpinned fields of other types, schema names in anonymous validation errors, no fail-fast on a blank token secret, a weak bootstrap-admin password rule, per-row read amplification, the dev profile on all interfaces with published credentials, missing hardening tests.
  - Round 1 fixed the MAJOR and seven MINORs. MINOR-1 is accepted in BR-12.5.
  - Re-review: APPROVE, with 3 new MINORs (the LAN guard and a stored admin with the published password; no concurrency test for the follow limit; the dev branch of the error text untested). All three fixed in round 2. No third review: targeted changes, each pinned by a test.
- Summary:
  - Follows and requests are limited by the BR-2 key `follow.maxPerHour` (60; BR-12.2). Only real creations count; the answer is `RATE_LIMITED` with `retryAfterSeconds`, and the transaction rolls back.
  - Engine validation errors outside `dev` carry one generic text and no locations.
  - Startup fails on a blank token secret outside `dev` and `test`. The bootstrap admin password needs 12 characters and the BR-16.4 rule.
  - `User.socialLinks` and `Notification.challenge` are batched.
  - The `dev` profile binds loopback. A LAN bind is refused while a published credential is configured, or while a stored administrator still has the published password.
  - `PrivacyEnumerationIT` pins the fields of every non-admin type.
  - New schema-driven `PageBoundsIT` and `RealSchemaLimitsIT`.
  - TESTING §3 names every hardening test.
- Key paths:
  - `backend/src/main/java/com/gezgin/social/{SocialService,SocialGraph}.java`
  - `backend/src/main/java/com/gezgin/common/error/EngineErrorInterceptor.java`
  - `backend/src/main/java/com/gezgin/common/security/SecurityConfig.java`
  - `backend/src/main/java/com/gezgin/common/config/DevNetworkGuard.java`
  - `backend/src/main/java/com/gezgin/identity/AdminBootstrap.java`
  - `backend/src/main/java/com/gezgin/profile/ProfileController.java`, `backend/src/main/java/com/gezgin/gamification/ChallengeController.java`
  - Tests: `social/FollowRateLimitIT`, `social/BatchedResolversIT`, `admin/PageBoundsIT`, `common/graphql/RealSchemaLimitsIT`, `TokenSecretStartupTest`, `DevNetworkGuardTest`, `backend/src/test/resources/privacy/object-type-fields.txt`
  - Docs: BUSINESS_RULES BR-2, BR-12.2 and BR-12.5; TESTING §3; ARCHITECTURE §6 and §10; LOCAL_DEV (LAN section)
- Verification (Coordinator runs):
  - `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1660 run, 0 failed, 0 errors, 0 skipped; mobile 118 suites, 1616 tests).
  - `bash scripts/api-smoke.sh` → `API-SMOKE: PASS` (49 steps).
  - Secrets: the auditor scanned all 53 commits with `git log -p --all`, and the Coordinator's own scan found only test fixtures (fake push tokens, a credential-carrying link used to test its refusal). The only `.env` files are the two `.env.example` placeholders.
- Tests changed on purpose:
  - `SettingsRegistryTest` expects 24 keys.
  - `ErrorMappingIT`'s syntax case expects empty `locations`, the new contract; stronger assertions were added.
  - `GezginPropertiesTest` covers the new property.
  - `SharedPostgres` raises `max_connections` to 400: each cached Spring context keeps a pool, and the new statement-counting context reached the default of 100. The re-review judged this legitimate.
- Process note: the fix worker left two `tail -f` watchers. The Coordinator stopped the agent, which ended the shells. Two orphaned `tail.exe` processes remain (PIDs 89692 and 72848). Ending them was refused by the permission classifier; they are reported to the owner.
- Decisions: D-088 · Human to-do: none new
- Follow-ups:
  - P6-05: the production profile supplies `GEZGIN_TOKEN_SECRET`; a dependency advisory audit once a network is available.
  - P6-06: override the dev admin password and token key before a LAN bind.
  - P6-07: the accepted residuals go to HANDOFF section 7.

## 2026-11-30 02:27 — P6-04 — DONE
- Owner: coordinator (journey, dev clock control and mobile-document runner by backend-dev) · Fix rounds: 0 · Review: none. The Coordinator checked the security-relevant parts: the `/dev/**` rule is registered only in `dev`, the controllers are `@Profile("dev")`, and the system clock bean is `@Profile("!dev")`.
- Summary:
  - A development-only clock control (`DevClock`, `/dev/clock`, `/dev/jobs/run`, `ADMIN` only).
  - Five new smoke modules on the main database:
    - Phase 6: account, settings, push tokens, static pages, feedback, deletion.
    - Phase 7: explore, the city page, places, the visit map.
    - Phase 8: the admin operations, with the audit log compared exactly against the writes.
    - Phase 9: all 77 mobile documents, read from the generated files.
  - Phase 10 runs on a throwaway database and a second backend:
    - ADM-9 badge and challenge creation;
    - five ranked users with a tie;
    - tokens expiring after the jump;
    - a jump inside the grace period, then past it: the archive frozen, three winner badges and `MONTHLY_CHAMPION` notifications;
    - the new month at 0 with totals kept;
    - a late deletion leaving the archive unchanged.
  - The journey found no backend defect and no mobile document problem.
- Key paths:
  - `backend/src/main/java/com/gezgin/common/dev/`, `backend/src/main/java/com/gezgin/gamification/DevJobsController.java`, `common/security/{SecurityConfig,ApiAccessDeniedHandler}.java`
  - `scripts/api-smoke.sh`, `scripts/smoke/{run,lib,mobile-docs}.mjs`, `scripts/smoke/phase6..phase10-*.mjs`
  - TESTING §1.4 and §7; LOCAL_DEV "Development clock control"; API_CONTRACT §11
- Verification (Coordinator runs):
  - `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1674 run / 0 failed; mobile 118 suites, 1616 tests).
  - `bash scripts/api-smoke.sh --reset` → `API-SMOKE: PASS` (STEPS main 80, timetravel 7; `MOBILE-DOCUMENTS: 77 of 77 executed`).
  - `bash scripts/api-smoke.sh` without reset → `API-SMOKE: PASS`, the same counts.
  - Nothing was left running.
- Tests changed on purpose: `PrivacyEnumerationIT` gained one assertion that no `/dev` path exists outside `dev`. No smoke assertion was removed or relaxed.
- Decisions: D-089 · Human to-do: none
- Follow-ups: STATE row P6-05 (the deployment guide states that `dev` is never activated in production).

## 2026-11-30 03:18 — P6-06 — DONE
- Owner: mobile-dev · Fix rounds: 0 · Review: none
- Summary:
  - build profiles in `mobile/eas.json` (configuration only);
  - an environment-driven `app.config.ts` (Maps keys, `EAS_PROJECT_ID`, `GOOGLE_SERVICES_JSON`, `APP_ENV`);
  - permission texts in Turkish and English, with the unused permissions removed;
  - a complete brand asset set from the design system, produced by a reproducible script with SVG sources (no Expo template image left);
  - `docs/ops/MOBILE_RUN.md` (twelve sections: prerequisites, Android, iOS, EAS cloud builds, backend addressing including the LAN case of D-088, keys and push credentials, test accounts and the dev clock, app identity, device QA, troubleshooting, known limitations);
  - DESIGN_SYSTEM §8.6.
- Key paths: `mobile/eas.json`, `mobile/app.config.ts`, `mobile/locales/{tr,en}.json`, `mobile/scripts/brand-assets.cjs`, `mobile/assets/{brand,images}/`, `mobile/src/lib/build-config.test.ts`, `docs/ops/MOBILE_RUN.md`, DESIGN_SYSTEM §8.6
- Verification (Coordinator run): `bash scripts/verify-mobile.sh` → `VERIFY-MOBILE: PASS` (119 suites, 1638 tests; i18n 1024 keys each; codegen OK; expo-doctor 20/20). No `android/` or `ios/` folder remains.
- Prebuild check (worker), in a git-ignored folder under `.tmp/`:
  - Android `expo prebuild --no-install` finished.
  - iOS finished only with Expo's Windows platform check bypassed (generated files and config plugins validated, no Xcode build).
  - An Android prebuild with `node_modules` inside the project folder stalls on Windows (a path walk over `node_modules`). MOBILE_RUN documents it.
- Committed alone with a path-limited add while P6-05 runs. No backend file is included.
- Tests changed on purpose: `native-colors.test.ts` expects the `primary` adaptive-icon background (a design decision, D-090) and is stricter than before.
- Decisions: D-090 · Human to-do: H-002, H-003, H-004, H-005, H-008 and H-010 point to their MOBILE_RUN sections (the backend parts of H-003 and H-004 follow with P6-05).
- Device QA: one block added to HANDOFF section 4 (icons and themed icons, splash, permission dialogs in both languages, the merged Android manifest, the push icon, names and language picker, plain-HTTP reachability, following MOBILE_RUN end to end). The stale "template placeholder" note in the Phase 0 block is corrected.
- Follow-ups: the LOCAL_DEV link to MOBILE_RUN is added with P6-05, which owns that file now.

## 2026-11-30 03:45 — P6-05 — DONE
- Owner: backend-dev · Fix rounds: 0 · Review: none
- Summary:
  - The production image (`backend/Dockerfile`, non-root, health check).
  - The `prod` profile with a fail-fast check of every required and unsafe value.
  - A production-like Compose example with placeholder env (`infra/docker-compose.prod-example.yml`, `infra/prod.env.example`).
  - The Google Cloud Storage media adapter (`GcsMediaStorage`), switched on by configuration.
  - The Expo push receipts poll (V18 `push_receipt`, `PushReceiptService`, `PushReceiptJob`).
  - `docs/ops/DEPLOYMENT.md`: variable reference, Flyway, backups, proxy, scaling, enabling and verifying each production adapter, the administrator and secrets, the dependency audit, a first-deployment checklist.
- Key paths: `backend/Dockerfile`, `backend/docker/healthcheck.sh`, `backend/src/main/resources/application-prod.yml`, `backend/src/main/java/com/gezgin/common/config/{ProductionGuard,ProductionEnvironmentCheck}.java`, `backend/src/main/java/com/gezgin/media/GcsMediaStorage.java`, `backend/src/main/java/com/gezgin/notification/{PushReceiptService,PushReceiptJob}.java`, `V18__push_receipt.sql`, `infra/docker-compose.prod-example.yml`, `docs/ops/DEPLOYMENT.md`
- Verification (Coordinator runs):
  - `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS` (backend 1703 run / 0 failed; mobile 119 suites, 1638 tests).
  - `bash scripts/api-smoke.sh` → `API-SMOKE: PASS` (87 steps; 77 of 77 mobile documents).
  - `docker build -t gezgin-backend:0.1.0 backend` → built (715 MB).
  - `docker compose -f infra/docker-compose.prod-example.yml --env-file <throwaway placeholder file outside the repository> up -d` started:
    - both containers healthy, Flyway applied 18 migrations, `/actuator/health` answered `{"status":"UP"}`, `/dev/clock` answered 401;
    - then `down -v` and the image removed; no container, volume, network or env file is left.
  - `up --build` stopped with a Compose Bake entitlement error on Windows. DEPLOYMENT §1 documents building first, or `COMPOSE_BAKE=false`.
- Tests changed on purpose:
  - `ExpoPushSenderTest` expectations now also assert the ticket ids (stronger).
  - Two test constructors use the new `Storage.local(dir)` factory.
- Process note: the worker left four `until grep … ; do sleep 15; done` polling loops. Stopping the agent's task ended them; nothing else remained.
- Decisions: D-091 · Human to-do: H-001, H-003, H-004, H-006, H-007, H-009 and H-013 now name their exact variables and DEPLOYMENT sections.
- Follow-ups (recorded for the handoff):
  - a shared rate-limit store before running more than one instance;
  - an optional script to copy local media into the bucket;
  - a dependency or image audit once online.

## 2026-11-30 04:59 — P6-07 — DONE
- Owner: coordinator (trace by two reviewers in parallel; fixes by backend-dev and mobile-dev in parallel; final review by reviewer) · Fix rounds: 1 · Review: the trace (two reviewers), then a final review: APPROVE (0 BLOCKER, 0 MAJOR, 7 MINOR, all fixed in a short follow-up round)
- Requirement trace: all 203 PRD ids, in two parts (98 and 105). First result: 195 IMPLEMENTED, 8 PARTIAL, 0 NOT DONE.
- Fixed in this task (D-092):
  - ABU-2: category radius classes (V19); both BR-2 radius settings now decide the radius at runtime. Before, they were editable but had no effect.
  - FEED-2 and CMT-2: `@username`, and the exact date and time on feed cards.
  - FEED-8: a discover card while the viewer follows nobody.
  - UX-3: a once-per-device celebration of monthly winner badges.
  - EXP-7: a test that reads never record a visit.
- Final result: 200 IMPLEMENTED, 3 PARTIAL (PLC-1 place photos, SET-1 email change, HMT-3 province artwork; each with its reason and a HUMAN_TODO or next-step entry), 0 NOT DONE.
- Handoff: `docs/plan/HANDOFF.md` written in full from its template.
  - summary and final state;
  - how to run it;
  - what the owner must provide, H-001 to H-015 (H-015 new: optional place photos);
  - the device QA checklist, 179 checks across 24 task blocks with a flow table;
  - unverified areas, with exact steps for every TESTING §5 row;
  - the 203-row requirement trace;
  - known issues, including the accepted audit residuals;
  - decisions worth reviewing;
  - suggested next steps.
- BUSINESS_RULES BR-2 and SEED_CATALOG §1 now describe the radius classes.
- Verification (Coordinator runs):
  - `bash scripts/verify-all.sh` on the final code: backend 1709 run / 0 failed; mobile 120 suites, 1698 tests (after the follow-up round). `expo-doctor`'s network-only schema check timed out once, and the doctor alone then passed 20/20 (noted in HANDOFF section 7).
  - After the final commit: `bash scripts/verify-all.sh`, `bash scripts/api-smoke.sh`, `bash scripts/status.sh` and `git status --porcelain` were run once more (recorded in the conversation).
- Decisions: D-092 · Human to-do: H-015 added.
- Run summary: 58 of 58 roadmap tasks done, none blocked or skipped; decisions D-001 to D-092.
