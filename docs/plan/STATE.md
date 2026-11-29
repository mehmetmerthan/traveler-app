# STATE — status board

> **Status: LIVING.** The single source of truth for progress. Only the Coordinator edits it.
> Task definitions are in `ROADMAP.md`; rules for using this file are in
> `docs/process/WORKFLOW.md` §3 and §7.1. Keep the table format intact:
> `scripts/status.sh` parses the first column (ID) and the fourth column (Status).
>
> Allowed statuses: `TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`, `BLOCKED`, `SKIPPED`.

## Now

- **Current phase:** P6 — Administration, hardening and handoff
- **Next task:** P6-02 (coordinator; review required), with the P6-03 minor fixes in parallel
- **In flight:** P6-03 (review APPROVE with seven MINOR items; fixes next: mobile-dev)
- **Notes:** Phase 5 closed by P5-GATE. P6-01 ran alone until its admin schema proved mobile-neutral (no mobile document uses an admin type, so codegen produced no change); P6-03 then started beside the P6-01 review (WORKFLOW §10: disjoint areas). Then P6-02, P6-04, P6-05 with P6-06, and P6-07.
- **Last updated:** 2026-11-30 00:04 by the Coordinator

## Tasks

### Phase 0 — Bootstrap

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P0-01 | Repository bootstrap | coordinator | DONE | 2026-11-28 18:22 | Toolchain verified; no jq and no global Gradle (not needed) |
| P0-02 | Stack confirmation and version pinning | coordinator | DONE | 2026-11-28 18:36 | Versions pinned in ARCHITECTURE §2, sources in §9; D-019 to D-032 |
| P0-03 | Local infrastructure | backend-dev | DONE | 2026-11-28 18:42 | Compose stack, dev-up/dev-down, docs/ops/LOCAL_DEV.md |
| P0-04 | Backend skeleton | backend-dev | DONE | 2026-11-28 21:31 | 79 tests; first worker cut off by an API error, continuation completed |
| P0-05 | Mobile skeleton | mobile-dev | DONE | 2026-11-28 21:46 | Expo SDK 58 app, `npm run verify` (10 tests) |
| P0-06 | Verification scripts and command reference | coordinator | DONE | 2026-11-28 21:51 | verify-backend/-mobile/-all; failure path proven |
| P0-GATE | Phase 0 gate | coordinator | DONE | 2026-11-28 21:53 | VERIFY-ALL: PASS |

### Phase 1 — Design system and app shell

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P1-01 | Design direction and theme tokens | mobile-dev | DONE | 2026-11-28 22:22 | Direction "Çini"; 182 mobile tests; review APPROVE, MINORs fixed in 2 rounds |
| P1-02 | Core component library | mobile-dev | DONE | 2026-11-28 22:41 | 41 components, one index, dev gallery; 302 mobile tests |
| P1-03 | Navigation shell and route map | mobile-dev | DONE | 2026-11-28 22:58 | 49 routed screens, auth gate, custom tab bar; 405 mobile tests |
| P1-04 | Application infrastructure | mobile-dev | DONE | 2026-11-28 23:27 | API layer with refresh, errors, connectivity, permissions, media, celebration, formatting; 515 mobile tests |
| P1-GATE | Phase 1 gate | coordinator | DONE | 2026-11-28 23:29 | VERIFY-ALL: PASS |

### Phase 2 — Identity and profile

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P2-01 | Contract: identity | backend-dev | DONE | 2026-11-28 23:37 | identity.graphqls: 11 operations with stubs; 94 backend tests |
| P2-02 | Backend: identity | backend-dev | DONE | 2026-11-29 00:29 | 197 backend tests; review APPROVE after 2 fix rounds (ReDoS and limiter-DoS MAJORs fixed) |
| P2-03 | Mobile: authentication flows | mobile-dev | DONE | 2026-11-29 00:37 | Signed-out flows and real session; 603 mobile tests; 1 fix round (flaky tests fixed at the cause) |
| P2-04 | Contract: profile, media and settings | backend-dev | DONE | 2026-11-29 00:50 | profile, settings and media schemas with stubs; REST media definition; 231 backend tests |
| P2-05 | Backend: profile, media and settings | backend-dev | DONE | 2026-11-29 01:56 | 366 backend tests; review CHANGES_REQUIRED (encoded-path MAJOR) fixed in 1 round, verified by regression tests |
| P2-06 | Mobile: profile, edit profile and settings | mobile-dev | DONE | 2026-11-29 01:35 | Own profile, edit profile, hometown, all SET-1 screens; 699 mobile tests; 1 fix round |
| P2-GATE | Phase 2 gate and first API smoke | coordinator | DONE | 2026-11-29 11:47 | VERIFY-ALL: PASS; API-SMOKE: PASS (10 steps, D-055); smoke script by backend-dev, 1 continuation round |

### Phase 3 — Places, check-ins and the personal map

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P3-01 | Contract: places and check-ins | backend-dev | DONE | 2026-11-29 12:06 | 12 queries, 3 mutations with stubs in 5 new schema files; 402 backend tests; D-056 |
| P3-02 | Backend: places | backend-dev | DONE | 2026-11-29 12:40 | 16 categories, 25 verified landmark places (2 catalog corrections), database and Google adapters, nearby, search, detail; 533 backend tests; D-057 |
| P3-03 | Backend: check-in lifecycle | backend-dev | DONE | 2026-11-29 13:22 | BR-3 pipeline, idempotency, counters, edit, soft delete, reads, in-transaction events; 648 backend tests; review APPROVE (4 MINOR fixed in 1 round); D-060 |
| P3-04 | Mobile: check-in flow | mobile-dev | DONE | 2026-11-29 12:44 | Nearby, compose, result with every failure state; stable request id; 813 mobile tests; D-058 |
| P3-05 | Mobile: place detail | mobile-dev | DONE | 2026-11-29 12:58 | Place screen with hero, visit card, static map preview, badge area, paginated check-ins; react-native-maps 1.29.11 behind `MapSurface`; 848 mobile tests; D-059 |
| P3-06 | Mobile: check-in history, detail and editing | mobile-dev | DONE | 2026-11-29 13:37 | `CheckInCard`, carousel, zoomable viewer, profile journal, detail, edit, delete; 930 mobile tests; D-061 |
| P3-07 | Backend: visited places and regions | backend-dev | DONE | 2026-11-29 13:37 | `visitedPlaces` (1 statement) and `visitedRegions` (2) over `user_place_visit`, privacy shaping, CLDR country names; 656 backend tests; D-062 |
| P3-08 | Mobile: personal visit map | mobile-dev | DONE | 2026-11-29 13:56 | Visit map with in-house grid clustering, marker and regions sheets, zoom controls, profile preview; 994 mobile tests; D-063 |
| P3-GATE | Phase 3 gate | coordinator | DONE | 2026-11-29 14:06 | VERIFY-ALL: PASS; API-SMOKE: PASS (22 steps, Phase 3 journey by backend-dev) |

### Phase 4 — Social

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P4-01 | Contract: social, feed, discovery, notifications and moderation | backend-dev | DONE | 2026-11-29 14:23 | 5 new schema files, additive User and CheckIn fields, stubs; 732 backend tests; D-064 |
| P4-02 | Backend: follow, privacy and blocking | backend-dev | DONE | 2026-11-29 15:31 | Social graph, privacy switch, blocking, the policy in Java and SQL used by every read; BR-12.7 matrix and schema enumeration suites; 1020 backend tests; review CHANGES_REQUIRED (unblock oracle MAJOR) → 2 fix rounds → APPROVE; D-066 |
| P4-03 | Backend: feed, likes and comments | backend-dev | DONE | 2026-11-29 16:07 | Home feed, likes, likers, comments gated by the policy, events for P4-04, control-character check for all text; 1098 backend tests; review APPROVE (3 MINOR fixed in 1 round); D-069 |
| P4-04 | Backend: notifications and push | backend-dev | DONE | 2026-11-29 16:36 | Social notifications from events (savepoints), BR-14.2 memory, consistent hiding, unread and read, tokens per device, push after commit via port with logging and Expo adapters; 1158 backend tests; D-071 |
| P4-05 | Backend: search, explore, reports and feedback | backend-dev | DONE | 2026-11-29 17:06 | User and city search, explore sections, city page, reports with de-duplication; two settings added to BR-2; 1229 backend tests; D-073 |
| P4-06 | Mobile: home feed, likes and comments | mobile-dev | DONE | 2026-11-29 15:03 | Home feed with merge refresh, race-safe optimistic likes, likers list, comments with pending rows; 1082 mobile tests; D-065 |
| P4-07 | Mobile: user profiles and follow flows | mobile-dev | DONE | 2026-11-29 15:27 | Other user's profile with server-driven follow states and private notice, followers, following, requests; 1157 mobile tests; D-067 |
| P4-08 | Mobile: explore and search | mobile-dev | DONE | 2026-11-29 16:03 | Explore without a forced prompt, unified search with recent searches, city page; 1210 mobile tests; D-068 |
| P4-09 | Mobile: notification center and push registration | mobile-dev | DONE | 2026-11-29 16:33 | Notification center for all eight types, bell count, push behind a port with opt-in card, sign-out unregister, tap handling; 1293 mobile tests; D-070 |
| P4-10 | Mobile: blocking, reporting and privacy controls | mobile-dev | DONE | 2026-11-29 16:53 | Block modal with generic cache cleanup, blocked users with unblock, one report modal for four targets, privacy copy; fixed the check-in report enum; 1340 mobile tests; D-072 |
| P4-GATE | Phase 4 gate | coordinator | DONE | 2026-11-29 17:17 | VERIFY-ALL: PASS; API-SMOKE: PASS (37 steps, Phase 4 social journey by backend-dev) |

### Phase 5 — Gamification

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P5-01 | Contract: gamification | backend-dev | DONE | 2026-11-29 17:34 | 6 queries in 5 new schema files with stubs; P3-01 types only grew; 1253 backend tests; D-074 |
| P5-02 | Backend: points engine | backend-dev | DONE | 2026-11-29 18:13 | Ledger with BR-4.3 key, totals, check-in awards and reversals, re-earnable first visits, finalized months, history, award API; 1303 backend tests; review CHANGES_REQUIRED (finalized-month race) fixed in 1 round; D-076 |
| P5-03 | Backend: badge engine and catalog | backend-dev | DONE | 2026-11-29 19:10 | 50 + 3 seeded badges, every BR-7.3 rule, once-only grants with points and notifications, collection and detail, flagged check-ins earn no place badges; 1376 backend tests; review CHANGES_REQUIRED fixed in 1 round; D-080 |
| P5-04 | Backend: challenge engine | backend-dev | DONE | 2026-11-29 20:01 | 12 templates, idempotent instances with catch-up and on-check-in generation, 8 rule types, once-only completion with rewards, read-time expiry, recompute on delete; 1423 backend tests; review APPROVE (4 MINOR fixed); D-082 |
| P5-05 | Backend: leaderboards and monthly close | backend-dev | DONE | 2026-11-29 21:17 | Four views with the viewer entry, dense ranks over visible rows (D-074 confirmed), rank-carrying cursors and the BR-2 page size; monthly close with month gate, frozen archive, winner badges, retry and catch-up; late awards ledger-only; 1471 backend tests; review CHANGES_REQUIRED (page size MAJOR) fixed in 2 rounds; D-083 |
| P5-06 | Backend: statistics | backend-dev | DONE | 2026-11-29 21:42 | Every BR-21.1 figure in one read-only snapshot; privacy through the profile directory (null when hidden); shared city key; app-time-zone streak; 81-province progress; non-scoring and flagged check-ins counted like the profile counters; 1528 backend tests; review none; D-084 |
| P5-07 | Mobile: badge artwork system | mobile-dev | DONE | 2026-11-29 17:59 | BadgeArt: 50 original glyphs, monthly medals, 81 hometown plates, colorless states, fallbacks, contrast ring; 1442 mobile tests; D-075 |
| P5-08 | Mobile: check-in result and celebration | mobile-dev | DONE | 2026-11-29 18:20 | Breakdown with count-up, non-eligible cards, sequenced celebrations with skip, quiet replays, reduce motion; 1460 mobile tests; D-077 |
| P5-09 | Mobile: badges, hometown, statistics and profile overview | mobile-dev | DONE | 2026-11-29 18:41 | Badge collection and detail, statistics with province grid, hometown plate, composed Overview for own and others; 1492 mobile tests; D-078 |
| P5-10 | Mobile: challenges | mobile-dev | DONE | 2026-11-29 19:10 | Active, Completed and Past tabs with progress cards and a server-driven countdown, once-only celebrations outside the check-in flow; 1536 mobile tests; D-079 |
| P5-11 | Mobile: leaderboard | mobile-dev | DONE | 2026-11-29 19:29 | In-screen filters, podium by server rank, special badges, pinned viewer row, paging, empty states; filters modal removed; 1561 mobile tests; D-081 |
| P5-GATE | Phase 5 gate | coordinator | DONE | 2026-11-29 22:12 | VERIFY-ALL PASS (1532 backend, 1561 mobile); API smoke 49 steps with the Phase 5 journey; real check-in versus monthly close race test (closes P5-05 MINOR-3(b)); living documents checked; phase summary logged; D-085 |

### Phase 6 — Administration, hardening and handoff

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P6-01 | Backend: admin API | backend-dev | DONE | 2026-11-30 00:04 | 15 queries and 13 mutations behind the central admin gate; one audit row per write in an append-only log; ADM-9 proved; suspension, badges, challenges, point rules, bounded configuration, places, reports and removal, archive, usage statistics, feedback; ADMIN_API.md; 1626 backend tests; review CHANGES_REQUIRED (2 MAJOR) fixed in 2 rounds, re-review APPROVE; D-086 |
| P6-02 | Security and privacy audit | coordinator | TODO | — | From P4-02 review (NOTE-2, NOTE-4): follower counts include suspended and third-party-blocked followers that the lists omit (count minus list hints at a hidden user, accepted under BR-12.5 — re-check); `PrivacyEnumerationIT` classification of new roots and of fields on existing types is manual — audit it. From P4-05 (D-073): popular places count hidden check-ins as one viewer-independent aggregate — re-check. From P5-04 review (NOTE-5): Notification.challenge and CheckInRewardsController make a few small reads per row (up to about 100 per notification page) — batch them if the performance pass shows it matters. From P6-01 review (MINOR-10): GraphQL validation and variable coercion run before the admin gate, so an anonymous caller can learn admin type and field names from validation errors (introspection is off in production) — assess and decide |
| P6-03 | Mobile: completeness and consistency pass | mobile-dev | IN_REVIEW | 2026-11-29 23:54 | From P1-02 (D-043): BottomSheet has no swipe-to-dismiss (decide from device-QA expectations); confirm `/dev/gallery` stays unreachable in production. From P2-06 (D-053): consider adopting `account.language` on first sign-in when no local choice exists. From P3-04 (D-058): consider a discard confirmation when closing compose (`useLeaveGuard`). From P4-06: placeholderIds still lists home and likers, so their screens.* strings are unused copy; remove when the route-map copy test allows. From P4-09 (D-070): remove the unused screens.notifications placeholder copy; consider scrolling to the comment for CHECKIN_COMMENTED. From P5-09 (D-078): Place.obtainableBadges has no viewer state (place rows stay in the earned look) — an optional contract addition; npx prettier --check flags five files (including generated graphql/index.ts and ui/theme/colors.ts). From P5-10: the router tests social-navigation and check-in-flow timed out at 5 s under machine load once (passed on rerun) — make them faster or isolate them; never raise the timeout |
| P6-04 | End-to-end API journey and fixes | coordinator | TODO | — | From P6-01: an admin journey can reuse the schema-driven document builder of `AdminTestBase.documentOf`; no development clock control exists yet (only the test `MutableClock`), so the month rollover needs a `dev`-profile-only clock control, proven absent outside `dev` |
| P6-05 | Backend: packaging and operations guide | backend-dev | TODO | — | From P0-04: `SettingsRegistryTest` reads `docs/product/BUSINESS_RULES.md`; an image build that runs tests needs that path (D-036). From P2-02 (D-050): document `SERVER_FORWARD_HEADERS_STRATEGY` for proxies, a shared limiter store for more than one instance, raising `gezgin.rate-limit.max-keys-per-family` when scaling; fail fast on a blank production token secret. From P2-05 planning: implement the production `MediaStorage` adapter (Google Cloud Storage or Firebase Storage, D-005, D-006) with unit tests against a fake, switched on by configuration (H-007). From P2-05 (D-054): `GEZGIN_MEDIA_PUBLIC_BASE_URL` is required in production; Windows may reserve port 58080 dynamically (excluded port ranges), so scripts must not assume it. From P4-04 (D-071): add a scheduled Expo receipts poll (about 15 minutes after sending) and keep docs/ops/PUSH.md in the deployment guide. From P6-01 review (NOTE-13): the active-user statistic (ADM-8) reads user_session; a session cleanup job must keep the rows that statistic needs or change the statistic |
| P6-06 | Mobile: build configuration and device run guide | mobile-dev | TODO | — | From P0-05: `mobile/assets/images/` still holds Expo template icon and splash placeholders (D-037). From P1-04 (D-045): config-plugin permission texts are English only |
| P6-07 | Final review and handoff | coordinator | TODO | — | |

## Added tasks

*(When the Coordinator adds a task (WORKFLOW §16), insert its row in the right phase table above and list its id here with the reason.)*

- none
