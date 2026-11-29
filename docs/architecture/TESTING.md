# Testing and Verification

> **Status: BASELINE → LIVING.** The gates and the Definition of Done are binding. Commands
> are finalized in P0-04 to P0-06 and kept current here and in `CLAUDE.md`.

Nobody will look at this app on a device during the run, and nobody will answer questions.
Automated verification is therefore the only evidence that work is correct. A task whose
gate does not pass is not done, whatever the report says.

---

## 1. Gates

Each gate is a single command that exits non-zero on any failure. Scripts live in
`scripts/` and run in Git Bash.

### 1.1 Backend gate — `bash scripts/verify-backend.sh`

Runs the Gradle `check` lifecycle in `backend/`:

- compilation with warnings reviewed;
- unit tests (pure domain rules, no Spring context);
- integration tests against a real PostgreSQL started by Testcontainers (migrations applied
  from scratch, GraphQL operations executed over HTTP with real security);
- a test that the application context starts and every schema field is mapped;
- any static checks the team adopts (formatting, module-boundary rules).

If Testcontainers cannot reach Docker on this machine, fall back to a dedicated test
database in the Compose stack, record the decision, and keep tests isolated and repeatable.

### 1.2 Mobile gate — `bash scripts/verify-mobile.sh`

Runs in `mobile/`, in this order:

1. `typecheck` — TypeScript with no errors;
2. `lint` — ESLint with no errors (includes the no-raw-style-values rule);
3. `format:check` — Prettier finds no unformatted hand-written file (generated code and build
   output are excluded by `.prettierignore`; added in P6-03, D-087);
4. `test` — Jest unit and component tests;
5. `codegen:check` — generated GraphQL code matches the backend schema (API_CONTRACT §9);
6. `i18n:check` — Turkish and English key sets are identical;
7. `doctor` — `expo-doctor` reports no blocking problem;
8. `bundle:check` — a production JavaScript bundle is produced for Android and for iOS
   (catches unresolved imports and bundler configuration errors without a device).

The exact non-interactive commands for steps 7 and 8 are taken from current Expo
documentation or the Expo skills when P0-05 is implemented.

### 1.3 Full gate — `bash scripts/verify-all.sh`

Runs both gates. Its **last output line** is exactly `VERIFY-ALL: PASS` on success or
`VERIFY-ALL: FAIL` otherwise, and the exit code matches. The Coordinator runs it before
every commit that closes a task and at every phase gate.

### 1.4 API smoke — `bash scripts/api-smoke.sh` (from P2-GATE on)

Starts the Compose services and the backend with the development profile, then runs a
scripted user journey through the public API using the mobile app's own generated documents
or equivalent requests, and stops everything afterwards. It grows with each phase:
register → verify (code read from the mail catcher or a development-only hook) → sign in →
edit profile → check in at a seeded landmark → feed → like → comment → follow flows →
points, badge and challenge results → leaderboard → statistics → deletion reversal (the Phase 5 journey, section 7), then the rest of the product: the whole account lifecycle and settings, explore and the city page, the admin API, and every GraphQL document of the mobile app (P6-04, the full journey in section 7). The month rollover needs the development clock control and a close is permanent, so it runs on a **throwaway database** (`gezgin_e2e`, created in the Compose PostgreSQL and dropped afterwards) with a **second backend** on a free loopback port. Every assertion must hold with and without `--reset`: users are fresh and the leaderboards are read in a way that ignores earlier runs. Last line `API-SMOKE: PASS` or `API-SMOKE: FAIL`.

## 2. Definition of Done (every task)

A task may be marked `DONE` only when all of these are true:

1. Every acceptance criterion in the roadmap entry is met.
2. New behavior has tests; business rules cite their rule id (for example `BR-4.4`) in the test name or a comment.
3. The relevant gate passes — run by the Coordinator, not only by the worker.
4. No dead ends: no placeholder buttons, no `TODO` left in delivered code, no disabled tests.
   Anything deliberately deferred is recorded in `STATE.md` notes and in a follow-up task.
5. Documentation touched by the change is updated in the same commit (ARCHITECTURE,
   DATA_MODEL, API_CONTRACT, DESIGN_SYSTEM, ops docs).
6. Review findings of severity `BLOCKER` and `MAJOR` are fixed (for tasks marked "Review: required").
7. The work is committed with the task id in the message, and `STATE.md` and
   `PROGRESS_LOG.md` are updated.

## 3. Mandatory backend test catalog

These scenarios must exist as automated tests by the end of the listed task. Add more freely.

**Identity (P2-02)**
- Registration creates account, profile and zeroed stats atomically, exactly once (BR-16.5); duplicates rejected (BR-16.2, BR-16.3).
- Verification code: correct, wrong, expired, too many attempts, resend cooldown (BR-16.6).
- Sign-in blocked before verification; refresh rotation; reuse of an old refresh token revokes the family (BR-16.8).
- Password reset revokes other sessions (BR-16.10). Account deletion removes everything listed in DATA_MODEL §9.

**Check-in (P3-03)**
- Each validation step BR-3.1 to BR-3.10 with boundary values (exactly at the radius, just outside).
- Idempotent replay returns the same result and creates nothing (BR-3.2).
- Cooldown and implausible travel produce saved but non-eligible check-ins.
- Edit and delete permissions (BR-6.1); deleted check-ins vanish from reads but count for cooldown (BR-6.2).
- Device position never appears in any response (BR-3.11).

**Privacy and social (P4-02, P4-03)**
- The full visibility matrix BR-12.7: every data row × every relationship column.
- Private content unreachable through every query that could expose it: profile, check-in
  by id, lists, feed, place check-ins, likers, comments, search, map, statistics, badges (PRV-4, PRV-5).
- Follow, request, accept, reject, cancel, unfollow, self-follow, duplicates (BR-12.2 to BR-12.5).
- Privacy switch effects (BR-12.6). Blocking effects in both directions (BR-12.9).
- Likes: uniqueness, counts, no self-notification (BR-14.1, BR-14.2). Comments: empty, too long, rate limit, delete rights (BR-14.3 to BR-14.5).

**Points (P5-02)**
- Each award in BR-4.4 alone and combined; nothing for non-eligible check-ins.
- Ledger uniqueness under concurrent duplicate requests (BR-4.3, BR-22.4).
- Reversal on delete, including first-visit bonuses and the finalized-month rule (BR-6.3, BR-6.4).
- Totals always equal the sum of the ledger.

**Badges (P5-03)**
- Each rule type earns at the threshold and not before; earned once only (BR-7.3 to BR-7.5).
- Landmark zone boundaries; city badge on first visit; progress values (BR-7.6).
- Badges survive check-in deletion (BR-6.5). Exactly 50 collection badges are seeded.
- Landmark and city badges are not earned by a check-in flagged `MOCKED_LOCATION` or `IMPLAUSIBLE_TRAVEL`, also not retroactively; a `SAME_PLACE_COOLDOWN` check-in still earns them (BR-7.4, D-080).

**Challenges (P5-04)**
- Each rule type; hour windows that wrap midnight; consecutive days versus same-day check-ins (CHL-5).
- Completion exactly once with reward (BR-9.4); expiry (BR-9.5); listing sections (BR-9.6).
- Instance generation is idempotent and catches up at startup (BR-9.1).
- Recompute after check-in deletion (BR-6.6).

**Leaderboards and monthly close (P5-05)**
- All four views; friends scope; tie-break order (BR-10.4); viewer row (BR-10.6); exclusions (BR-10.7).
- Month rollover with a controlled clock; close is idempotent; winners get badges once; catch-up for missed months (BR-11).
- Ranks are dense over the rows the viewer can see, and nothing about a block can be read from them; the default page size is the BR-2 setting (D-083).
- An award or reversal racing the close, through the ledger and through a real check-in, in both orders: the monthly rows always equal the ledger, a late award changes no closed month, and nothing deadlocks (D-083).

**Statistics (P5-06)**
- Each BR-21.1 figure; total check-ins versus unique places (STA-2); the figures equal the profile counters (BR-21.2, D-084).
- The streak across month and year boundaries and at app-timezone midnight; deletions split a run.
- The 81-province progress; ties for the most visited place and city; category ordering.
- Privacy: null when hidden, `NOT_FOUND` when blocked or suspended, always the viewer's own (BR-12.7).

**Admin and hardening (P6-01, P6-02)**
- Every admin operation rejects non-admins and writes an audit row. *Implemented in P6-01:* `AdminAuthorizationIT` enumerates every `admin*` Query and Mutation field from the runtime schema (no hand-kept list) and proves
  anonymous (`UNAUTHENTICATED`), a user (`FORBIDDEN`) and an administrator (not refused) for each, plus the role being the account's (a token claiming `ADMIN` for a user, a demoted, suspended or signed-out administrator).
  `AdminAuditIT` keeps a scenario for every admin mutation of the schema (the test fails when a new mutation has none) and proves exactly one row each, no row for a read or a refused write, no personal data in the documents,
  the append-only trigger, the same-transaction rule (a failing audit insert rolls the write back), the clearing on account deletion and the filtered, paged read. `PrivacyEnumerationIT` has the admin kind: every type named
  `Admin...` is reachable only from roots named `admin...` and those reach only admin types.
- ADM-9: `AdminBadgesIT` and `AdminChallengesIT` create a badge, a challenge template and a one-off instance through the API and then make a real check-in in the same running application: the badge is earned and the challenge
  advances, with no restart and no cache reset by the test. Validation uses the engine's parsers for every BR-7.3 and BR-9.3 type (`AdminBadgesIT`, `AdminChallengesIT`).
- Suspension (`AdminUsersIT`): sessions and push tokens revoked, the old token and the refresh token refused, sign-in `ACCOUNT_SUSPENDED`, the user invisible in profile, search, feed, check-in read and both leaderboards, visible
  again after unsuspension with the follow intact; an administrator cannot be suspended. Content removal (`AdminModerationIT`): the effects equal an owner's deletion (two identical users, one deleted by the owner and one by the
  administrator, every counter, ledger line, visit, badge and media row compared), comment and photo removal, resolving the open reports in the same operation. Reports, flagged check-ins, feedback, the archive and the
  statistics (`AdminModerationIT`, `AdminStatsIT`: a controlled dataset with exact figures and the `EXPLAIN` of every period and list statement). Configuration and point rules (`AdminConfigIT`: the registry listed, bounds and
  unknown keys refused, `explore.previewSize`, `report.maxPerHour` and `leaderboard.pageSize` effective on the next request, never retroactive points). Places (`AdminPlaceIT`: an edit survives a provider refresh, hidden places).
  Races: `AdminConcurrencyIT` (two administrators resolving one report, creating badges and the same code at once) and `AdminRaceIT`, which forces each interleaving without a sleep (`CheckInTransactionGate` holds a real check-in open, or a test transaction holds the row a deletion or another writer would hold, and the test waits, bounded, until the admin request is really blocked): a badge deactivated while a check-in holds an uncommitted earn, before it, and while the check-in has read the badge but not yet earned it (the holder counter equals the active collection badges held each time); the holder update against an account deletion; a suspension against an in-flight check-in; unsuspension revoking a surviving session; content removal against the owner's deletion; a one-off instance against the generation. `AdminPlaceRemoteIT` uses the fake remote provider for hidden places and the per-field freeze.
- Query depth and complexity limits; rate limits; a non-admin cannot change points by any operation (ABU-8).
  *Implemented in P6-02:*
  - Limits against the real schema: `RealSchemaLimitsIT`.
    - It pins the configured depth 15, complexity 500 and 10 root fields.
    - 10 root fields pass and 11 are rejected, also through a fragment.
    - Complexity 500 passes and 501 is rejected, on the real roots `ping` and `appInfo`.
    - Depth 15 passes and 16 is rejected, through the real `__type` / `ofType` chain.
    - The real, non-probe schema has no type cycle, and its longest field chain is within the depth limit.
    - `ErrorMappingIT` keeps the `tree` probe cases.
  - Rate limits: `RateLimiterTest`, `RateLimiterFamiliesIT` and the per-feature suites cover the in-memory limiter.
    - `FollowRateLimitIT` covers `follow.maxPerHour` (BR-12.2): the limit with `retryAfterSeconds`, a limit of 0, and the setting read at runtime.
    - Only a real creation counts. A repeat, a self-follow, and a blocked, unknown or suspended target do not.
  - Bounded pages: `PageBoundsIT` reads the live schema.
    - Every Query field with `first` or `limit` rejects 0, -1, the bound plus 1 and `Integer.MAX_VALUE` with `VALIDATION_FAILED` on that argument, and accepts the bound: 50, or 200 for the admin archive.
    - `City.places`, the only nested paged field, has its own case. A new nested paged field fails the test.
  - Error texts: `ErrorMappingIT` proves that engine rejections reveal no type, field or argument name or value. It covers an anonymous `{ adminUsers { x } }`, an unknown argument, an unknown field and an uncoercible variable. Each answer has the generic message and no locations, and never contains "did you mean".
  - Startup and dev-profile guards:
    - A blank token secret fails startup outside `dev` and `test` (`TokenSecretStartupTest`).
    - The administrator password rule is tested in `AdminBootstrapIT`.
    - The `dev` profile binds loopback and refuses a LAN bind while the published credentials are in use (`DevNetworkGuardTest`, `DevProfileIT`).
  - Performance: `BatchedResolversIT` uses the JDBC statement counter. A page of N users (`User.socialLinks`) or N notifications (`Notification.challenge`) costs a constant number of statements.
  - Privacy: `PrivacyEnumerationIT` also pins the field set of every non-admin object type.
  - ABU-8: `PointsIT` scans the schema for any operation that can change points, with an explicit admin allow-list.

## 4. Mobile testing expectations

- **Logic first:** hooks, formatters, validators, the API client (token attach, refresh
  once, sign-out on failure), error-code mapping, image constraints, clustering.
- **Components:** each shared component renders its variants and states; accessibility labels present.
- **Screens:** each screen renders loading, empty, error and loaded states from mocked API
  data; primary actions call the right mutation with the right variables.
- **Guards:** no raw style values outside the theme; no missing translation keys.
- Tests never need a device, network or real backend.

## 5. What cannot be verified in this run

| Area | Why | Mitigation |
|---|---|---|
| Actual rendering and layout | No device | Conventional layouts, component tests, bundle check, device QA checklist in HANDOFF |
| Native modules (maps, camera, location, notifications, secure store) | No device | Use Expo-supported modules only; follow the Expo skills exactly; wrap each behind a small module with a mockable interface |
| Google Maps and Places | No keys | Provider port with local adapter; adapter unit tests; HUMAN_TODO |
| Push delivery | No credentials, no device | Port with logging adapter; HUMAN_TODO |
| Email delivery to real inboxes | No SMTP credentials | Dev mail catcher; HUMAN_TODO |
| App store builds | No accounts | Build configuration prepared and documented only |

Every row must appear in the final handoff with exact steps for the owner.

## 6. Conventions

- Tests control time through the injected clock; no sleeping, no dependence on the wall clock or the machine timezone.
- Tests create their own data through builders or fixtures; no reliance on demo seed data.
- A failing test is fixed or the code is fixed. Tests are never deleted, skipped or weakened to get a gate green.
- Flaky tests are treated as bugs and fixed at the cause.
- Long-running processes started for checks (backend, bundler, containers started by scripts)
  are stopped before the task ends.

## 7. Current commands

*(Filled in by P0-04 to P0-06 and kept current.)*

| Purpose | Command | Notes |
|---|---|---|
| Backend gate (§1.1) | `bash scripts/verify-backend.sh` | `./gradlew cleanTest check` in `backend/`; tests always re-run; needs Docker (Testcontainers, `postgres:18.7-trixie`), not the Compose stack. Prints a test summary; last line `VERIFY-BACKEND: PASS` / `FAIL`. |
| Mobile gate (§1.2) | `bash scripts/verify-mobile.sh` | `npm ci` when `node_modules` is missing or older than `package-lock.json`, then `npm run verify` in `mobile/` (typecheck → lint → format:check → test → codegen:check → i18n:check → doctor → bundle:check). Last line `VERIFY-MOBILE: PASS` / `FAIL`. |
| Full gate (§1.3) | `bash scripts/verify-all.sh` | Runs both gates (always both); last line exactly `VERIFY-ALL: PASS` / `VERIFY-ALL: FAIL`, exit code matches. About 1.5 minutes at the end of Phase 0, about 2 minutes at the end of Phase 1. |
| API smoke (§1.4) | `bash scripts/api-smoke.sh [--reset]` | Starts the Compose stack, builds and runs the backend jar with the `dev` profile (port 58080, or a free port when Windows reserves it), runs the journey in `scripts/smoke/` (one module per phase, earlier steps kept; the runner stops at the first failing step and names it), then always stops the backend and the stack. `--reset` starts from a fresh database. Phase 2 journey: register → verify with the code read from Mailpit → sign in → refresh with rotation, replay rejection and family revocation → update profile and hometown → avatar upload, attach, authenticated download and 401 without a token → sign out of one session while another stays valid. Phase 3 journey (fresh sign-in): categories and `checkInRules` → nearby and text search at the seeded Sultanahmet landmark → check-in with a photo (the raw response never contains the device position, BR-3.11) → idempotent replay → `TOO_FAR_FROM_PLACE` and `LOCATION_INACCURATE` details → same-place cooldown saved without scoring → visit count, visited places and regions → caption edit and token-gated photo → delete (photo and replay gone, D-060) until the map and journal are empty. Phase 4 journey (three users: A public, B follower, C private): follow a public account (FOLLOWING, counts, NEW_FOLLOWER) → follow request on a private account (REQUESTED, incoming requests, FOLLOW_REQUEST for C only) → a privacy probe that must be refused before the acceptance (`userCheckIns` empty with `isContentHidden`, `checkIn` NOT_FOUND, photo URL refused, no feed entry, like refused) and succeed after `acceptFollowRequest` (FOLLOW_REQUEST_ACCEPTED) → home feeds → like and comment with CHECKIN_LIKED and CHECKIN_COMMENTED (none for the author's own comment) → notification order, unread count and `markAllNotificationsRead` → `searchUsers` by folded Turkish names and `searchCities` → `reportContent` twice (`alreadyReported`) → `blockUser` (NOT_FOUND, `blockedUsers`, `unblockUser` answers like an unknown id, D-066) and `unblockUser`. Phase 5 journey (four fresh users: A the viewer, Q and R public friends of A, P private; each has at most two scoring check-ins, so no time-of-day challenge completes and the totals do not depend on the hour; the progress of the time-dependent challenges is predicted from the check-in times, `gamification-model.mjs`): the first check-in of the Phase 3 user earns exactly 180 base points, three badges (`LM_SULTANAHMET`, `CITY_ISTANBUL`, `ACH_FIRST_STEP`, one `BADGE_STANDARD` line of 150) and completes `BADGE_COMPLETION` (150), 480 in all, the cooldown check-in nothing (BR-1.5), and a replay shows the same lists; then every result of the four users is compared with the model line by line (points lines, new badges, completed and progressed challenges) → `pointHistory` groups per check-in and `totalPoints` / `monthlyPoints` equal in the ledger, `user`, `userStatistics` and the viewer entry of both leaderboard periods → `badgeCollection` (the 50 badges in catalog order, earned ones with `earnedAt`, count-badge progress) and `badge(id)` detail (condition, related place and city) → the same collection and detail of the private user seen by a stranger (`isContentHidden`, nothing earned) → `challenges` ACTIVE (eleven, with exact progress), COMPLETED (reward in the ledger) and PAST (empty) plus the award notifications → `FRIENDS` order and ranks and `GLOBAL` relative order (paged, independent of earlier runs) for `THIS_MONTH` and `ALL_TIME`, the private user as a row without badge → `userStatistics` (counts, most visited place and city, streak, categories, provinces including 34; null for the private user) → deletion of the cooldown check-in (nothing changes) and of a scoring one (three `REVERSAL` lines, lower totals, the leaderboard order flips, badges and the completed challenge stay, active progress recounted) → cleanup (only badge and challenge rewards remain, BR-6.5, BR-6.6). Phase 3 and Phase 4 assertions that said "empty before Phase 5" now state the exact Phase 5 values. **Phases 6 to 10 (P6-04).** Phase 6 (two users): registration rules, login before verification, wrong code, resend cooldown, password reset (identical answer, sessions revoked) and change (other sessions revoked), profile edits with avatar and cover, privacy, hometown, social links, language (`Accept-Language` and the stored one), notification preferences, push tokens, static pages in both languages, feedback, account deletion. Phase 7 (three users): `exploreSections` and `exploreSection` (distance order, preview size, paging, no section without a position), folded city search, city page and place groups, place reads, `placeCheckIns` and `userCheckIns` by place under the visibility policy, the visit map. Phase 8 (the development administrator): access control, `adminUsers`, suspension with invisibility through `user`, feeds, search and sign-in, configuration and point-rule edits effective at once and restored, a place and a category edited and restored, badge and template edits, reports and their resolution, removal of a comment, a photo and a check-in with reversal, the flagged list, feedback, usage statistics for the window of the phase, the audit log compared with the exact list of the writes. Phase 9: every operation of `mobile/src/graphql/gql.ts` (77 operations, read from the generated files by `mobile-docs.mjs`, fragments appended) executed with real variables, no error allowed, `Logout` and `DeleteAccount` last with their own users; the last step fails when an operation was not executed and prints `MOBILE-DOCUMENTS: 77 of 77 executed`. Stage `main` (Phases 2 to 9) has 80 steps. **Stage `timetravel` (Phase 10, 7 steps, the throwaway backend):** the clock control matrix (401, 403, 200), the clock set to the 10th of the month at noon Istanbul time (no dependence on the hour or on a month boundary), a badge and a challenge template created through the admin API and earned by the next check-in (ADM-9) and switched off, five ranked users with a tie broken by the earlier change (BR-10.4), a jump into the grace period (tokens expire, the next month's twelve instances, nothing closed), a jump past it (`closedMonths` = the month, `adminClosedMonths`, the frozen `adminMonthlyLeaderboard`, three winner badges, three `MONTHLY_CHAMPION` notifications, none for ranks 4 and 5), the new month at 0 with the totals kept and twelve active challenges, a late action (deleting a check-in of the closed month: reversal in the total, archive and badges unchanged, D-083), and a check-in of the new month scoring for it only. 87 steps in all. `api-smoke.sh` raises the per-address registration and code limits for its two backends only (1000, the real limits are proved by the backend tests). `SMOKE_SABOTAGE=1` proves the fail path. Logs in `.tmp/api-smoke/` (git-ignored). Last line `API-SMOKE: PASS` / `FAIL`, exit code matches. About 4 to 5 minutes, the jar build included (D-055). |
| Targeted backend tests | `cd backend && ./gradlew test --tests '<class or pattern>'` | For iteration; the gate still runs before commit. |
| Targeted mobile checks | `cd mobile && npx jest <path>` or `npm run <typecheck\|lint\|format:check\|test\|codegen:check\|i18n:check\|doctor\|bundle:check>` | For iteration. |
| Mobile code generation | `cd mobile && npm run codegen` | Reads `backend/src/main/resources/graphql/**/*.graphqls`, writes the committed `mobile/src/graphql/`. |
| Local services | `bash scripts/dev-up.sh` / `bash scripts/dev-down.sh [--reset]` | PostgreSQL 127.0.0.1:55432, Mailpit SMTP 51025 and UI/API 58025. |
| Backend locally | `bash scripts/backend-run.sh` | `dev` profile on http://127.0.0.1:58080 (needs the local services). |

Test infrastructure facts: backend integration tests extend
`backend/src/test/java/com/gezgin/support/IntegrationTestBase.java` (random port, real HTTP,
shared Testcontainers database, mutable test clock reset per test); test-only GraphQL fields
live in `backend/src/test/resources/graphql-test/` behind the `probe` profile. Mobile tests use
`jest-expo` with React Native Testing Library 14 (`await render(...)`) and Apollo's `MockLink`;
`mobile/jest.setup.js` mocks NetInfo and `mobile/jest.resolver.js` lets Reanimated and worklets
run their JavaScript implementations (no Reanimated mock). Navigation tests use
`renderRouter` from `expo-router/testing-library`; component tests share
`mobile/src/ui/components/test-utils.tsx`. Native capabilities are injected through small
interfaces (`TokenStore`, `Connectivity`, permission helpers, image picker and processor
ports, haptics), so tests never touch a device API. GraphQL documents created only for tests
use `parse()` instead of `gql`, because code generation validates every `gql` document under
`src/` against the schema. Design rules are tests too: WCAG contrast pairs, doc-to-code token
tables and the `gezgin/no-raw-style-values` RuleTester suites.

Test determinism rules learned in Phase 2 (both caused real failures):
- **Transient states** (loading, submitting, busy, skeleton) are asserted while the mocked
  request is held by a controllable link or deferred promise that the test releases
  explicitly — never by a `MockLink` `delay` or a real-time wait, which races on a loaded
  machine (see `mobile/src/features/system/system-status-screen.test.tsx`).
- **`renderRouter`** gets an absolute app directory built from `__dirname`
  (`path.resolve(__dirname, '../../../app')`), because a relative path is resolved against
  the shell's working directory and a lower-case drive letter (`c:` versus `C:`) on Windows
  loads a second copy of React.
- Backend integration tests that need an authenticated user use `createSignedInUser()` from
  `IntegrationTestBase` (a real account with a live session); a token without a live
  session is rejected by design (D-047). The rate limiter and the in-memory mailbox are
  reset before every test.

Test infrastructure added in Phase 3:
- Backend: `IntegrationTestBase` also deletes every non-seed place between tests (the 25
  `SEED` landmarks stay). Check-in integration tests extend
  `backend/src/test/java/com/gezgin/checkin/CheckInTestBase.java` (positions at a chosen
  distance, direct inserts for history, counter recount `assertCountersMatchTheCheckIns`).
  `testsupport/RecordingCheckInEvents.java` records and can shape the in-transaction check-in
  events, so the Phase 5 listener contract is tested before Phase 5 exists. `VisitMapIT` counts
  JDBC statements through a test-only `DataSource` proxy to prove a constant statement count
  (no N+1); classes that import it get their own Spring context. Concurrency tests use real
  parallel requests and were sabotage-checked (removing the lock makes them fail).
  `GeoSqlAgreementIT` proves the SQL distance equals the Java helper.
- Mobile: `jest.setup.js` mocks `react-native-maps` globally (a plain view and marker; the last
  map's props and imperative calls are on `__mapApi`) and loads the gesture-handler Jest setup;
  `src/features/map/test-utils.ts` builds visit-map fixtures. Two source guards are tests:
  `src/features/checkin/no-rule-values.test.ts` (no rule value bound to a rule-like name in
  check-in, places, location or media code) and `src/features/map/no-location.test.ts` (the map
  never requests the device location, MAP-8).

Test infrastructure added in Phase 4:
- Backend: `SocialTestBase`, `FeedTestBase` and `NotificationTestBase` build users, follows,
  blocks, likes and comments directly and recount counters (`assertCountersMatchTheFollows`,
  `assertCountersMatchRows`). `VisibilityMatrixIT` is the BR-12.7 matrix (14 relationships × 10
  data rows through GraphQL and REST, plus a test that the Java table and the SQL predicates agree);
  `PrivacyEnumerationIT` reads the live schema and REST mappings and fails on any unclassified type,
  field or path, then probes every user-content root in four scenarios (stranger of a private
  account, blocked either way, suspended owner) for any trace of the owner's content. Every new root
  must be classified there. `RecordingSocialEvents` and `RecordingFeedEvents` (probe profile) record
  the in-transaction events; `RecordingPushSender` and `TrackingPushExecutor` capture push delivery
  with an awaitable idle state (no sleeps). `TextFoldingSqlIT` proves `gezgin_fold` equals
  `TextFolding.fold`. Concurrency suites (`SocialConcurrencyIT`, `FeedConcurrencyIT`) race real
  requests, including account deletions, and were sabotage-checked.
- Mobile: `jest.setup.js` mocks `expo-notifications` with safe defaults (no permission, no token, no
  launch tap); push goes through the mockable `PushService` port (`src/lib/push/`). Feature
  `test-utils.tsx` files in `social`, `notifications`, `explore`, `search` and `safety` build fixtures
  and held requests (`view.release()`), per the determinism rules above.

Test infrastructure added in P6-01:
- Backend: `IntegrationTestBase.cleanDatabase` also switches every hidden place and category back on and clears the audit log with `TRUNCATE` (the append-only trigger refuses `DELETE`; `TRUNCATE` is not a row operation).
  The admin tests extend `admin/AdminTestBase.java` (an administrator account per test, real registration with the mailbox, a check-in helper and `documentOf`, which builds a valid document for any root field from the schema).
  Tests that create badges or templates use codes starting with `TEST_`, which `cleanDatabase` already removes; tests that edit a category restore it.

Test infrastructure added in the Phase 5 gate:
- Backend: `testsupport/CheckInTransactionGate.java` (probe profile) holds one real check-in creation or deletion of a chosen user open
  inside its transaction, before the Phase 5 listeners (check-in row and counters written) or after them (awards or reversals written,
  nothing committed), with two latches and no sleep, through listeners ordered at the two ends of the event chain. Nothing is added to
  production code. `checkin/CheckInMonthlyCloseRaceIT` uses it with the controlled clock at 23:59:59 on the last day of a month to race a
  real check-in and a real deletion against `MonthlyClose.closeMonth` in both orders (BR-6.4, BR-11.2, D-076): the monthly row equals the
  ledger rows that affect the month, a late award or reversal changes no monthly row, frozen rank or winner badge, and both sides finish
  within a timeout. The "close first" tests keep the user out of the top three, so the close does not need the statistics row the held
  request owns; the order is decided by the gate and no production lock order is bypassed.
- API smoke: `scripts/smoke/gamification-model.mjs` is a small model of what the seed catalog awards (point amounts, badge codes, the twelve
  challenge templates, the time-of-day windows in the app time zone); the Phase 3 and Phase 5 modules compare the backend with it.
