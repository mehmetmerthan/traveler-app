# STATE — status board

> **Status: LIVING.** The single source of truth for progress. Only the Coordinator edits it.
> Task definitions are in `ROADMAP.md`; rules for using this file are in
> `docs/process/WORKFLOW.md` §3 and §7.1. Keep the table format intact:
> `scripts/status.sh` parses the first column (ID) and the fourth column (Status).
>
> Allowed statuses: `TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`, `BLOCKED`, `SKIPPED`.

## Now

- **Current phase:** P5 — Gamification
- **Next task:** P5-03 (backend) while P5-08 runs
- **In flight:** P5-03 (in review: reviewer), P5-10 (mobile-dev)
- **Notes:** P5-01, P5-02 and P5-07 committed. Next: P5-03 (badge engine; review required) beside P5-08.
- **Last updated:** 2026-11-29 19:10 by the Coordinator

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
| P5-03 | Backend: badge engine and catalog | backend-dev | IN_REVIEW | 2026-11-29 18:46 | From P3-03 (D-060): add new badge ids to `CheckInAwards` and resolve them to summaries in `gamification/CheckInRewardsController`; reuse the landmark-zone rows of D-057. From P4-02 review (NOTE-3): add the BR-12.7 badges and badge-progress row to `VisibilityMatrixIT` and classify the new badge roots in `PrivacyEnumerationIT`. From P4-04 (D-071): create BADGE_EARNED through NotificationDirectory, add the foreign key on notification.badge_id and fill the Notification.badge resolver. From P4-05 (D-073): keep ExploreRepository.GRANTS_BADGE and LandmarkZones in agreement (grid test) and fill City.badge through the badge mapping in ExploreController. From P5-01 (D-074): seed artwork keys as the lowercased code with hyphens (hometown-NN for provinces); User.earnedBadgesCount counts collection badges only; implement badgeCollection and badge with the hidden-content shaping of D-074. From P5-02: award badge points with PointLedger.award (amount from ledger.rules() BADGE_STANDARD or BADGE_SPECIAL; source EARNED_BADGE with the earned-badge id; hometown and monthly winner badges pass 0), add the returned amount to event.awards(), order GamificationOrder.BADGES, and fill PointTransaction.badge through a schema mapping on sourceType and sourceId |
| P5-04 | Backend: challenge engine | backend-dev | TODO | — | From P3-03 (D-060): add completed challenge ids and progress to `CheckInAwards` and resolve them in `gamification/CheckInRewardsController`. From P4-04 (D-071): create CHALLENGE_COMPLETED through NotificationDirectory, add the foreign key on notification.challenge_id and fill the Notification.challenge resolver. From P5-01 (D-074): challenges(section) is the viewer's own with server-computed remainingSeconds. From P5-02: award CHALLENGE_COMPLETED with PointLedger.award (source USER_CHALLENGE and its id), order GamificationOrder.CHALLENGES, fill PointTransaction.challengeTitle through a schema mapping. From P5-03: grant a challenge's reward badge with BadgeEngine.grantReward, then call BadgeEngine.reevaluate once (BR-5 step 7) |
| P5-05 | Backend: leaderboards and monthly close | backend-dev | TODO | — | From P4-04 (D-071): create MONTHLY_CHAMPION (with its month) through NotificationDirectory. From P5-01 (D-074): confirm or refine dense ranks over the rows the viewer can see (record the outcome); the viewer entry is in every response. From P5-02: monthly_close (month, finalized_at) exists and P5-05 writes it; close the reversal race as DATA_MODEL §10 recommends (commit the marker before freezing, read the month rows FOR SHARE, never hold a month lock while needing stats rows). From P5-03: grant winner badges with BadgeEngine.grantMonthlyWinner(user, rank, month, at), which sends no BADGE_EARNED — the close creates MONTHLY_CHAMPION itself |
| P5-06 | Backend: statistics | backend-dev | TODO | — | From P5-01 (D-074): userStatistics is nullable (null when hidden) and carries every BR-21.1 figure plus most visited place and city, longest streak, category distribution and province progress |
| P5-07 | Mobile: badge artwork system | mobile-dev | DONE | 2026-11-29 17:59 | BadgeArt: 50 original glyphs, monthly medals, 81 hometown plates, colorless states, fallbacks, contrast ring; 1442 mobile tests; D-075 |
| P5-08 | Mobile: check-in result and celebration | mobile-dev | DONE | 2026-11-29 18:20 | Breakdown with count-up, non-eligible cards, sequenced celebrations with skip, quiet replays, reduce motion; 1460 mobile tests; D-077 |
| P5-09 | Mobile: badges, hometown, statistics and profile overview | mobile-dev | DONE | 2026-11-29 18:41 | Badge collection and detail, statistics with province grid, hometown plate, composed Overview for own and others; 1492 mobile tests; D-078 |
| P5-10 | Mobile: challenges | mobile-dev | DONE | 2026-11-29 19:10 | Active, Completed and Past tabs with progress cards and a server-driven countdown, once-only celebrations outside the check-in flow; 1536 mobile tests; D-079 |
| P5-11 | Mobile: leaderboard | mobile-dev | TODO | — | From P1-01 review (NOTE-3): podium rank colors need a ring or outline to reach 3:1 non-text contrast |
| P5-GATE | Phase 5 gate | coordinator | TODO | — | From P3-GATE: the Phase 3 smoke module asserts an empty points breakdown and empty badge and challenge lists (marked "Phase 5 fills them"); update those assertions when the smoke is extended. From P5-02: a first check-in now earns points (175 in the smoke's Phase 3 setup) |

### Phase 6 — Administration, hardening and handoff

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P6-01 | Backend: admin API | backend-dev | TODO | — | From P3-03: flagged check-ins (implausible travel, mocked location) are `checkin.moderation_flag` with index `ix_checkin_flagged`. From P4-02: BR-12.10 suspension effects beyond invisibility (the suspend action itself, session handling with D-047) arrive with `adminSuspendUser`; reuse `VisibilityPolicy` for the suspended state. From P4-05 (D-073): list reports through ix_report_status_created and set status, resolved_by and resolved_at together (ck_report_resolution); config editing must list explore.previewSize and report.maxPerHour. From P5-03 (D-080): an admin zone edit must update both badge.rule_params and the seeded landmark place row (or derive the zone in one place); decide whether deactivating an earned badge corrects holders' badge_count |
| P6-02 | Security and privacy audit | coordinator | TODO | — | From P4-02 review (NOTE-2, NOTE-4): follower counts include suspended and third-party-blocked followers that the lists omit (count minus list hints at a hidden user, accepted under BR-12.5 — re-check); `PrivacyEnumerationIT` classification of new roots and of fields on existing types is manual — audit it. From P4-05 (D-073): popular places count hidden check-ins as one viewer-independent aggregate — re-check |
| P6-03 | Mobile: completeness and consistency pass | mobile-dev | TODO | — | From P1-02 (D-043): BottomSheet has no swipe-to-dismiss (decide from device-QA expectations); confirm `/dev/gallery` stays unreachable in production. From P2-06 (D-053): consider adopting `account.language` on first sign-in when no local choice exists. From P3-04 (D-058): consider a discard confirmation when closing compose (`useLeaveGuard`). From P4-06: placeholderIds still lists home and likers, so their screens.* strings are unused copy; remove when the route-map copy test allows. From P4-09 (D-070): remove the unused screens.notifications placeholder copy; consider scrolling to the comment for CHECKIN_COMMENTED. From P5-09 (D-078): Place.obtainableBadges has no viewer state (place rows stay in the earned look) — an optional contract addition; npx prettier --check flags five files (including generated graphql/index.ts and ui/theme/colors.ts). From P5-10: the router tests social-navigation and check-in-flow timed out at 5 s under machine load once (passed on rerun) — make them faster or isolate them; never raise the timeout |
| P6-04 | End-to-end API journey and fixes | coordinator | TODO | — | |
| P6-05 | Backend: packaging and operations guide | backend-dev | TODO | — | From P0-04: `SettingsRegistryTest` reads `docs/product/BUSINESS_RULES.md`; an image build that runs tests needs that path (D-036). From P2-02 (D-050): document `SERVER_FORWARD_HEADERS_STRATEGY` for proxies, a shared limiter store for more than one instance, raising `gezgin.rate-limit.max-keys-per-family` when scaling; fail fast on a blank production token secret. From P2-05 planning: implement the production `MediaStorage` adapter (Google Cloud Storage or Firebase Storage, D-005, D-006) with unit tests against a fake, switched on by configuration (H-007). From P2-05 (D-054): `GEZGIN_MEDIA_PUBLIC_BASE_URL` is required in production; Windows may reserve port 58080 dynamically (excluded port ranges), so scripts must not assume it. From P4-04 (D-071): add a scheduled Expo receipts poll (about 15 minutes after sending) and keep docs/ops/PUSH.md in the deployment guide |
| P6-06 | Mobile: build configuration and device run guide | mobile-dev | TODO | — | From P0-05: `mobile/assets/images/` still holds Expo template icon and splash placeholders (D-037). From P1-04 (D-045): config-plugin permission texts are English only |
| P6-07 | Final review and handoff | coordinator | TODO | — | |

## Added tasks

*(When the Coordinator adds a task (WORKFLOW §16), insert its row in the right phase table above and list its id here with the reason.)*

- none
