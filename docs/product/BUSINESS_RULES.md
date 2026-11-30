# Business Rules

> **Status: BASELINE.** These rules make the PRD precise. They are binding for implementation
> and tests. If a rule turns out to be wrong or unworkable, the Coordinator may amend it:
> add an entry to `docs/plan/DECISIONS.md`, then edit this file in the same commit.
> Workers never change this file on their own.
>
> Every numbered rule (`BR-3.4`) should be traceable to at least one automated test.

---

## BR-1 Definitions

- **BR-1.1 App timezone.** `Europe/Istanbul`. Calendar days, month boundaries and day/night
  windows are evaluated in the app timezone. All timestamps are stored in UTC.
  *Known limitation:* check-ins abroad use the app timezone, not the local time of the place.
- **BR-1.2 Month.** A calendar month in the app timezone, identified as `YYYY-MM`.
- **BR-1.3 City.** In Turkey a "city" is a province (il), identified by its plate code `01`–`81`.
  Outside Turkey a city is the place's first-level administrative area plus country code.
- **BR-1.4 Valid check-in.** A check-in that passed every validation step in BR-3 and was saved.
- **BR-1.5 Scoring-eligible check-in.** A valid check-in that is *not* inside the same-place
  cooldown (BR-3.8) and is *not* flagged as implausible travel or mocked location (BR-3.9, BR-3.10). Only
  scoring-eligible check-ins earn points, advance challenges and count for count-based badges.
- **BR-1.6 Unique place count.** The number of distinct places with at least one non-deleted
  valid check-in by the user.
- **BR-1.7 Viewer.** The authenticated user making a request.
- **BR-1.8 Server time.** The only clock that matters. Client timestamps are ignored for rules.
  Code obtains time from an injectable clock so tests can control it.

## BR-2 Configuration

All values below are runtime configuration stored in the database or application
properties, editable through the admin API without a mobile release (PTS-3, ADM-4, ADM-9).
The mobile app never contains these numbers.

| Key | Default | Min | Max | Meaning |
|---|---:|---:|---:|---|
| `checkin.defaultRadiusMeters` | 200 | 10 | 10000 | Max distance user↔place for categories of the default class (and the last resort) |
| `checkin.wideAreaRadiusMeters` | 1000 | 10 | 50000 | Radius for wide-area categories (SEED_CATALOG §1) |
| `checkin.maxAccuracyMeters` | 150 | 5 | 1000 | Reject if the device-reported accuracy is worse than this |
| `checkin.samePlaceCooldownHours` | 12 | 0 | 720 | Same user + same place inside this window is not scoring-eligible |
| `checkin.maxPerHour` | 10 | 0 | 1000 | Hard rate limit per user |
| `checkin.maxPerDay` | 50 | 0 | 10000 | Hard rate limit per user |
| `checkin.maxSpeedKmh` | 900 | 50 | 5000 | Implied speed above this between consecutive check-ins is implausible |
| `checkin.minDistanceForSpeedCheckKm` | 50 | 0 | 1000 | Speed check applies only beyond this distance |
| `checkin.maxPhotos` | 5 | 0 | 10 | Photos per check-in |
| `checkin.captionMaxLength` | 500 | 1 | 2000 | Characters |
| `comment.maxLength` | 500 | 1 | 2000 | Characters |
| `comment.maxPerMinute` | 10 | 0 | 600 | Per user |
| `media.maxUploadBytes` | 5242880 | 10000 | 5242880 | Per image after client-side optimization |
| `auth.accessTokenMinutes` | 15 | 1 | 1440 | Access token lifetime |
| `auth.refreshTokenDays` | 30 | 1 | 365 | Refresh token lifetime (sliding) |
| `auth.codeTtlMinutes` | 15 | 1 | 1440 | Email verification and password reset codes |
| `auth.codeMaxAttempts` | 5 | 1 | 20 | Wrong attempts before the code is invalidated |
| `auth.codeResendCooldownSeconds` | 60 | 0 | 3600 | Minimum gap between code emails |
| `leaderboard.pageSize` | 50 | 1 | 50 | Default page size |
| `places.nearbyRadiusMeters` | 1000 | 50 | 50000 | Nearby search radius for the check-in screen |
| `places.cacheRefreshDays` | 30 | 1 | 30 | Provider-sourced place data older than this is refreshed |
| `explore.previewSize` | 10 | 1 | 10 | Items in each explore section preview (the server clamps it to 1 to 10); added in P4-05 (D-073) |
| `report.maxPerHour` | 10 | 0 | 1000 | Reports one user may file in a sliding hour; added in P4-05 (D-073) |
| `follow.maxPerHour` | 60 | 0 | 1000 | Follows and follow requests one user may create per one-hour window of the in-memory limiter (0 refuses every new one); added in P6-02 (D-088) |

Min and Max are the inclusive bounds the admin API enforces: a value outside them is refused
(`VALIDATION_FAILED`, rule `Range`). They were added in P6-01 (D-086). `places.cacheRefreshDays`
stops at 30 because provider place data may be kept at most 30 days (D-057).

Per-category radius overrides and per-place radius overrides exist (SEED_CATALOG §1, §3).
Effective radius = place override, else category override (none is seeded), else the setting of
the category's radius class: `checkin.wideAreaRadiusMeters` for the wide-area categories and
`checkin.defaultRadiusMeters` for the rest (SEED_CATALOG §1; P6-07, D-092).

## BR-3 Check-in validation

Run in this order. The first failure stops processing and returns the listed error code
(codes are defined in `docs/architecture/API_CONTRACT.md` §5).

- **BR-3.1 Authentication.** Viewer is signed in, email verified, not suspended. → `UNAUTHENTICATED` / `ACCOUNT_SUSPENDED`
- **BR-3.2 Idempotency.** Request carries `clientRequestId` (UUID). If a check-in already
  exists for (viewer, clientRequestId), return the stored result of that check-in and do nothing else.
- **BR-3.3 Input.** Caption ≤ `checkin.captionMaxLength`; ≤ `checkin.maxPhotos` media ids; every
  media id belongs to the viewer and is unattached. → `VALIDATION_FAILED`
- **BR-3.4 Place.** The place exists (internal id) or is resolved and upserted from the
  provider reference (BR-18). → `PLACE_NOT_FOUND`
- **BR-3.5 Location quality.** Coordinates present; reported accuracy ≤ `checkin.maxAccuracyMeters`. → `LOCATION_REQUIRED` / `LOCATION_INACCURATE`
- **BR-3.6 Distance.** Great-circle distance between device position and place position ≤
  effective radius (BR-2). → `TOO_FAR_FROM_PLACE` (the error carries distance and allowed radius)
- **BR-3.7 Rate limits.** Viewer has fewer than `checkin.maxPerHour` check-ins in the last
  hour and fewer than `checkin.maxPerDay` in the current app-timezone day. Deleted check-ins count. → `RATE_LIMITED`
- **BR-3.8 Cooldown (not an error).** If the viewer has another check-in at the same place
  (including deleted ones) in the last `checkin.samePlaceCooldownHours`, the check-in is saved
  with `scoringEligible = false`, reason `SAME_PLACE_COOLDOWN`.
- **BR-3.9 Implausible travel (not an error).** Compare with the viewer's previous check-in:
  if distance > `checkin.minDistanceForSpeedCheckKm` and implied speed > `checkin.maxSpeedKmh`,
  save with `scoringEligible = false`, reason `IMPLAUSIBLE_TRAVEL`, and flag it for moderation.
- **BR-3.10 Mocked location (not an error).** If the client reports a mocked location, treat as BR-3.9 with reason `MOCKED_LOCATION`.
- **BR-3.11** The device position sent for validation is stored only on the check-in record
  for audit; it is never exposed through the API (MOD-4).

## BR-4 Points

- **BR-4.1 Rules table.** Point values come from the `point_rule` table (SEED_CATALOG §2).
- **BR-4.2 Ledger.** Every change to a user's points is one `point_transaction` row:
  user, signed amount, reason code, source type, source id, month (`YYYY-MM` of creation),
  created-at. Totals are always derivable from the ledger.
- **BR-4.3 Idempotency key.** `(user, reason, source type, source id)` is unique. Awarding
  twice for the same source is impossible at the database level.
- **BR-4.4 Check-in awards** (only if scoring-eligible):
  - `CHECKIN_BASE` — source: the check-in.
  - `CHECKIN_WITH_PHOTO` — if the check-in has ≥ 1 photo at creation time. Source: the check-in.
  - `FIRST_VISIT_PLACE` — if the viewer has no other non-deleted valid check-in at this place. Source: the (user, place) pair.
  - `FIRST_VISIT_CITY` — same logic for the city. Source: the (user, city) pair.
  - `FIRST_VISIT_COUNTRY` — same logic for the country. Source: the (user, country) pair.
- **BR-4.5 Badge awards.** Earning a badge awards that badge's `rewardPoints` (default by
  tier: `BADGE_STANDARD`, `BADGE_SPECIAL`). Source: the earned-badge record. Hometown badges
  and monthly winner badges award 0 points.
- **BR-4.6 Challenge awards.** Completing a challenge awards its `rewardPoints`. Source: the user-challenge record.
- **BR-4.7 Totals.** `user_stats.total_points` and `user_monthly_points(user, month).points`
  are maintained in the same transaction as the ledger row. Each stores
  `last_changed_at` for tie-breaking (BR-10.4).
- **BR-4.8** Photo bonus and photo-related progress are decided at creation. Editing a
  check-in later (adding or removing photos) never changes points or progress.
- **BR-4.9** No API operation lets a non-admin set, add or remove points directly (ABU-8).

## BR-5 Check-in side effects

All of the following happen in one database transaction with the check-in insert. If any
step fails, nothing is saved.

1. Insert check-in (server timestamp) and attach photos.
2. Update `user_place_visit(user, place)`: visit count, first and last visit timestamps.
3. Update `user_stats`: total check-ins; unique places, cities, countries when they change.
4. Award points (BR-4.4).
5. Evaluate badges (BR-7); award badge points.
6. Update challenge progress (BR-9); award challenge points; grant reward badges.
7. Re-run step 5 once if step 6 granted a badge (badge-count rules), without double awards.
8. Create in-app notifications for the viewer's own achievements (badge earned, challenge completed).

The mutation result returned to the client contains everything needed for the celebration
screen (CHK-12, CHK-13): the check-in, `scoringEligible` and reason, a points breakdown
(reason + amount lines and total), newly earned badges, newly completed challenges, and
updated progress of active challenges.

Push delivery and other slow work happens after commit and never rolls the check-in back.

## BR-6 Editing and deleting a check-in

- **BR-6.1** Only the owner may edit (caption, photos) or delete. Others get `FORBIDDEN`. Admins may remove content through the admin API.
- **BR-6.2** Deletion is a soft delete (`deleted_at`). Deleted check-ins disappear from every
  read API but still count for cooldown and rate limits (prevents delete-and-repeat farming).
- **BR-6.3 Point reversal on delete.** For each positive transaction whose source is this
  check-in (`CHECKIN_BASE`, `CHECKIN_WITH_PHOTO`), insert a negative `REVERSAL` transaction.
  Decrement `user_place_visit.visit_count`; if it reaches 0, reverse `FIRST_VISIT_PLACE`.
  If the user has no remaining non-deleted valid check-in in the city or country, reverse
  `FIRST_VISIT_CITY` / `FIRST_VISIT_COUNTRY`. A later check-in can earn these bonuses again.
- **BR-6.4 Monthly effect.** A reversal reduces total points. It reduces monthly points only
  if the original award's month is still open (not finalized, BR-11). Finalized months never change.
- **BR-6.5 Badges are never revoked.** Earned badges and their points stay.
- **BR-6.6 Challenges.** Progress of the user's *active* (not completed) challenges is
  recomputed from the remaining check-ins. Completed challenges and their rewards stay.
- **BR-6.7 Counters** in `user_stats` are updated in the same transaction. Likes, comments and
  notifications that pointed at the check-in are removed or made inert.

## BR-7 Badges

- **BR-7.1 Data-driven.** Badge definitions are rows (SEED_CATALOG §3), not code: code, names
  and descriptions per language, group (`LANDMARK`, `CITY`, `ACHIEVEMENT`, `MONTHLY`), tier
  (`STANDARD`, `SPECIAL`), rule type, rule parameters, reward points, artwork key,
  `inCollection`, active flag. Adding a badge with an existing rule type requires no deploy (ADM-9).
- **BR-7.2 Collection.** Exactly the badges with `inCollection = true` form the "x / 50" collection. Monthly winner badges and hometown badges are outside it.
- **BR-7.3 Rule types** (minimum set):
  - `LANDMARK_ZONE(lat, lng, radiusMeters)` — a valid check-in at any place whose position lies inside the zone.
  - `CITY_VISIT(countryCode, provinceCode)` — first valid check-in in that city.
  - `FIRST_CHECKIN` — first scoring-eligible check-in.
  - `DISTINCT_PLACES(n)`, `DISTINCT_CITIES(n)`, `DISTINCT_COUNTRIES(n)`, `ALL_TR_PROVINCES` (81 of 81).
  - `NIGHT_CHECKINS(n, fromHour, toHour)`, `PHOTO_CHECKINS(n)`.
  - `CATEGORY_DISTINCT_PLACES(categories, n)`.
  - `MONTHLY_RANK(rank)` — granted only by the monthly close job (BR-11).
- **BR-7.4** Landmark and city rules need a *valid* check-in that carries no moderation flag (not `MOCKED_LOCATION` or `IMPLAUSIBLE_TRAVEL`; a same-place cooldown is fine), and a flagged check-in earns them neither then nor later. Count-based rules count *scoring-eligible* check-ins only. (Clarified in P5-03, D-080.)
- **BR-7.5 Once only.** `(user, badge)` is unique. Monthly winner badges are unique per `(user, badge, month)`.
- **BR-7.6 Progress.** For every count-based badge the API returns `current` and `target` so the
  collection screen can show progress (BDG-8). Landmark and city badges report 0/1 or 1/1.
- **BR-7.7 Evaluation trigger.** After every scoring event for a user (check-in created,
  challenge completed). Evaluation is idempotent.
- **BR-7.8** A place detail response lists the active badges obtainable there (PLC-1, PLC-2):
  landmark zones containing the place and the city badge of its city.

## BR-8 Hometown badge

- **BR-8.1** A user may set one hometown from the 81 Turkish provinces (SEED_CATALOG §4) or clear it.
- **BR-8.2** It is a profile attribute, not an earned badge: no points, no notification, no check-in needed, not in the collection.
- **BR-8.3** Changing it replaces the previous one. Stored server-side.
- **BR-8.4** Every province has its own artwork key.

## BR-9 Challenges

- **BR-9.1 Templates and instances.** A challenge *template* defines the rule, target, reward
  and recurrence (`MONTHLY` or `NONE`). A scheduler creates one *instance* per period for each
  active recurring template (e.g. "Night Traveler — December 2026"), with start and end
  timestamps. Admins can also create one-off instances. The job is idempotent and also runs at
  startup so the current period always has its instances.
- **BR-9.2 Enrollment is automatic.** Every user participates in every active instance. A
  `user_challenge` row is created on first relevant event or when challenges are listed.
- **BR-9.3 Rule types** (minimum set), all counting scoring-eligible check-ins created inside the instance period:
  - `CHECKINS_IN_HOURS(n, fromHour, toHour)` — hours in app timezone; a window may wrap midnight.
  - `PHOTO_CHECKINS(n)`.
  - `CONSECUTIVE_DAYS(n)` — at least one check-in on each of n consecutive app-timezone days. Progress = current best run inside the period.
  - `BADGES_EARNED(n)` — collection badges earned inside the period.
  - `WEEKEND_CHECKINS(n)` — Saturday or Sunday in app timezone.
  - `CATEGORY_DISTINCT_PLACES(categories, n)`.
  - `NEW_CITIES(n)` — cities visited for the first time ever, inside the period.
  - `TOTAL_CHECKINS(n)`.
- **BR-9.4 Completion** happens exactly once per (user, instance): status `COMPLETED`,
  completion time, reward points (BR-4.6), optional reward badge, notification.
- **BR-9.5 Expiry.** After `endsAt`, uncompleted rows are reported as `EXPIRED`. No reward.
- **BR-9.6 Listing.** Active = instance running and not completed. Completed = completed by
  the user (any period). Past = ended instances the user did not complete.
- **BR-9.7** Progress never exceeds the target and never goes below 0.

## BR-10 Leaderboards

- **BR-10.1 Views.** Audience `GLOBAL` or `FRIENDS`; period `THIS_MONTH` or `ALL_TIME`.
- **BR-10.2 Friends** = users the viewer follows (approved) plus the viewer.
- **BR-10.3 Score.** `ALL_TIME` uses `user_stats.total_points`. `THIS_MONTH` uses `user_monthly_points` for the current month. Users with 0 points in the period are not ranked.
- **BR-10.4 Tie-break.** Higher points first; then earlier `last_changed_at` (who reached the score first); then lower user id.
- **BR-10.5 Ranks** are dense positions 1..n under that ordering (no shared ranks).
- **BR-10.6 Viewer row.** Every response includes the viewer's own rank and points (or "unranked") regardless of the page requested.
- **BR-10.7 Exclusions.** Suspended and deleted users never appear. Users in a block
  relationship with the viewer are omitted from the viewer's results.
- **BR-10.8** Private accounts appear in leaderboards with basic identity only (avatar, name, username, points).
- **BR-10.9** Each row may carry the user's most recent monthly winner badge as the "special achievement badge" (LDB-4).

## BR-11 Monthly close

- **BR-11.1 Schedule.** Shortly after 00:00 app time on the 1st, for the month that just
  ended. It also runs at startup and finalizes any past month not yet finalized (catch-up).
- **BR-11.2 Steps, in one transaction per month:** freeze the global monthly ranking into
  `monthly_leaderboard_entry(month, rank, user, points)` for every ranked user; grant the
  monthly winner badges to ranks 1, 2 and 3 (`MONTHLY_RANK`); mark the month finalized.
- **BR-11.3 Idempotent.** A month is finalized at most once (unique month record). Re-running does nothing.
- **BR-11.4** Winner notifications (`MONTHLY_CHAMPION`) are sent after commit.
- **BR-11.5** Nothing is "reset": the new month simply has its own `user_monthly_points` rows. Total points are untouched.
- **BR-11.6** If a month has fewer than three ranked users, only the existing ranks are rewarded.

## BR-12 Follow, privacy and blocking

- **BR-12.1 Relationship of viewer V to target T**, evaluated in this order:
  `SELF` (V = T); `BLOCKED` (either has blocked the other); `FOLLOWER` (V follows T, approved);
  `REQUESTED` (pending request V→T); `NONE`.
- **BR-12.2 Follow.** Public T → follow is created immediately, T gets `NEW_FOLLOWER`.
  Private T → a follow request is created, T gets `FOLLOW_REQUEST`. Self-follow → `VALIDATION_FAILED`.
  Blocked → `NOT_FOUND`. Duplicate follow or request is a no-op that returns the current state.
  A user may create at most `follow.maxPerHour` follows and requests per one-hour window (BR-2;
  a fixed window of the in-memory limiter, D-022, so a burst can straddle two windows).
  Only an operation that really creates a follow or a request counts; a no-op repeat or a
  refused call does not. Beyond the limit → `RATE_LIMITED` with `retryAfterSeconds`
  (added in P6-02, D-088).
- **BR-12.3 Requests.** T may accept (creates the follow, V gets `FOLLOW_REQUEST_ACCEPTED`) or
  reject (request deleted, no notification). V may cancel a pending request.
- **BR-12.4 Unfollow** deletes the follow. T may also remove a follower.
- **BR-12.5 Counts** (`followers`, `following`) are maintained transactionally and count approved follows only.
  They include follows the viewer cannot see (a block in either direction, a suspended account), so
  a count can exceed the visible list. This residual hint is accepted: counts are not computed per
  viewer (D-066, confirmed by the P6-02 audit, D-088).
- **BR-12.6 Switching privacy.** Private → public: all pending requests are auto-accepted.
  Public → private: existing followers stay.
- **BR-12.7 Visibility matrix.**

  | Data about T | SELF | FOLLOWER | NONE / REQUESTED, T public | NONE / REQUESTED, T private | BLOCKED |
  |---|---|---|---|---|---|
  | Basic profile: avatar, cover, name, username, bio, hometown, counts, total points, privacy flag | yes | yes | yes | yes | not found |
  | Check-ins, check-in detail, photos | yes | yes | yes | no | not found |
  | Earned badges and badge progress | yes | yes | yes | no | not found |
  | Visit map and statistics | yes | yes | yes | no | not found |
  | Followers and following lists | yes | yes | yes | no | not found |
  | Social links | yes | yes | yes | no | not found |
  | Email, notification settings, blocked list, device data | yes | no | no | no | no |

  "no" means the field is absent and a `isContentHidden: true` style flag tells the client to
  show the private-account state. "not found" means the API behaves as if T does not exist.
- **BR-12.8 One enforcement point.** A single backend visibility policy component answers
  "may V see T's content?" and "may V see this check-in?". Every resolver, search, feed,
  list and count that exposes user content goes through it. It has a full matrix test.
- **BR-12.9 Blocking.** Blocking T removes follows and pending requests in both directions.
  While blocked: neither can view, find in search, follow, like or comment on the other; each
  other's likes and comments are hidden from each other; existing notifications between them are hidden.
  Unblocking restores nothing automatically.
- **BR-12.10** Suspended users are invisible to everyone except admins; their sessions are revoked.

## BR-13 Feed and content visibility

- **BR-13.1 Home feed** = non-deleted check-ins by users the viewer follows (approved) plus the
  viewer's own, newest first, cursor-paginated.
- **BR-13.2 A check-in is visible to V** if V is its owner, or the owner is not blocked/suspended
  and (owner is public or V is an approved follower).
- **BR-13.3 Place detail** lists only check-ins visible to the viewer under BR-13.2.
- **BR-13.4** Liking, commenting, viewing likers and viewing comments require BR-13.2 visibility. Otherwise `NOT_FOUND`.
- **BR-13.5** Place-level aggregate numbers (total visits, popularity) may include all users' check-ins because they reveal no identity.

## BR-14 Likes and comments

- **BR-14.1** `(user, check-in)` like is unique. Like and unlike are idempotent. The like count is maintained transactionally.
- **BR-14.2** A like by someone other than the owner creates `CHECKIN_LIKED` for the owner. Unliking removes that notification if still unread. Re-liking within 24 h does not notify again.
- **BR-14.3** Comment text is trimmed; empty → `VALIDATION_FAILED`; longer than `comment.maxLength` → `VALIDATION_FAILED`.
- **BR-14.4** Spam control: more than `comment.maxPerMinute` → `RATE_LIMITED`; the same text on the same check-in by the same user within 30 s is rejected.
- **BR-14.5** A comment can be deleted by its author or by the check-in owner. The count is maintained transactionally.
- **BR-14.6** A comment by someone other than the owner creates `CHECKIN_COMMENTED` for the owner.

## BR-15 Notifications

- **BR-15.1 Types:** `NEW_FOLLOWER`, `FOLLOW_REQUEST`, `FOLLOW_REQUEST_ACCEPTED`,
  `CHECKIN_LIKED`, `CHECKIN_COMMENTED`, `BADGE_EARNED`, `CHALLENGE_COMPLETED`, `MONTHLY_CHAMPION`.
- **BR-15.2** No notification is created when actor = recipient.
- **BR-15.3** Each notification stores recipient, type, actor (optional), target reference
  (profile, check-in, badge, challenge), created-at, read-at. The client builds localized text from type + data.
- **BR-15.4** Unread count, mark one read, mark all read.
- **BR-15.5 Preferences** are per type and control *push* delivery only. In-app notifications are always recorded.
- **BR-15.6 Push** goes through a `PushSender` port after commit. Failure to push never fails
  the business operation. Device tokens are registered per device and removed on sign-out.
- **BR-15.7** Notifications involving a user the recipient has blocked (or been blocked by) are not shown.

## BR-16 Accounts and sessions

- **BR-16.1 Registration input:** first name, last name, username, email, password, password confirmation (confirmation is checked on the client and the server).
- **BR-16.2 Username:** 3–20 characters, lowercase letters, digits, `.` and `_`; stored lowercase; unique case-insensitively; reserved words rejected.
- **BR-16.3 Email:** unique case-insensitively. Responses never reveal whether an email exists, except at registration where a duplicate is reported.
- **BR-16.4 Password:** minimum 8 characters with at least one letter and one digit; stored with a modern adaptive hash.
- **BR-16.5 Creation is atomic:** account, profile and zeroed stats rows are created in one transaction, exactly once (AUTH-5, AUTH-6).
- **BR-16.6 Email verification:** a 6-digit code emailed after registration; TTL, attempts and resend cooldown per BR-2. Sign-in before verification returns `EMAIL_NOT_VERIFIED` and allows resending.
- **BR-16.7 Sign-in:** email or username + password. Returns a short-lived access token and a rotating refresh token bound to a device/session record.
- **BR-16.8 Stay signed in:** refresh rotates the token; reuse of an old refresh token revokes the whole session family.
- **BR-16.9 Sign-out** revokes the current session and its push token.
- **BR-16.10 Forgot/reset password:** 6-digit emailed code, same limits. A successful reset or password change revokes all other sessions.
- **BR-16.11 Delete account:** requires the current password. Personal data and content
  (profile, check-ins, photos, likes, comments, follows, notifications, sessions) are permanently
  removed. Finalized monthly leaderboard rows keep rank and points with the user reference cleared.
- **BR-16.12** Brute-force protection on sign-in, code verification and reset.
- **BR-16.13 Roles:** `USER`, `ADMIN`. An initial admin is bootstrapped from configuration.

## BR-17 Media

- **BR-17.1** Photos are optimized on the device before upload (resize to a bounded long edge, compress) (QLT-8).
- **BR-17.2** The server accepts JPEG, PNG and WebP only (the client converts other formats
  such as HEIC to JPEG while optimizing), verifies the real content type, enforces
  `media.maxUploadBytes`, strips metadata (EXIF GPS in particular) and stores a display version and a thumbnail.
- **BR-17.3** An uploaded file is owned by its uploader and is "unattached" until used by a
  check-in, avatar or cover. Unattached files older than 24 h are deleted by a cleanup job.
- **BR-17.4** Storage sits behind a `MediaStorage` port (local disk in development; a non-AWS cloud bucket later).
- **BR-17.5** Media URLs for hidden content must not be obtainable through the API by users who may not see that content.

## BR-18 Places

- **BR-18.1 Identity.** A place has an internal id and optionally a provider reference
  `(provider, externalId)` that is unique. The same provider place is never stored twice (CHK-6).
- **BR-18.2 Provider port.** `PlaceProvider` offers nearby search, text search and details.
  Adapters: Google Places (needs an API key) and a local adapter that serves places already in
  the database. With no key configured the local adapter is used and everything still works.
- **BR-18.3 Upsert.** Provider results are upserted into the local `place` table with
  `lastSyncedAt`. Data older than `places.cacheRefreshDays` is refreshed on next use.
  (The team must check the provider's current terms on storing place data and adjust the
  refresh policy; record the finding in DECISIONS.)
- **BR-18.4 Category mapping.** Provider types map to the 16 categories (SEED_CATALOG §1); unknown → `OTHER`.
- **BR-18.5 Region fields.** Each place stores country code, first-level admin area, province code (Turkey only) and locality, used for city rules.
- **BR-18.6 De-duplication.** Before inserting a provider place with no known reference,
  look for an existing place within 150 m with a matching normalized name and reuse it.
- **BR-18.7 Seeded landmark places** (SEED_CATALOG §3) exist from the first migration and can be checked into without any provider.
- **BR-18.8** Users cannot create places in this version.

## BR-19 Search and explore

- **BR-19.1 User search** matches first name, last name and username (prefix and contains,
  case- and accent-insensitive). Blocked and suspended users are excluded. Private users appear with basic identity.
- **BR-19.2 Place search** by text, optionally biased to a position.
- **BR-19.3 City search** over Turkish provinces (and other cities known from stored places).
- **BR-19.4 Explore sections:** nearby places; popular places (most scoring-eligible check-ins in the last 30 days); badge-granting places (landmark zones).
- **BR-19.5 City page:** places in the city grouped by relevance (landmarks, historic/tourist categories), plus the city badge if one exists.
- **BR-19.6** All lists are paginated (QLT-9).

## BR-20 Reports, moderation and admin

- **BR-20.1 Report targets:** `USER`, `CHECKIN`, `COMMENT`, `PHOTO`. Reasons: `SPAM`,
  `INAPPROPRIATE`, `HARASSMENT`, `FAKE`, `OTHER` (+ optional note ≤ 500 chars). One open report per (reporter, target).
- **BR-20.2 Report states:** `OPEN`, `ACTIONED`, `DISMISSED`.
- **BR-20.3 Admin API** (role `ADMIN` only): list and search users; suspend and unsuspend;
  CRUD badges, challenge templates and instances, point rules, config values (BR-2),
  categories and place fields; list and resolve reports; remove a check-in, comment or photo;
  read finalized monthly leaderboards; read usage statistics (users, check-ins, active users by period).
- **BR-20.4** Every admin write is recorded in an audit log (who, what, when, before/after).
- **BR-20.5 Feedback** from Settings is stored (user, text, app version, created-at) and readable by admins.

## BR-21 Statistics

- **BR-21.1** Returned for a user (subject to BR-12.7): total check-ins, unique places, cities,
  countries, total points, monthly points, badges earned, challenges completed, most visited
  place, most visited city, longest streak of consecutive app-timezone days with a check-in,
  category distribution of visited places, Turkish provinces visited out of 81.
- **BR-21.2** Counters shown on profiles come from `user_stats`; heavier figures may be computed on demand.

## BR-22 Idempotency and concurrency

- **BR-22.1** Check-in creation is idempotent by `clientRequestId` (BR-3.2).
- **BR-22.2** Likes, follows, follow requests, blocks, badge grants, challenge completion and
  monthly close are protected by unique constraints, so concurrent duplicates cannot double-apply.
- **BR-22.3** Counter updates and ledger writes happen in the same transaction as the fact they describe.
- **BR-22.4** Two concurrent check-ins by one user must not both receive a first-visit bonus (serialize per user or rely on BR-4.3).
- **BR-22.5** Scheduled jobs are safe to run twice.

## BR-23 Errors the client must handle

Every rule violation maps to a stable machine-readable error code (API_CONTRACT §5). The
mobile app shows a localized message for each code and never shows raw server text.
