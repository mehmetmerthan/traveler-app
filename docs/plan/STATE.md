# STATE — status board

> **Status: LIVING.** The single source of truth for progress. Only the Coordinator edits it.
> Task definitions are in `ROADMAP.md`; rules for using this file are in
> `docs/process/WORKFLOW.md` §3 and §7.1. Keep the table format intact:
> `scripts/status.sh` parses the first column (ID) and the fourth column (Status).
>
> Allowed statuses: `TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`, `BLOCKED`, `SKIPPED`.

## Now

- **Current phase:** P4 — Social
- **Next task:** P4-03 (backend) with P4-08 (mobile) in parallel
- **In flight:** P4-03 (fix round 1 after review)
- **Notes:** P4-01, P4-02, P4-06 and P4-07 committed. Next: P4-03 (feed, likes, comments; review required) with a mobile task beside it.
- **Last updated:** 2026-11-29 16:03 by the Coordinator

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
| P4-03 | Backend: feed, likes and comments | backend-dev | IN_REVIEW | 2026-11-29 15:53 | From P3-03 review (NOTE-7): likes and comments referencing `checkin` need `ON DELETE CASCADE` or an eraser ordered before `CheckInAccountEraser` (order 15); maintain `checkin.like_count` / `comment_count` (exist, not maintained) and correct other users' counters on erasure. From P4-01 (D-064): compute `viewerHasLiked` in `CheckInViewAssembler` (constant false now); the row mapper already reads `like_count` / `comment_count`; replace this task's cases in `SocialContractIT`. From P4-02 (D-066): filter feed, likers and comments with `VisibilityPolicy.foundSql` / `contentVisibleSql` (columns qualified with the outer alias) and load authors with `ProfileDirectory.users()`; the like and comment eraser follows the DATA_MODEL §10 lock order (or the `prepare` hook) and runs before the check-in eraser (15); hide likes, comments and notifications between a blocked pair through the policy |
| P4-04 | Backend: notifications and push | backend-dev | TODO | — | From P2-05: `NotificationPreferenceService.isPushEnabled` is ready for the push sender. From P4-01 (D-064): decide push-token storage (DATA_MODEL §3 sketches `user_session.push_token`, but the contract moves a token between accounts); push data is `{ notificationId, type }`; replace this task's cases in `SocialContractIT`. From P4-02 (D-066): listen to `FollowCreated`, `FollowRequestCreated`, `FollowRequestAccepted` (in-transaction; a listener must never let a delivery problem escape). From P4-03: listen to `CheckInLiked`, `CheckInUnliked` (never published for the owner's own action) and `CommentAdded`; the BR-14.2 re-like rule needs the listener's own memory (an unlike deletes the like row); omit notifications whose check-in is deleted (its likes and comments stay as inert rows) |
| P4-05 | Backend: search, explore, reports and feedback | backend-dev | TODO | — | From P3-02: `place.checkin_count_30d` exists but nothing maintains it; popular places (BR-19.4) need it maintained or computed from `checkin`. From P3-03: popular places can compute from `checkin` (`ix_checkin_place_created`, `scoring_eligible`); flagged check-ins for moderation are `checkin.moderation_flag` (`ix_checkin_flagged`). From P4-01 (D-064): add runtime settings for the explore preview size (at most 10) and a report rate limit (BR-2 has neither, record them); replace this task's cases in `SocialContractIT`. From P4-02 (D-066): `searchUsers` is still a stub; exclude blocked and suspended users with the policy SQL predicates |
| P4-06 | Mobile: home feed, likes and comments | mobile-dev | DONE | 2026-11-29 15:03 | Home feed with merge refresh, race-safe optimistic likes, likers list, comments with pending rows; 1082 mobile tests; D-065 |
| P4-07 | Mobile: user profiles and follow flows | mobile-dev | DONE | 2026-11-29 15:27 | Other user's profile with server-driven follow states and private notice, followers, following, requests; 1157 mobile tests; D-067 |
| P4-08 | Mobile: explore and search | mobile-dev | DONE | 2026-11-29 16:03 | Explore without a forced prompt, unified search with recent searches, city page; 1210 mobile tests; D-068 |
| P4-09 | Mobile: notification center and push registration | mobile-dev | TODO | — | From P4-01 (D-064): push data is `{ notificationId, type }`; resolve a tap through `notification(id)`; route by `Notification.target` |
| P4-10 | Mobile: blocking, reporting and privacy controls | mobile-dev | TODO | — | From P3-06 (D-061): the check-in detail offers a Report action when `viewerCanEdit` is false; wire it to `reportContent`. From P4-07 (D-067): the other user's profile already has a more menu with Report and Block entries; implement their dialogs there |
| P4-GATE | Phase 4 gate | coordinator | TODO | — | |

### Phase 5 — Gamification

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P5-01 | Contract: gamification | backend-dev | TODO | — | |
| P5-02 | Backend: points engine | backend-dev | TODO | — | From P3-03 (D-060): listen to `CheckInCreated` / `CheckInDeleted` (synchronous, in-transaction, `@Order` points → badges → challenges) and record lines in `CheckInAwards` (stored as `checkin.awards`, replayed); award first-visit bonuses from the event flags (a non-scoring first visit is the first visit, literal BR-4.4); normalize `cityKey` case if it becomes a ledger source id; a zero amount is a no-op |
| P5-03 | Backend: badge engine and catalog | backend-dev | TODO | — | From P3-03 (D-060): add new badge ids to `CheckInAwards` and resolve them to summaries in `gamification/CheckInRewardsController`; reuse the landmark-zone rows of D-057. From P4-02 review (NOTE-3): add the BR-12.7 badges and badge-progress row to `VisibilityMatrixIT` and classify the new badge roots in `PrivacyEnumerationIT` |
| P5-04 | Backend: challenge engine | backend-dev | TODO | — | From P3-03 (D-060): add completed challenge ids and progress to `CheckInAwards` and resolve them in `gamification/CheckInRewardsController` |
| P5-05 | Backend: leaderboards and monthly close | backend-dev | TODO | — | |
| P5-06 | Backend: statistics | backend-dev | TODO | — | |
| P5-07 | Mobile: badge artwork system | mobile-dev | TODO | — | From P1-01 review (NOTE-3): rank colors fail 3:1 against `surface` (gold 2.30, silver 1.86, bronze 3.09); give medals a ring or outline. From P3-05 (D-059): the place screen's obtainable-badge rows use a medal glyph; swap in `BadgeArt` |
| P5-08 | Mobile: check-in result and celebration | mobile-dev | TODO | — | From P3-04 (D-058): build on the existing result screen (`mobile/src/features/checkin/result-screen.tsx`, result kept in the compose store); empty sections already hide |
| P5-09 | Mobile: badges, hometown, statistics and profile overview | mobile-dev | TODO | — | From P4-07 (D-067): another user's Overview omits owner-only parts and the Statistics route is still a placeholder; fill the other-user variants too |
| P5-10 | Mobile: challenges | mobile-dev | TODO | — | |
| P5-11 | Mobile: leaderboard | mobile-dev | TODO | — | From P1-01 review (NOTE-3): podium rank colors need a ring or outline to reach 3:1 non-text contrast |
| P5-GATE | Phase 5 gate | coordinator | TODO | — | From P3-GATE: the Phase 3 smoke module asserts an empty points breakdown and empty badge and challenge lists (marked "Phase 5 fills them"); update those assertions when the smoke is extended |

### Phase 6 — Administration, hardening and handoff

| ID | Title | Owner | Status | Updated | Notes |
|---|---|---|---|---|---|
| P6-01 | Backend: admin API | backend-dev | TODO | — | From P3-03: flagged check-ins (implausible travel, mocked location) are `checkin.moderation_flag` with index `ix_checkin_flagged`. From P4-02: BR-12.10 suspension effects beyond invisibility (the suspend action itself, session handling with D-047) arrive with `adminSuspendUser`; reuse `VisibilityPolicy` for the suspended state |
| P6-02 | Security and privacy audit | coordinator | TODO | — | From P4-02 review (NOTE-2, NOTE-4): follower counts include suspended and third-party-blocked followers that the lists omit (count minus list hints at a hidden user, accepted under BR-12.5 — re-check); `PrivacyEnumerationIT` classification of new roots and of fields on existing types is manual — audit it |
| P6-03 | Mobile: completeness and consistency pass | mobile-dev | TODO | — | From P1-02 (D-043): BottomSheet has no swipe-to-dismiss (decide from device-QA expectations); confirm `/dev/gallery` stays unreachable in production. From P2-06 (D-053): consider adopting `account.language` on first sign-in when no local choice exists. From P3-04 (D-058): consider a discard confirmation when closing compose (`useLeaveGuard`). From P4-06: placeholderIds still lists home and likers, so their screens.* strings are unused copy; remove when the route-map copy test allows |
| P6-04 | End-to-end API journey and fixes | coordinator | TODO | — | |
| P6-05 | Backend: packaging and operations guide | backend-dev | TODO | — | From P0-04: `SettingsRegistryTest` reads `docs/product/BUSINESS_RULES.md`; an image build that runs tests needs that path (D-036). From P2-02 (D-050): document `SERVER_FORWARD_HEADERS_STRATEGY` for proxies, a shared limiter store for more than one instance, raising `gezgin.rate-limit.max-keys-per-family` when scaling; fail fast on a blank production token secret. From P2-05 planning: implement the production `MediaStorage` adapter (Google Cloud Storage or Firebase Storage, D-005, D-006) with unit tests against a fake, switched on by configuration (H-007). From P2-05 (D-054): `GEZGIN_MEDIA_PUBLIC_BASE_URL` is required in production; Windows may reserve port 58080 dynamically (excluded port ranges), so scripts must not assume it |
| P6-06 | Mobile: build configuration and device run guide | mobile-dev | TODO | — | From P0-05: `mobile/assets/images/` still holds Expo template icon and splash placeholders (D-037). From P1-04 (D-045): config-plugin permission texts are English only |
| P6-07 | Final review and handoff | coordinator | TODO | — | |

## Added tasks

*(When the Coordinator adds a task (WORKFLOW §16), insert its row in the right phase table above and list its id here with the reason.)*

- none
