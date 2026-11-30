# Data Model

> **Status: BASELINE → LIVING.** This is the logical model the schema must express. Table and
> column names are suggestions; the invariants are binding. The backend developer owns the
> physical schema (Flyway migrations) and keeps this file in sync with it. Structural
> deviations need a DECISIONS entry.

Conventions: UUID primary keys; `created_at` / `updated_at` as UTC instants; soft delete only
where stated; foreign keys with explicit `ON DELETE` behavior; unique constraints are the
enforcement mechanism for idempotency (BR-22).

The "PRD name" column maps to the model names in PRD §28 (DATA-2).

---

## 1. Identity and profile

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `user_account` | User | id, email, username, password_hash, role, email_verified_at, suspended_at, created_at | email unique (case-insensitive); username unique (case-insensitive) |
| `user_profile` | User | user_id (PK, FK), first_name, last_name, bio, avatar_media_id, cover_media_id, is_private, hometown_province_code, language | exactly one per account, created in the same transaction (BR-16.5) |
| `user_stats` | User | user_id (PK), total_points, points_last_changed_at, checkin_count, unique_place_count, city_count, country_count, badge_count, follower_count, following_count, challenge_completed_count | one per account; all start at 0 (AUTH-6) |
| `social_link` | SocialLink | id, user_id, platform, url | unique (user, platform) |
| `verification_code` | — | id, user_id, purpose (EMAIL_VERIFY, PASSWORD_RESET), code_hash, expires_at, attempts, consumed_at, last_sent_at | one active code per (user, purpose) |
| `user_session` | — | id, user_id, refresh_token_hash, family_id, device_label, push_token, platform, created_at, last_used_at, revoked_at | refresh hash unique; reuse revokes the family (BR-16.8) |
| `notification_preference` | — | user_id, type, push_enabled | unique (user, type) |

## 2. Places

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `place_category` | — | code (PK), name_tr, name_en, checkin_radius_m (optional fixed radius, NULL for all seeds), radius_class (`DEFAULT` or `WIDE`, V19), sort_order | 16 seeded rows (V6), in the order of SEED_CATALOG section 1 |
| `province` | HometownBadge | code (PK, `01`–`81`), name, artwork_key | 81 seeded rows |
| `place` | Place | id, provider (`SEED`, `GOOGLE`), external_id, name, name_normalized, search_text, category_code, latitude, longitude, address, locality, admin_area, province_code, country_code, photo_url, photo_attribution, checkin_radius_m (override), last_synced_at, checkin_count_30d, created_at | unique (provider, external_id) where external_id is not null (BR-18.1); B-tree on (latitude, longitude); `photo_url` and `photo_attribution` replace the baseline `photo_ref`; `name_normalized` and `search_text` are the folded forms used for matching (V6) |

## 3. Check-ins

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `checkin` | CheckIn | id, user_id, place_id, caption, client_request_id, device_lat, device_lng, device_accuracy_m, device_mocked, distance_m, scoring_eligible, ineligible_reason, moderation_flag, awards, like_count, comment_count, created_at, edited_at, deleted_at | unique (user_id, client_request_id); device_* never exposed (BR-3.11); `device_mocked`, `moderation_flag`, `awards` and `edited_at` were added by P3-03 (see section 10, "Check-ins (V8, P3-03)") |
| `checkin_photo` | CheckInPhoto | checkin_id, position, media_id | the photo limit is a runtime setting (`checkin.maxPhotos`); primary key (checkin, position); a media object is in at most one row (the baseline `id` column was dropped, section 10) |
| `user_place_visit` | — | user_id, place_id, visit_count, first_visit_at, last_visit_at | PK (user, place); visit_count counts non-deleted valid check-ins |
| `media_object` | CheckInPhoto | id, owner_id, storage_key, thumb_key, content_type, width, height, bytes, attached_to_type, attached_to_id, created_at | unattached objects expire (BR-17.3) |

Indexes needed at minimum: check-ins by (user, created_at desc), by (place, created_at
desc), and a feed-friendly index on created_at.

## 4. Social

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `user_follow` | UserFollow | follower_id, followee_id, created_at | PK (follower, followee); follower ≠ followee (V9, P4-02) |
| `follow_request` | FollowRequest | requester_id, target_id, created_at | PK (requester, target); never coexists with a follow for the same pair (V9, P4-02) |
| `user_block` | BlockedUser | blocker_id, blocked_id, created_at | PK (blocker, blocked); blocker ≠ blocked (V9, P4-02) |
| `checkin_like` | Like | user_id, checkin_id, created_at | PK (user, checkin) (V10, P4-03) |
| `comment` | Comment | id, checkin_id, author_id, body, created_at, deleted_at | body non-empty (the limit is a runtime setting) (V10, P4-03) |

## 5. Notifications

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `notification` | Notification | id, recipient_id, type, actor_id, target_type, target_id, data (json), created_at, read_at | recipient ≠ actor; index (recipient, created_at desc) and on unread |

## 6. Gamification

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `point_rule` | — | code (PK), amount | seeded (SEED_CATALOG §2) |
| `point_transaction` | PointTransaction | id, user_id, amount, reason, source_type, source_id, month, affects_month, reverses_id, created_at | unique (user, reason, source_type, source_id); append-only |
| `user_monthly_points` | MonthlyLeaderboard | user_id, month, points, last_changed_at | PK (user, month) |
| `badge` | Badge | id, code, badge_group, tier, rule_type, rule_params (jsonb), reward_points (null = tier default), artwork_key, in_collection, active, sort_order, name_tr/en, month_name_tr/en, description_tr/en, created_at | code and sort_order unique; deviations in section 10 "Badges (V14, P5-03)" |
| `earned_badge` | EarnedBadge, MonthlyWinnerBadge | id, user_id, badge_id, month (null except monthly badges), earned_at, source_checkin_id (set null when the check-in is hard-deleted) | `UNIQUE NULLS NOT DISTINCT (user_id, badge_id, month)` |
| `challenge_template` | Challenge | id, code, rule_type, target, rule_params (jsonb), reward_points, reward_badge_id, recurrence, active, name_tr/en, created_at | code unique; deviations in section 10 "Challenges (V15, P5-04)" |
| `challenge` (instance) | Challenge | id, template_id, period_key (null for a one-off), title_tr/en, rule_type, target, rule_params, reward_points, reward_badge_id (snapshots), starts_at, ends_at, created_at | `UNIQUE (template_id, period_key)` |
| `user_challenge` | UserChallenge | user_id, challenge_id, progress, target, status (ACTIVE or COMPLETED), completed_at, created_at, updated_at | PK (user, challenge); completed at most once; `0 <= progress <= target` |
| `monthly_close` | MonthlyLeaderboard | month (PK), finalized_at | at most one row per month (BR-11.3) |
| `monthly_leaderboard_entry` | MonthlyLeaderboard | month (FK to `monthly_close`, cascade), rank, user_id (nullable, **no foreign key**: cleared on account deletion), points, last_changed_at (the tie-break time at the freeze) | PK (month, rank); written only by the monthly close; deviations in section 10 "Leaderboards and the monthly close (V16, P5-05)" |

## 7. Moderation and administration

| Entity | PRD name | Key fields | Invariants |
|---|---|---|---|
| `report` | Report | id, reporter_id, subject_user_id, target_type, target_id, reason, note, status, resolved_by, resolved_at, resolution_note, created_at | one OPEN report per (reporter, target); `subject_user_id` was added by P4-05 (see section 10) |
| `feedback` | — | id, user_id, body, app_version, created_at | — |
| `app_config` | — | key (PK), value, updated_by, updated_at | typed access with defaults (BR-2) |
| `admin_audit_log` | — | id, admin_id, action, entity_type, entity_id, entity_key, before_json, after_json, created_at | append-only (a trigger refuses DELETE and every UPDATE except clearing `admin_id` and `entity_id`); see "Admin (V17, P6-01)" in section 10 |

## 8. Relationship summary

```
user_account 1─1 user_profile 1─1 user_stats
user_account 1─* checkin *─1 place *─1 place_category
checkin 1─* checkin_photo *─1 media_object
checkin 1─* checkin_like, comment
user_account *─* user_account   via user_follow, follow_request, user_block
user_account 1─* point_transaction, earned_badge, user_challenge, notification
badge 1─* earned_badge        challenge_template 1─* challenge 1─* user_challenge
place *─1 province (Turkey only)      user_profile *─1 province (hometown)
```

## 9. Account deletion effects (BR-16.11)

Delete: profile, stats, sessions, codes, preferences, social links, check-ins with photos and
media, likes, comments, follows, requests, blocks, notifications (as recipient or actor),
point transactions, monthly points, earned badges, user challenges, reports filed by the user.
Keep with the user reference cleared: finalized `monthly_leaderboard_entry` rows, audit log
rows. Counters on other users and on check-ins are corrected in the same operation.

## 10. Current schema notes

*(Maintained by the backend developer: migration list, deviations from the baseline, index notes.)*

Migrations are Flyway SQL files in `backend/src/main/resources/db/migration`; Hibernate runs with
`ddl-auto=validate` and never creates schema.

| Version | File | Content |
|---|---|---|
| V1 | `V1__baseline_app_config.sql` | `app_config` (key PK, value, updated_by UUID without a foreign key yet, updated_at `timestamptz`) |
| V2 | `V2__identity.sql` | `user_account`, `user_profile`, `user_stats`, `verification_code`, `user_session`; foreign key `app_config.updated_by` to `user_account` (`ON DELETE SET NULL`) |
| V3 | `V3__media_object.sql` | `media_object` (owner, two random storage keys, dimensions, attachment, `created_at`) with the partial index the cleanup job scans |
| V4 | `V4__profile.sql` | `province` (the 81 rows of SEED_CATALOG section 4), the remaining `user_profile` columns (`bio`, `avatar_media_id`, `cover_media_id`, `is_private`, `hometown_province_code`) with their foreign keys, `social_link` |
| V5 | `V5__settings_feedback.sql` | `notification_preference`, `feedback` |
| V6 | `V6__place.sql` | `place_category` (the 16 seeded rows), `place`, `user_place_visit` |
| V7 | `V7__seed_landmark_places.sql` | the 25 landmark places of SEED_CATALOG section 3.1 (provider `SEED`) |
| V8 | `V8__checkin.sql` | `checkin` (with its audit, moderation and awards columns), `checkin_photo`, and the indexes of the check-in queries |
| V9 | `V9__social.sql` | `user_follow`, `follow_request`, `user_block` with their indexes, and a non-negative check on the two follow counters of `user_stats` |
| V10 | `V10__likes_comments.sql` | `checkin_like`, `comment` with the indexes of their lists and spam lookups |
| V11 | `V11__notifications.sql` | `notification`, `checkin_like_notice`, `push_token` with the indexes of the list, the unread count and the token lookups |
| V12 | `V12__search_reports.sql` | the SQL function `gezgin_fold`, the index `ix_checkin_popular`, and `report` with its indexes |
| V13 | `V13__points.sql` | `point_rule` (7 seeded rows), `point_transaction`, `user_monthly_points`, `monthly_close`, and a non-negative check on `user_stats.total_points` |
| V14 | `V14__badges.sql` | `badge` (53 seeded rows: the 50 of the collection and the 3 monthly winner badges), `earned_badge`, the foreign key `notification.badge_id` to `badge`, and `checkin.photo_count` |
| V15 | `V15__challenges.sql` | `challenge_template` (12 seeded rows), `challenge`, `user_challenge`, `ix_notification_challenge` |
| V16 | `V16__leaderboard.sql` | `monthly_leaderboard_entry`, `ix_monthly_leaderboard_entry_user`, `ix_user_stats_rank` |
| V17 | `V17__admin.sql` | `admin_audit_log` with its append-only trigger and indexes, `place.active`, `place.admin_edited` and `place.admin_fields`, `place_category.icon_key` and `active`, `report.resolution_note`, `ix_user_account_created`, `ix_user_session_created`, `ix_checkin_flagged_page` |
| V18 | `V18__push_receipt.sql` | `push_receipt` (Expo ticket id, token, send time) and its index on `sent_at` |
| V19 | `V19__category_radius_class.sql` | `place_category.radius_class`, derived from the old radius: `WIDE` where it was 1000 (the seven wide-area categories of SEED_CATALOG section 1), otherwise `DEFAULT`. The seeded radii 200 and 1000 are set to NULL so that the class settings decide; any other value is kept as a fixed category radius (P6-07, D-092) |

- `app_config` holds only overrides. A missing row means the default declared in code
  (`com.gezgin.common.settings.Settings`, one entry per BR-2 key) applies. Reads go through
  `RuntimeSettings`; writes through `RuntimeSettings.set`, which invalidates the in-memory cache
  after commit. `updated_by` references `user_account` since V2 (`ON DELETE SET NULL`).

### Identity tables (V2, P2-02)

- `user_account`: email and username are stored normalized (trimmed, lowercase); uniqueness is enforced by the
  unique indexes `uq_user_account_email` and `uq_user_account_username` on `lower(...)`, the final guard against
  concurrent duplicate registrations (mapped to `EMAIL_TAKEN` / `USERNAME_TAKEN`). `role` is `USER` or `ADMIN`
  (check constraint). `password_hash` holds an Argon2id hash with its parameters embedded.
- `user_profile` had only the columns identity needs (first and last name, language) in V2; V4 added the other profile columns of
  section 1. `user_stats` has every counter of section 1, all `0`. Both rows are
  created with the account in one transaction (BR-16.5) and cascade on delete.
- `verification_code`: one row per (user, purpose), enforced by `uq_verification_code_user_purpose`; issuing a code
  replaces it (new HMAC-SHA-256 hash keyed with the server secret, `attempts = 0`, `consumed_at = null`). A code
  with `attempts >= auth.codeMaxAttempts` is invalid until replaced.
- `user_session`: one row per refresh token generation. Rows of one sign-in share `family_id`, which is the `sid`
  claim of access tokens. `refresh_token_hash` (SHA-256 hex) is unique. Rotation sets `rotated_at` on the old row and
  inserts the next one with a new `expires_at` (sliding); `revoked_at` ends a whole family. A session is usable while
  its family has a row with `rotated_at IS NULL AND revoked_at IS NULL` (index `ix_user_session_family`). Columns
  beyond section 1: `expires_at`, `rotated_at`.
- All identity tables reference `user_account` with `ON DELETE CASCADE`; `app_config.updated_by` uses `SET NULL`.

### Account deletion hook (BR-16.11)

Deletion is extensible through `com.gezgin.identity.AccountDataEraser`: every module that owns personal data or
content of a user (media, check-ins, social, gamification, notifications, moderation, ...) registers a Spring bean
implementing `erase(UUID userId)`. `deleteAccount` verifies the password, calls all erasers in `@Order` inside one
transaction (a failure rolls everything back), then deletes the `user_account` row; identity's own tables follow by
cascade. Rows that section 9 keeps with the user reference cleared are handled by the owning module's eraser.
A module that stores files removes them after commit, not inside `erase`.

### Profile, media and settings tables (V3 to V5, P2-05)

- `province`: `code` is `CHAR(2)` with a check for `01` to `81`; names are unique; `artwork_key` is `hometown-<code>`. Seeded by the
  migration itself (idempotent by being a migration); a test compares the table with SEED_CATALOG section 4.
  `user_profile.hometown_province_code` references it with `ON DELETE SET NULL`.
- `user_profile.bio` is `VARCHAR(160)`, null when empty; `is_private` defaults to false. `avatar_media_id` and `cover_media_id`
  reference `media_object` with `ON DELETE SET NULL`.
- `media_object`: `storage_key` and `thumb_key` are unique random 256-bit keys (43 URL-safe characters); `bytes` is the size of the
  display version; `content_type` is always `image/jpeg` (D-023). `attached_to_type` is `AVATAR`, `COVER` or `CHECKIN` and
  `attached_to_id` the user id or the check-in id; both are null while the object is unattached (a check constraint ties them
  together). `owner_id` cascades on account deletion, and the media eraser also removes the files. Replacing or clearing an
  avatar or cover deletes the old row at once; only never-used uploads wait for the 24 hour cleanup.
- `social_link`: unique (user, platform), `url` at most 200 characters, platform checked against the seven values.
- `notification_preference`: primary key (user, type); only overrides are stored, a missing row means push is on.
- `feedback`: `body` at most 2000, `app_version` at most 32. Section 9 does not list feedback; it is deleted with the account
  (free text may contain personal data) through its eraser, and the foreign key cascades as a backstop.
- Account deletion erasers (`@Order`): media 10 (rows now, files after commit), check-ins 15, profile 20 (social links), social 25
  (follows, requests and blocks, with the counters of other users), notification 30, moderation 40 (feedback).

### Places (V6 and V7, P3-02)

- `place_category`: since V19 (P6-07) a category carries a `radius_class` (`WIDE` or `DEFAULT`, SEED_CATALOG section 1) instead of a fixed
  radius; `checkin_radius_m` stays as an optional fixed radius and is NULL for all 16 seeds. V19 keeps a value other than 200 or 1000 as that fixed radius (a hand-edited non-seeded database) and takes the class from the old value (1000 gives WIDE, otherwise DEFAULT). The effective check-in radius is place
  override (`place.checkin_radius_m`), else the category's fixed radius, else the setting of its class: `checkin.wideAreaRadiusMeters`
  (WIDE) or `checkin.defaultRadiusMeters` (DEFAULT), both read at runtime (`com.gezgin.place.EffectiveRadius`, read through
  `PlaceDirectory.find`), so an admin config edit changes the next check-in. With the default settings the values are 1000 and 200 as
  before. Seeded landmarks keep their zone radius as the place override. `sort_order` fixes the order of the category list.
- `place`: uniqueness of the provider reference is the partial unique index `uq_place_provider_external` (BR-18.1); the upsert of a
  provider place is one `INSERT ... ON CONFLICT (provider, external_id) DO UPDATE`, so concurrent upserts cannot create a duplicate.
  Before an unknown reference is inserted, a stored place within 150 m with the same folded name is reused (BR-18.6, `PlaceStore`).
  Coordinates are `double precision` with range checks; `ix_place_lat_lng` serves the bounding-box prefilter, the exact distance is
  the haversine of ARCHITECTURE section 3.4 (`GeoSql`, tested against `GeoDistance`). `country_code` is upper case (check);
  `province_code` references `province` and is set for Turkish places by matching the first-level admin area name with the 81
  provinces. Text matching uses the folded columns `name_normalized` (name) and `search_text` (name, English name of landmarks,
  address, locality, admin area), written by the application with `TextFolding`; the migration seeds the same forms and a test
  compares them. Searches scan with `LIKE` (no trigram index: PostgreSQL extensions are not assumed and the table holds the seeds
  and the places users searched near).
- Landmark seeds: id derived as `md5('gezgin-seed-place:' || code)::uuid`, `external_id` the landmark code (`LM_*`),
  `checkin_radius_m` the zone radius, `admin_area` the province name. The positions are the verified ones (two differ from the
  catalog baseline: `LM_TOPKAPI`, `LM_SAFRANBOLU`); P5-03 builds the badge zones on these rows.
- `user_place_visit`: primary key (user, place); `user_id` cascades with the account (D-049: the row only holds the user's own
  counter and dates, so no eraser is needed); `place_id` has no cascade (a place with visits is never deleted). P3-03 writes it in
  the check-in transaction, place detail reads it. `ix_user_place_visit_place` serves per-place counts. P3-07 reads the whole set of one user (the visit map) through the primary key; no index was added (no migration in P3-07).

### Check-ins (V8, P3-03)

- `checkin`: one row per valid check-in, soft-deleted by `deleted_at` (BR-6.2); the row stays so deleted check-ins keep counting for
  the cooldown, the rate limits and the implausible-travel comparison. `user_id` cascades with the account (the check-in eraser,
  order 15, removes the rows explicitly first); `place_id` has no cascade. `caption` is `TEXT` because its limit is a runtime
  setting; it is trimmed and null when empty. Created times are stored with microsecond precision (the application truncates the
  clock instant), which is also the precision of list cursors.
- Deviations from section 3: `device_mocked` (the mocked flag of BR-3.10) is stored with the position and accuracy for audit; the
  device columns are `NOT NULL` because a saved check-in always has a position and an accuracy; `distance_m` is the measured
  distance rounded up to whole meters; `edited_at` is D-056; `moderation_flag` (`IMPLAUSIBLE_TRAVEL` or `MOCKED_LOCATION`, null
  otherwise) is the list that P4-05 and P6-01 read (partial index `ix_checkin_flagged`) and is independent of the reported
  `ineligible_reason` (a check-in that is both mocked and in cooldown reports `MOCKED_LOCATION` and is flagged; a cooldown alone
  is not flagged); `awards` (`jsonb`, `{}` by default) is the snapshot of what Phase 5 awarded to the check-in (points lines, badge
  ids, completed challenge ids, challenge progress) so a replay (BR-3.2) reproduces the original result; check constraint
  `ck_checkin_reason` ties `scoring_eligible` to `ineligible_reason`; `like_count` and `comment_count` exist from the start for
  Phase 4 and are maintained since P4-03 (section "Likes and comments (V10, P4-03)").
- `checkin_photo`: primary key (`checkin_id`, `position`) replaces the baseline surrogate `id` (nothing references a photo row);
  `media_id` is unique and references `media_object` with `ON DELETE CASCADE`, so deleting the media (replacement, account
  deletion) removes the row. A check-in's photos are deleted with the check-in on soft delete (rows now, files after commit).
- Indexes: `ix_checkin_user_created (user_id, created_at DESC, id DESC)` (journal, rate limits, previous check-in, all including deleted
  rows), `ix_checkin_user_place_created (user_id, place_id, created_at DESC)` (cooldown, visits at one place),
  `ix_checkin_place_created (place_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` (place lists),
  `ix_checkin_created (created_at DESC, id DESC) WHERE deleted_at IS NULL` (feed), `ix_checkin_flagged` (moderation).
- `user_place_visit` (V6) is written by the check-in pipeline: an upsert on create, a recount from the remaining non-deleted check-ins
  on delete (a place with none has no row, so a row always means at least one visit). `user_stats` counters are maintained in the same
  transaction: `checkin_count` counts every non-deleted valid check-in (also non-scoring ones); `unique_place_count` changes when a visit row
  appears or disappears; `city_count` and `country_count` change when no other visited place shares the city (BR-1.3: the plate
  code in Turkey, a place without province has no city; elsewhere country code and first-level area, case-insensitive) or the country.
- Serialization and lock order: every create, edit and delete of a user's check-ins takes the same locks in the same order: the
  `user_account` row (`FOR NO KEY UPDATE`: it waits for account deletion, which locks the row `FOR UPDATE`, but not for foreign-key
  `FOR KEY SHARE` locks), then the `user_stats` row (`FOR UPDATE`), then the check-in row, then media rows. Concurrent check-ins of one
  user run one after the other (BR-22.3, BR-22.4), a duplicate request finds the first one's row, and an account deletion racing a
  check-in call cannot deadlock: the call either completes and is then erased, or fails cleanly as `UNAUTHENTICATED` / `NOT_FOUND`.
  The unique constraint `uq_checkin_user_request` is the final guard.
- Account deletion: the media eraser (order 10) removes the user's media rows, which cascades to `checkin_photo`, and queues the
  files; the check-in eraser (order 15) then deletes the check-ins, and the likes and comments on them go by cascade. The likes and
  comments of the user on check-ins of other users are erased and their counters corrected by the feed eraser (order 26, section
  "Likes and comments (V10, P4-03)"). `place.checkin_count_30d` is not maintained: popular places are computed from `checkin` (section "Search and reports (V12, P4-05)").

### Social tables (V9, P4-02)

- `user_follow (follower_id, followee_id, created_at)`, `follow_request (requester_id, target_id, created_at)` and
  `user_block (blocker_id, blocked_id, created_at)`: composite primary keys (a duplicate cannot be inserted however many requests race,
  BR-22.2), `CHECK (a <> b)` against a self row, both columns reference `user_account` with `ON DELETE CASCADE` (the social eraser
  deletes the rows explicitly first so that the counters of the other users are corrected). `created_at` is stored in whole
  microseconds (the application truncates the clock), the precision of the list cursors.
- Indexes, one for each direction of each list: `ix_user_follow_followee (followee_id, created_at DESC, follower_id DESC)` (followers),
  `ix_user_follow_follower (follower_id, created_at DESC, followee_id DESC)` (following), `ix_follow_request_target (target_id,
  created_at DESC, requester_id DESC)` (incoming requests; the primary key serves "requests I sent"), `ix_user_block_blocked
  (blocked_id, blocker_id)` ("who blocked X", the policy lookup) and `ix_user_block_blocker (blocker_id, created_at DESC, blocked_id
  DESC)` (the blocked list). The primary key of each table serves the pair lookups of the policy.
- "A request never coexists with a follow for the same pair": enforced by the operations (every operation that creates a follow
  deletes the request of the pair in the same transaction, under the account locks), not by a constraint.
- Counters: `user_stats.follower_count` and `following_count` count approved follows only (BR-12.5); `ck_user_stats_follow_counts`
  rejects a negative value. Each is changed with an atomic `UPDATE ... SET x = x + delta` only when its row was really inserted or
  deleted (`INSERT ... ON CONFLICT DO NOTHING` and `DELETE` report it), in the same transaction.
- Lock order (no two paths lock in opposite orders). Every transaction that takes several of these takes them in this order and
  never goes back:
  1. The deletion lock: an advisory transaction lock taken by `AccountDataEraser.prepare` (social: `SocialGraph.beforeErase`) at the
     very start of `deleteAccount`, before anything is locked. Account deletions run one after the other. A wrong password is
     verified before this point (from a plain read), so only a real deletion queues for it.
  2. The graph lock: an advisory transaction lock, shared by every pair operation (follow, unfollow, remove, cancel, accept, reject,
     block, unblock) and exclusive for a privacy switch to public that finds pending requests.
  3. `user_account` rows `FOR NO KEY UPDATE`, in ascending id order within one statement (`ORDER BY id`). Account deletion locks its
     own row `FOR UPDATE` (the password check), a privacy switch to public with requests locks the owner and every requester.
  4. `user_stats` rows `FOR UPDATE`, in ascending id order within one statement (`SocialRepository.lockStats`; Java's `UUID`
     ordering differs from PostgreSQL's and is never used for locking). Every counter change locks the rows it changes first,
     including the two rows of one follow, and the eraser locks its own row too (the cascade deletes it).
  5. `checkin` rows, then media rows (check-in create, edit and delete; they start with their own account row and own stats row).
  Rule for future erasers that change rows of other users (P4-03 likes and comments with their counters on check-ins of others, and
  any later one): take a lock in `prepare` that serializes them with each other (the same deletion lock, or one of their own taken
  there), and inside `erase` follow the order above: first delete or lock own rows that others may wait for, then lock the rows of
  other users in ascending order, then change them. The likes and comments eraser runs at order 26, after the social eraser (see
  "Likes and comments (V10, P4-03)").
  A privacy switch to public reads the pending requests before it locks the owner's row; when it finds requests there after the lock
  (one appeared in between) it throws `SocialGraph.PrivacyLockRetry` and `ProfileService.setPrivacy` runs the whole switch again in
  a new transaction, which then takes the exclusive branch. Consequences: a follow cannot read the privacy flag that a concurrent
  switch is about to change, a block cannot leave a follow behind, and an account deleted meanwhile makes the operation `NOT_FOUND`.
- Account deletion: the social eraser (`@Order(25)`, after check-ins 15 and profile 20, before notifications 30) removes every row
  that involves the user and subtracts them from the counters of the followers and followees in the same transaction. The likes and
  comments eraser (P4-03, order 26) runs after it, because it locks check-in rows and every statistics row comes before every check-in row.

### Likes and comments (V10, P4-03)

- `checkin_like (user_id, checkin_id, created_at)`: primary key (`user_id`, `checkin_id`), so a duplicate cannot be inserted however many
  requests race (BR-14.1, BR-22.2); both columns cascade (account, check-in). Index `ix_checkin_like_checkin (checkin_id, created_at
  DESC, user_id DESC)` is the keyset order of the likers list; the primary key serves "did the viewer like these check-ins" (one statement
  per page, `CheckInViewAssembler`).
- `comment (id, checkin_id, author_id, body, created_at, deleted_at)`: `body` is trimmed text (`CHECK (btrim(body) <> '')`; the length limit
  is the runtime setting `comment.maxLength`, never a column limit). Deviation from "deleted comment is removed": a deleted comment keeps
  its row (`deleted_at`), so that deleting it again stays a success for its author and the check-in owner (API_CONTRACT), the per-minute
  limit keeps counting it (deleting does not give the limit back, BR-14.4), and a report can still point at it. Only live rows are listed
  and counted. Indexes: `ix_comment_checkin (checkin_id, created_at, id) WHERE deleted_at IS NULL` (the list, oldest first) and
  `ix_comment_author (author_id, created_at DESC)` (rate limit, duplicate lookup, erasure).
- Counters: `checkin.like_count` and `comment_count` change with `UPDATE ... SET x = x + delta` in the transaction of the change, only
  when a row was really inserted, deleted or soft-deleted (`INSERT ... ON CONFLICT DO NOTHING` and `DELETE` report it); the check
  constraints reject a negative value. They equal a recount of `checkin_like` rows and live `comment` rows (the tests assert it after
  every concurrent scenario). They count rows of hidden users too (blocked, suspended), so they may exceed the lists (D-064).
- BR-6.7 (decision): a soft-deleted check-in keeps its likes and comments as **inert** rows. Every read goes through the check-in first
  (`CheckInDirectory.findVisible` / `lockVisible`, which treat a deleted check-in as unknown), so nothing reaches them, and the counters
  keep equal to the rows. They go for good with the check-in row (account deletion) or with the account of the liker or author.
- BR-12.9 (decision): a block deletes no like and no comment. Likes and comments between the pair are hidden through the visibility
  policy (`foundSql` on the liker or author, in both directions) and nobody can like or comment on the other's check-ins (the check-in is
  `NOT_FOUND`); unblocking restores the visibility without any copy of data. The counters keep counting them.
- Lock order for a like, an unlike, a comment and a comment deletion (`CheckInDirectory.lockVisible`), consistent with the order above:
  the viewer's `user_account` row `FOR NO KEY UPDATE` (waits for the viewer's own deletion; one user's likes and comments run one after the
  other, so the spam limits are exact), then the owner's `user_account` row `FOR KEY SHARE` (waits for the owner's deletion, never for
  other likers: a transaction that holds the check-in row and then needs the owner's row, for example a notification that references the
  owner, would otherwise deadlock with that deletion, which holds the row and wants the check-in), then the `checkin` row `FOR UPDATE`; the
  like, comment and counter statements come after. A check-in delete takes account, statistics, check-in in that order, so the two paths
  are compatible and a like cannot land on a check-in being deleted. Why the viewer and owner rows cannot cycle although the pair is not
  taken in ascending id order: `FOR KEY SHARE` on the owner's row conflicts only with `FOR UPDATE`, which only account deletion takes
  (every other path uses `FOR NO KEY UPDATE` or `FOR KEY SHARE`, which do not conflict with it), and a deletion holds nothing that a liker
  wants before it has the owner's or the viewer's row (deletions run one after the other behind their advisory locks, and the viewer's
  `FOR NO KEY UPDATE` is taken first), so the only wait edge is "liker waits for a deletion that waits for no liker".
- Account deletion: `FeedAccountEraser` (`@Order(26)`, after the social eraser 25). `prepare` takes its own advisory lock (before any row
  lock). `erase` locks the check-ins of other users on which the user has a like or a live comment in ascending id order, deletes the
  likes and all comments of the user (`RETURNING` reports what was really deleted and whether a comment was still counted) and subtracts
  them from the counters. Likes and comments on the user's own check-ins go with those check-ins (the check-in eraser, order 15). It runs
  after the social eraser because that one locks statistics rows of other users and this one locks check-in rows of other users; the other
  order would break "statistics before check-ins" (a check-in delete of the same owner holds the statistics row and waits for the
  check-in row).
- Cross-module reads: `CheckInRepository` reads `checkin_like` for `viewerHasLiked` (a plain `SELECT`), because the check-in module cannot
  depend on the feed module (the feed module depends on it through `CheckInDirectory`).

### Notifications and push (V11, P4-04)

- `notification (id, recipient_id, type, actor_id, checkin_id, comment_id, badge_id, challenge_id, month, created_at, read_at)`.
  Deviation from section 5 (`target_type`, `target_id`, `data` json): one nullable column per reference, because the API has exactly
  these references (API_CONTRACT section 10, table of the eight types) and a column can be a foreign key. `recipient_id`, `actor_id`,
  `checkin_id` and `comment_id` reference their tables with `ON DELETE CASCADE`; `badge_id` (V14) and `challenge_id` (V15, `fk_notification_challenge`, `ON DELETE CASCADE`) reference their tables; `month` is `YYYY-MM`. Checks: `type` is one of the eight values and `actor_id` is null
  or different from `recipient_id` (BR-15.2). Indexes: `ix_notification_recipient (recipient_id, created_at DESC, id DESC)` is the keyset
  order of the list, `ix_notification_recipient_unread (recipient_id) WHERE read_at IS NULL` the unread count, and partial indexes on
  `actor_id`, `checkin_id` and `comment_id` serve deletion and the unlike removal.
- Visibility (BR-15.7, D-064, D-069) is decided **at read time**, not by cleaning up rows: one SQL predicate
  (`NotificationRepository.VISIBLE`) keeps a notification only while its actor exists for the recipient (`VisibilityPolicy.foundSql`: not
  blocked either way, not suspended), its check-in is not soft-deleted and its comment is not soft-deleted. The list, `notification(id)`,
  `markNotificationRead` and the unread count all use it, so the count is exactly the unread rows of the list. Unblocking brings the
  notifications back; nothing is lost by a block. Embedded users, check-ins and comments are then built through the policy-checked
  directories; a node that cannot be built is dropped.
- `checkin_like_notice (checkin_id, liker_id, notified_at)`, primary key (`checkin_id`, `liker_id`): the memory of BR-14.2. An unlike
  deletes the like row, so "a re-like within 24 hours does not notify again" needs its own record of when a like last notified. A like
  claims the row with one `INSERT ... ON CONFLICT DO UPDATE ... WHERE notified_at <= :cutoff` (atomic: true only when it inserted or
  renewed it); the window is `gezgin.notification.like-renotify-hours` (24). An unlike deletes the unread `CHECKIN_LIKED` notification of
  that like and keeps the memory. Decision: a re-like within the window therefore leaves the owner without a notification even when the
  unlike removed the unread one; that is the literal rule.
- `push_token (token, user_id, platform, session_family_id, created_at, updated_at)`: the token (at most 255 characters) is the primary key,
  so a device belongs to one account at a time and registering it from another account moves it (`ON CONFLICT (token) DO UPDATE`).
  Decision (instead of `user_session.push_token`, section 1): a per-session column cannot hold several devices of one session, cannot move
  between accounts and is lost with every rotation. `session_family_id` is the `sid` of the session that registered the token; it has no
  foreign key because a family id is not unique in `user_session`. `user_session.push_token` stays in the schema, unused. BR-16.9: the
  identity module publishes `SessionsRevoked` in the transaction of every revocation (sign-out, refresh token reuse, password reset and
  change) and the notification module deletes the tokens of those families in the same transaction. Rotation keeps the family, so a token
  survives it.
- Account deletion: `NotificationAccountEraser` (`@Order(30)`) deletes the user's preferences, the notifications where the user is recipient
  or actor, the user's like memory and the user's push tokens. It changes no counter and takes no account, statistics or check-in row lock,
  only deletes rows of its own tables by key, so it does not take part in the lock order above. Notifications on check-ins of the user
  disappear earlier through the cascade of the check-in eraser (15).
- `push_receipt (receipt_id, token, sent_at)` (V18, P6-05, D-071): the Expo ticket of every accepted push, kept until its receipt is read (about
  15 minutes after sending), until the token disappears, or until `gezgin.push.receipts.max-age` (24 hours). `receipt_id` is the primary key (a
  ticket is stored once); `token` is plain text without a foreign key, because the row is only useful while the token exists and a vanished
  token makes it moot (`PushReceiptService.poll` deletes such rows first). A `DeviceNotRegistered` receipt deletes the token from `push_token`.
  Nothing in it is personal beyond the device token, and it holds no text of a notification. Account deletion needs no hook: the poll
  removes the orphaned rows. `docs/ops/PUSH.md` describes the flow.
- Savepoints: the event listeners run in the business transaction, so each creates its notification behind a database `SAVEPOINT` and rolls
  back to it on any failure (the JPA transaction manager has no nested transactions). A problem undoes only the notification (and its like
  memory) and is logged by exception type; the like, comment or follow commits. `NotificationDirectory.create` is deliberately not
  `@Transactional`, because an exception passing a transaction proxy would mark the business transaction rollback-only.

### Search and reports (V12, P4-05)

- `gezgin_fold(text)` is the SQL twin of `TextFolding.fold`: the letters I, dotted capital I, dotless i and i become `i`; sharp s, o-slash, d-stroke and
  l-stroke get plain forms; accents are dropped after NFD; lower case; whitespace collapsed and trimmed. User and city names are matched with it at
  query time (`gezgin_fold(first_name) LIKE ...`), so no search column has to be maintained when a profile changes. `TextFoldingSqlIT` proves it equals
  the Java function on Turkish and other Latin text. It does not use an index: like the place search (D-057) the searches scan with `LIKE`; revisit with
  a trigram index when the user table is large and an extension is acceptable. Case folding of non-Latin scripts follows the database locale.
- Popular places: decision, compute instead of maintain. `place.checkin_count_30d` (V6) stays in the table and is **unused**: a rolling 30-day window
  needs a periodic job to decay it, and the count is cheap from the check-ins. The count is one grouped subquery over `checkin` (not deleted,
  `scoring_eligible`, `created_at >=` now minus 30 days, joined with accounts that are not suspended). `ix_checkin_popular (created_at, place_id) WHERE
  deleted_at IS NULL AND scoring_eligible` serves the range scan. Check-ins of private and blocking users count (a global aggregate that reveals no
  identity, BR-13.5); suspended accounts do not. If the scan outgrows a request, move the count into the column with a job and keep every query.
- `report (id, reporter_id, subject_user_id, target_type, target_id, reason, note, status, resolved_by, resolved_at, created_at)`. Deviation from section 7:
  `subject_user_id` is the owner of the reported content (the reported user for `USER`; the check-in owner for `CHECKIN` and `PHOTO`; the comment author
  for `COMMENT`). `target_id` has no foreign key (it points to one of four tables; a photo is its media id). Checks: the four target types, the five
  reasons, the three states, `note` at most 500 characters, and `ck_report_resolution` (an OPEN report has no `resolved_at` or `resolved_by`, a resolved
  one has `resolved_at`). `uq_report_open (reporter_id, target_type, target_id) WHERE status = 'OPEN'` is BR-20.1: the insert is `ON CONFLICT ... DO
  NOTHING`, and the loser answers the existing report. Other indexes: `ix_report_reporter_created` (the rate limit), `ix_report_status_created` (the
  admin list of P6-01), `ix_report_target` and `ix_report_subject`. `reporter_id` and `subject_user_id` cascade with the account; `resolved_by` is set
  to null when the admin's account goes.
- Report lock order: `reportContent` takes only the reporter's `user_account` row `FOR NO KEY UPDATE` (step 3 of the lock order in "Social tables"),
  after the read-only visibility checks and before the insert, so one reporter's reports are serialized (the limit counts exactly) and it waits for
  that account's deletion. It touches no statistics, check-in or media row.
- Account deletion (section 9): `ReportAccountEraser` (`@Order(40)`, next to the feedback eraser) deletes the reports the user filed **and** the reports
  about the user (`subject_user_id`), which means the reports about the user's check-ins, comments and photos too: that content is erased with the
  account, so there is nothing left for an administrator to act on, and a report's note is text written about the user. It deletes by key only and takes
  no lock of the lock order. A report about content that is only soft-deleted (a deleted check-in or comment) stays until its owner's account goes.
- Runtime settings added by P4-05 (BR-2 keys added in P4-05, D-073; `Settings`, read through `RuntimeSettings`): `explore.previewSize` (default 10, used clamped to 1 to 10) and `report.maxPerHour` (default 10, sliding hour). P6-02 (D-088) added `follow.maxPerHour` (default 60, 0 to 1000): follows and requests one user may create in an hour, counted by the in-memory limiter, so no table changed.

### Points (V13, P5-02)

- `point_rule (code PK, amount)`: the seven rules that have a fixed amount (`CHECKIN_BASE` 10, `FIRST_VISIT_PLACE` 15, `CHECKIN_WITH_PHOTO` 5,
  `FIRST_VISIT_CITY` 50, `FIRST_VISIT_COUNTRY` 100, `BADGE_STANDARD` 50, `BADGE_SPECIAL` 100). `CHALLENGE_COMPLETED` (the amount is on the challenge) and
  `REVERSAL` (the negative of what it takes back) have no row. Code reads amounts through `PointRules` on every use, never caches them, so P6-01
  can edit them; an amount of 0 awards nothing.
- `point_transaction`: append-only (no update path exists); `amount <> 0`; `uq_point_transaction_source (user_id, reason, source_type, source_id)` is the
  BR-4.3 idempotency key. Deviations from the section 6 sketch: `source_id` is `VARCHAR(200)` (not a UUID: some sources are pairs), and
  `affects_month` is new. `ck_point_transaction_reversal` ties `reason = 'REVERSAL'` to a negative amount, `source_type = 'REVERSAL'` and a
  non-null `reverses_id`. Indexes: `ix_point_transaction_user_created (user_id, created_at DESC, id DESC)` (history keyset),
  `ix_point_transaction_checkin (user_id, source_id) WHERE source_type = 'CHECKIN'` (reversal lookup), `uq_point_transaction_reverses (reverses_id)`
  (a transaction is reversed at most once).
- **Source ids.** `CHECKIN`: the check-in id (`CHECKIN_BASE`, `CHECKIN_WITH_PHOTO`). `EARNED_BADGE`: the earned-badge id (P5-03). `USER_CHALLENGE`:
  the challenge id (the user is part of the key; P5-04). `REVERSAL`: the id of the transaction it takes back, so each transaction is reversed once
  and one check-in's two reversals do not collide. The first-visit pairs have no row of their own, so their source id is
  `<generation>:<key>` with source type `PLACE` (key: the place id), `CITY` (key: the BR-1.3 city key, lower-cased: `34`, `de:berlin`) or
  `COUNTRY` (key: the upper-case country code). Generation 1 is the first award of the pair; when a later check-in earns the bonus again after its
  reversal (BR-6.3: "a later check-in can earn these bonuses again") the new row has generation 2, then 3 and so on. A new generation is created only
  when the latest one is reversed, under the user's lock, so a pair never holds two live awards, and two racing requests compute the same generation
  and meet the unique key. The key is compared as the text after the first colon, so keys with colons cannot be confused with generations.
- **Months.** `month` (`YYYY-MM`, app timezone, BR-1.2) is the month of creation. `affects_month` is the monthly total the row changed: the award's
  month; for a reversal the month of the original award while that month is open, and NULL once it is finalized (BR-6.4). Therefore
  `user_stats.total_points` = the sum of `amount` of the user's rows and `user_monthly_points(user, m).points` = the sum of `amount` of the rows with
  `affects_month = m` (asserted by `PointsIT` after every scenario). `last_changed_at` of both totals is the time of the last change (BR-4.7, tie-break
  BR-10.4); it is set with `GREATEST(existing, new)` and the 5-argument `award` reads the clock after taking the user lock, so a request that queued behind another one never moves it backwards; `user_stats.points_last_changed_at` exists since V2. `ck_user_stats_points` and `points >= 0` on the monthly row keep a bug from going
  negative silently (the transaction fails instead).
- **Finalized months.** `monthly_close (month PK, finalized_at)` is created now and **written by the monthly close (P5-05)**, one row per month (BR-11.3).
  `PointLedger.reverse` runs three separate statements: lock the monthly row `SELECT ... FROM user_monthly_points WHERE user_id = ? AND month = ?
  FOR UPDATE`, then `SELECT EXISTS (SELECT 1 FROM monthly_close WHERE month = ?)` (a fresh snapshot after the lock, so it sees a close that
  committed while the lock was awaited; a single `UPDATE ... NOT EXISTS` would not, under READ COMMITTED), then update the row or skip it. The
  total in `user_stats` always drops.
  **Contract for P5-05 (one transaction per month, BR-11.2).** In this order: (1) insert the `monthly_close` row; (2) lock every
  `user_monthly_points` row of the month (`FOR UPDATE` or `FOR SHARE`, ascending `user_id`); (3) only now read the rows and freeze the ranking, grant
  the winner badges and finish. Close first: a reversal waits at its row lock and, after the close commits, sees the marker and leaves the month alone.
  Reversal first: the close waits for that reversal and reads the reduced value. Lock order: statistics rows come before monthly rows (the check-in path
  holds statistics first and then takes a monthly row), so the close must not hold a month lock while it needs a `user_stats` row. It does not need
  one: winner badges award 0 points and do not count in `badge_count` (D-074); if that ever changes, lock the statistics rows first.
  **Implemented by P5-05** (see "Leaderboards and the monthly close (V16, P5-05)"): the procedure above was refined (a month gate, the winners' statistics rows first) and a late award for a closed month is recorded in the ledger and the total but changes no monthly row.
- **Award path and locks.** Every ledger write first locks the account row `FOR NO KEY UPDATE` and then the `user_stats` row `FOR UPDATE` (what the
  check-in already holds; a job takes them itself, `PointRepository.lockStats`), then inserts the row, then updates the total and the monthly row.
  This is the order of "Lock order" above, so an account deletion (account row, then statistics row) never meets a job in the opposite order. If the
  account is gone the award is a no-op returning 0.
- **Listeners and ordering** (D-060): `CheckInPointsListener` (`@Order(GamificationOrder.POINTS)`, 100; badges 200 and challenges 300, see "Challenges (V15, P5-04)").
  Created: only for a scoring-eligible check-in, `CHECKIN_BASE`, `CHECKIN_WITH_PHOTO` (photo count at creation), then the three first-visit awards from the
  event flags; what was recorded is added to `CheckInAwards`. Deleted: reverses the live awards of the check-in, then the live first-visit award of a place,
  city or country that is no longer visited. Badges and challenge rewards are never reversed (BR-6.5, BR-6.6).
- Account deletion: `PointsAccountEraser` (`@Order(12)`): locks the user's account and statistics rows and deletes the ledger and the monthly rows (the
  self-reference `reverses_id` is deleted with its row in one statement). Finalized leaderboard rows (`monthly_leaderboard_entry`, P5-05) keep their
  entry with the user reference cleared.

### Badges (V14, P5-03)

- **`badge`** (BR-7.1: definitions are data). `badge_group` (`LANDMARK`, `CITY`, `ACHIEVEMENT`, `MONTHLY`), `tier` (`STANDARD`, `SPECIAL`), `rule_type` (the 11 types of BR-7.3), `rule_params jsonb`, `reward_points`
  (**null means the default of the tier**: `point_rule` `BADGE_STANDARD` or `BADGE_SPECIAL`, read at use, so editing the rule changes every badge that follows it; a number overrides
  it; monthly winner badges are seeded with 0 and always award 0), `artwork_key` (the code lower-cased with `_` replaced by `-`, D-074; check `^[a-z0-9]+(-[a-z0-9]+)*$`), `in_collection`, `active`,
  `sort_order` (unique: the catalog order of SEED_CATALOG section 3, monthly badges 51 to 53), the four texts per language (`month_name_*` is the pattern of a monthly badge earned for a month,
  `{month}` replaced by "Kasım 2026"; `name_*` is the generic name). Constraints: `ck_badge_monthly` (group `MONTHLY` exactly when the rule is `MONTHLY_RANK`) and `ck_badge_monthly_not_collected`
  (BR-7.2). Ids of the seed are `md5('gezgin-badge:' || code)::uuid`; the seed is `INSERT ... ON CONFLICT DO NOTHING`, so it is idempotent. The 25 landmark rows take their zone from the seeded
  landmark place of V7 (position and check-in radius), so they equal SEED_CATALOG 3.1 (a test compares them).
- **Rule parameters** (`rule_params`; a definition whose parameters do not parse is logged by code and ignored, never an error for a check-in; unknown keys are rejected):
  `LANDMARK_ZONE {lat, lng, radiusMeters}`; `CITY_VISIT {countryCode, provinceCode}` (Turkey, plate code) or `{countryCode, adminArea}` (elsewhere, case-insensitive);
  `FIRST_CHECKIN {}`; `DISTINCT_PLACES`, `DISTINCT_CITIES`, `DISTINCT_COUNTRIES`, `PHOTO_CHECKINS` `{n}`; `ALL_TR_PROVINCES {}` (the target is the number of rows of `province`, 81);
  `NIGHT_CHECKINS {n, fromHour, toHour}` (hours of the app time zone, the window is `[fromHour, toHour)` and wraps midnight when `fromHour > toHour`); `CATEGORY_DISTINCT_PLACES {categories: [codes], n}`;
  `MONTHLY_RANK {rank}` (granted only by the monthly close, never evaluated).
- **`earned_badge`**: `uq_earned_badge UNIQUE NULLS NOT DISTINCT (user_id, badge_id, month)` is the BR-7.5 and BR-22.2 guard (an ordinary badge has `month` null, a monthly winner badge one row per
  month). `badge_id` has no cascade (a badge with history is deactivated, never deleted); `user_id` cascades; `source_checkin_id` is `ON DELETE SET NULL` (BR-6.5: the badge stays when the check-in goes;
  a soft-deleted check-in keeps its row and the reference). Indexes: `ix_earned_badge_badge`, `ix_earned_badge_user_month` (a user's monthly badges, partial), `ix_earned_badge_checkin` (partial).
- **Foreign key** `fk_notification_badge` (`notification.badge_id` to `badge`, `ON DELETE CASCADE`), the one V11 left open.
- **`checkin.photo_count`** (new, default 0, backfilled from `checkin_photo`): the photos at creation (BR-4.8). `PHOTO_CHECKINS` counts check-ins with `photo_count >= 1`, so editing photos later never
  changes progress; the points path still decides its photo bonus from the event.
- **What counts.** Count rules (`FIRST_CHECKIN`, the `DISTINCT_*` rules, `ALL_TR_PROVINCES`, `NIGHT_CHECKINS`, `PHOTO_CHECKINS`, `CATEGORY_DISTINCT_PLACES`) count the user's **scoring-eligible, non-deleted**
  check-ins (BR-7.4, BR-1.5) and are evaluated only when the check-in being created is scoring-eligible. `LANDMARK_ZONE` and `CITY_VISIT` need a **valid** check-in (BR-1.4) **without a moderation flag**: a check-in whose reason is `MOCKED_LOCATION` or `IMPLAUSIBLE_TRAVEL`
  earns no landmark or city badge, now or retroactively (also not when moderation clears the flag later), while a `SAME_PLACE_COOLDOWN` check-in stays valid for them. Then the place of the new check-in
  inside the zone (distance from the zone centre to the place position `<=` the radius, `GeoDistance`, the rule behind `Place.grantsBadge`) or in the city. Cities as in BR-1.3.
- **`user_stats.badge_count`** counts earned **collection** badges only (D-074), incremented in the grant transaction under the statistics row lock; monthly winner badges are not counted.
- **Evaluation and locks.** `CheckInBadgeListener` (`@Order(GamificationOrder.BADGES)`, 200) calls `BadgeEngine.evaluateCheckIn` in the check-in transaction. Every grant first calls
  `PointRepository.lockStats` (account `FOR NO KEY UPDATE`, then statistics `FOR UPDATE`: the order of "Lock order"), so one user's grants are serialized and an account deletion is waited for; then it
  inserts `earned_badge` (a conflict means "already earned": nothing else happens), increments `badge_count`, awards the points through `PointLedger.award` (reason `BADGE_STANDARD` or `BADGE_SPECIAL`,
  source `EARNED_BADGE` with the earned-badge id; the amount is the badge's own number or the tier rule; 0 is a no-op), adds the badge id and the points line to the check-in's `CheckInAwards`, and creates
  `BADGE_EARNED` through `NotificationDirectory.createSafely` (a savepoint: a notification problem never fails the check-in). Public engine API for P5-04 and P5-05: `reevaluate` (BR-5 step 7, idempotent),
  `grantReward` (a challenge's reward badge, with points and notification) and `grantMonthlyWinner(user, rank, month, at)` (once per month, 0 points, no `BADGE_EARNED`, not counted).
- **Account deletion**: `BadgeAccountEraser` (`@Order(13)`, between the points eraser 12 and the check-in eraser 15) takes the account and statistics locks and deletes the user's `earned_badge` rows; the
  cascade on `user_id` is only the safety net.
- **One source of the landmark zone (decided in P6-01).** The zone of a landmark is the `LANDMARK_ZONE` parameters of its active badge, and nothing else: `Place.obtainableBadges`, `Place.grantsBadge` (`LandmarkZones`, fed by `PlaceRepository.landmarkZones`), the SQL twin `ExploreRepository.GRANTS_BADGE` and the engine all read `badge.rule_params` of the active `LANDMARK_ZONE` badges, so an administrator's zone edit moves them together in the one transaction of the badge update. The seeded landmark places of V7 are ordinary places again (their position and check-in radius are place data; `BadgeQueries` still finds the place of a landmark badge by its code). For the seed the two agreed already (tests check all 25 landmarks and rings of places around them), so nothing changed for existing data; a deactivated landmark badge no longer makes places grant a badge, matching what is offered.
- **`earnedCount` after a deactivation (decided in P6-01).** `user_stats.badge_count` counts the holders' ordinary badges of the **active collection** (D-074 counted every collection badge ever earned; this narrows it so the number never exceeds the earned rows the collection list shows). `BadgeAdmin.update` adjusts it in the same transaction when a badge enters or leaves that set (`active` or `in_collection` changes): every holder (`earned_badge.month IS NULL`) gets one less or one more, the statistics rows locked in ascending id order by one statement (step 4 of "Lock order"). Earned rows are never touched and `BadgeEngine.grantReward` refuses an inactive badge, so the counter and the list cannot drift. A bare SQL `UPDATE badge SET active = false` (a test) does not adjust it; `BadgesIT` pins that.

### Challenges (V15, P5-04)

- **`challenge_template`** (BR-9.1: definitions are data). `rule_type` (the eight types of BR-9.3), `target` (what the progress must reach, `> 0`), `rule_params jsonb` (the other parameters, below), `reward_points` (BR-4.6, `>= 0`; 0 completes
  without a ledger row), `reward_badge_id` (optional, references `badge`; the seed has none), `recurrence` (`MONTHLY` or `NONE`), `active`, `name_tr` and `name_en`. The condition text is built from the rule (`ChallengeTexts`), so it is not stored.
  Deviations from the section 6 sketch: the target is its own column and is not repeated in `rule_params`; no description columns. Ids of the 12 seeded templates (SEED_CATALOG section 5) are `md5('gezgin-challenge:' || code)::uuid`; the seed is
  `INSERT ... ON CONFLICT (code) DO NOTHING`, so it is idempotent (a test compares the rows with the catalog table).
- **Rule parameters** (`rule_params`; a template or instance whose parameters do not parse is logged and ignored, never an error for a check-in; unknown keys are rejected; a key the type does not use is rejected):
  `CHECKINS_IN_HOURS {fromHour, toHour}` (hours of the app time zone, `[fromHour, toHour)`, wraps midnight when `fromHour > toHour`, `fromHour <> toHour`); `CATEGORY_DISTINCT_PLACES {categories: [codes]}`; every other type `{}`.
  All of them count the user's **scoring-eligible, non-deleted** check-ins whose `created_at` lies in `[starts_at, ends_at)` (BR-1.5, BR-9.3): `TOTAL_CHECKINS` the check-ins; `PHOTO_CHECKINS` those with `photo_count >= 1` (photos at creation, BR-4.8);
  `CHECKINS_IN_HOURS` those in the hour window; `WEEKEND_CHECKINS` those on a Saturday or Sunday (ISO day 6 or 7); `CONSECUTIVE_DAYS` the longest run of consecutive calendar days with at least one such check-in (several on one day count once, CHL-5; progress is
  the best run in the period, so a gap never loses it); `CATEGORY_DISTINCT_PLACES` the distinct places of the categories; `BADGES_EARNED` the earned **collection** badges (`earned_badge.month IS NULL`, `badge.in_collection`) with `earned_at` in the
  window; `NEW_CITIES` the distinct cities (BR-1.3) with such a check-in in the window where the user has **no check-in at all, deleted ones included**, created before `starts_at` (so deleting an old check-in never makes a city new again, BR-6.2).
  Days and hours are the app time zone's (`created_at AT TIME ZONE :zone`).
- **`challenge`** (instance). One row per template and window, with a **snapshot** of the rule type, target, parameters, reward points and reward badge, so editing a template never changes a running or finished instance, and the titles `title_tr` and `title_en`
  ("Night Traveler — January 2026"). `period_key` is the app-timezone month `YYYY-MM` of a monthly instance and NULL for a one-off one (an admin-created instance, P6-01). A one-off instance is created by `ChallengeInstanceService.createOneOff` (P6-01, D-082): an explicit window, the template's names unless titles are given, and the same snapshot of rule and reward, inserted without a period key (so the unique key never conflicts). `uq_challenge_template_period UNIQUE (template_id, period_key)` is the idempotency guard
  of the job (BR-22.5; it ignores NULL, so a template may have several one-off instances). The window is `[starts_at, ends_at)`: the month in the app time zone (UTC+3, so January 2026 is `2025-12-31T21:00Z` to `2026-01-31T21:00Z`); a check-in created at
  `ends_at` belongs to the next period. Indexes: `ix_challenge_ends (ends_at, starts_at)` serves "running at a moment" and the past list, `ix_challenge_template`, `ix_challenge_reward_badge` (partial).
- **`user_challenge`**. **Rows are created lazily** (BR-9.2): by the first check-in that moves the user's progress above 0 (or completes), never by a listing; an instance without a row means progress 0 and the lists show it that way. A recount at the user's next
  scoring check-in also counts check-ins created before the row (or the instance) existed. `status` is `ACTIVE` or `COMPLETED`; **expiry is a read-time rule** (BR-9.5): an `ACTIVE` row of an instance whose `ends_at` has passed, or a missing row, is reported as `EXPIRED`
  and listed in `PAST`; nothing is stored and no expiry job exists, so there is nothing to run twice. Constraints: `ck_user_challenge_progress` (`0 <= progress <= target`, BR-9.7), `ck_user_challenge_completed` (`status = 'COMPLETED'` exactly when `completed_at` is set, and then
  `progress = target`), the primary key `(user_id, challenge_id)`. `user_id` and `challenge_id` cascade. Indexes: `ix_user_challenge_challenge` (the cascade), `ix_user_challenge_completed (user_id, completed_at DESC, challenge_id DESC) WHERE status = 'COMPLETED'` (the completed list).
- **The job and the catch-up** (`ChallengeInstanceService`, run by `ChallengeInstanceJob`): `ensureInstances` creates, for every active `MONTHLY` template, the instances from the month **after its latest instance** up to the **current month** of the app time zone (a template
  without an instance gets the current month only). It runs at startup (`ApplicationReadyEvent`) and then every `gezgin.challenges.generation-interval` (default `PT1H`, so a new month has its instances within the hour; the tests set `PT24H` so it never fires during a test). Each
  insert is guarded by the unique key, so a second run, a run on every node and two racing runs create nothing twice (tested with concurrent threads); a failure is logged by exception name and retried at the next interval, and a template that cannot be read is skipped. A month
  missed during a downtime is created as a past instance (nobody could progress in it; it shows in `PAST` for users whose account is older than its end).
- **Progress and completion** (`CheckInChallengeListener`, `@Order(GamificationOrder.CHALLENGES)`, 300; `ChallengeEngine`). For a **scoring-eligible** check-in the engine first locks the account and statistics rows (`PointRepository.lockStats`, the order of "Lock order": one
  user's check-ins, completions and an account deletion run one after the other), then for every instance running at the check-in's `created_at` **recounts** the progress from the stored check-ins (`ChallengeMetrics`: one statement per distinct measure and window; never
  an increment, so creation and deletion share the code and a repeat changes nothing). A changed progress is saved (`ON CONFLICT ... DO UPDATE ... WHERE status = 'ACTIVE'`, a completed row is never touched) and recorded in `CheckInAwards.setChallengeProgress`. A count
  that reaches the target completes the row by one conditional statement (`INSERT ... ON CONFLICT DO UPDATE ... WHERE status = 'ACTIVE'`; exactly one caller sees one affected row, BR-9.4), and only that caller: counts `user_stats.challenge_completed_count`, awards
  `PointLedger.award(CHALLENGE_COMPLETED, USER_CHALLENGE, <challenge id>, reward)` (also idempotent by the BR-4.3 key), adds the id and the points line to `CheckInAwards`, creates the `CHALLENGE_COMPLETED` notification through
  `NotificationDirectory.createSafely` (savepoint), and grants the reward badge with `BadgeEngine.grantReward`. If a reward badge was granted, `BadgeEngine.reevaluate` runs once (BR-5 step 7) and the badge-counting challenges are looked at again
  (a round ends when it grants no badge). A non-scoring check-in never reaches any of it. A user's ledger source for a challenge is the **instance id** (the user is part of the key).
- **Deletion** (BR-6.6): `CheckInDeleted` at order 300, for a scoring check-in only, recounts the user's `ACTIVE` rows of instances running now; a deletion can only lower a count and never completes one (a count that reached the target is kept one below it). Completed
  challenges, their points and their badge stay; the reward is not a source of the deleted check-in, so the points reversal leaves it alone.
- **Lists (BR-9.6).** `ACTIVE` `c.starts_at <= now < c.ends_at` and not completed by the user; `COMPLETED` the user's completed rows; `PAST` `c.ends_at <= now`, not completed, and `c.ends_at > account.created_at`. Keyset on (the ordering time, id); every list is
  one statement over the `challenge` index plus the user's rows by primary key.
- **Account deletion** (section 9): `ChallengeAccountEraser` (`@Order(14)`, between the badge eraser 13 and the check-in eraser 15) takes the account and statistics locks (`PointRepository.lockStats`) and deletes the user's `user_challenge` rows; the cascade on `user_id`
  is only the safety net. Templates and instances are not user data. Notifications about challenges go with the notification eraser (30); a deleted instance would cascade its notifications (`fk_notification_challenge`).
- **Tests** isolate on `cleanDatabase`: it deletes every instance (the startup run would otherwise leave instances of the real month behind that other tests would advance), the `TEST_*` templates, and reactivates the seeded templates.
- **Generation inside the check-in (fix round 1).** The job runs on a schedule, so `ChallengeEngine` first checks `hasTemplateWithoutRunningInstance(at)` and, when an active monthly template has no instance for the check-in's moment, calls `ChallengeInstanceService.ensureInstances(at)` in the check-in transaction (property `gezgin.challenges.ensure-on-check-in`, default `true`; `false` in `application-test.yml` so other suites meet no instances, `ChallengeLazyInstancesIT` turns it on). It cannot deadlock: it holds only `challenge` rows, inserted in template code order exactly as the job does, and neither side takes a user row after them (the job takes none), so a concurrent run only waits for the first insert of the same unique key.

### Leaderboards and the monthly close (V16, P5-05)

- **Live leaderboards read no new table.** `THIS_MONTH` ranks `user_monthly_points` of the current app-timezone month, `ALL_TIME` ranks `user_stats.total_points` (BR-10.3); both use the one order of BR-10.4 (points descending, the earlier
  `last_changed_at` / `points_last_changed_at`, the lower user id; the id comparison is PostgreSQL's byte order of the `uuid`). A user with 0 points in the period is not ranked (the queries require `points > 0`, `total_points > 0`).
  `FRIENDS` is the viewer plus the approved followees (`user_follow`; a pending request is not a follow). Every row must pass the SQL predicate of the single visibility policy (`VisibilityPolicy.foundSql`: verified, not suspended, no block in either direction),
  so the exclusions of BR-10.7 are the policy's, not a second copy. `LeaderboardRepository.pageSql` and `countAheadSql` are the statements; `LeaderboardIndexIT` runs them under `EXPLAIN`.
- **Ranks (confirms D-074, recorded in API_CONTRACT section 11).** A rank is the dense position in the list the *viewer* can see. A rank that counted a user hidden from the viewer, or a gap where they were, would reveal a block (or who blocked the viewer);
  dense-over-visible reveals nothing, and the viewer's own `rank` (rows ahead of the viewer on the same predicate, plus one) always equals the position of their own row. The price: two viewers can see different ranks for one user. A page carries its rank in the cursor
  (`RankCursor`: rank of the last row, `points:micros` of its position, its user id), so the next page needs no count and stays stable when rows change in between (ranks continue from the cursor; they are recomputed from the live data only for the viewer entry).
  The frozen archive has no viewer and ranks every ranked user.
- **Indexes.** `ix_user_monthly_points_rank (month, points DESC, last_changed_at, user_id)` (V13) serves the monthly ranking; `ix_user_stats_rank (total_points DESC, COALESCE(points_last_changed_at, to_timestamp(0)), user_id) WHERE total_points > 0` (V16, an expression
  index because test data may have points without a time; the engine always sets it) serves the all-time one; the friends views drive from `user_follow_pkey (follower_id, followee_id)` and probe each friend by `user_monthly_points_pkey` / `user_stats_pkey`;
  the policy probes `user_account_pkey` and the block indexes.
- **Plans** (`LeaderboardIndexIT`, 10 000 accounts: 1 in 100 suspended, 90 % of them with total points spread over 1 to 5 000, 80 % with monthly points over 0 to 800, three follows each, the viewer following 300 and blocked both ways by 20 and 20; `ANALYZE`d; PostgreSQL 18, warm cache):

  | Statement | Plan | Time |
  |---|---|---|
  | GLOBAL THIS_MONTH, first page | `Index Only Scan using ix_user_monthly_points_rank` (51 rows read) nested with `user_account_pkey`, no sort | 0.3 ms |
  | GLOBAL THIS_MONTH, page after a cursor | the same, `Index Cond: month = '2026-01' AND points > 0 AND points <= :cp`, a few rows removed by the keyset filter | 0.3 ms |
  | GLOBAL ALL_TIME, first page | `Index Scan using ix_user_stats_rank`, no sort | 0.3 ms |
  | GLOBAL ALL_TIME, page deep in the ranking (about 700 rows after the cursor) | `Bitmap Index Scan on ix_user_stats_rank` and a top-N sort: the planner prefers it when little is left after the cursor; with many rows left it takes the ordered index scan | 3 ms |
  | FRIENDS (both periods), first page | `user_follow_pkey` or the equivalent `ix_user_follow_follower` (the planner picks either) for the 301 friend ids, `user_monthly_points_pkey` / `user_stats_pkey` per friend (about 300 probes), top-N sort | 2 ms |
  | viewer rank, GLOBAL (viewer near the top) | the ranking index counts the rows ahead | 0.2 to 1.2 ms |
  | viewer rank, GLOBAL (mid-table viewer) | a range scan over the rows ahead of the viewer, proportional to the rank | 10 ms |
  | viewer rank, FRIENDS | friends join as above | 1.4 ms |

  Two things are not index lookups at this size and are expected to change with the table sizes: the friends plans read `user_account` sequentially (the planner finds 9 901 rows cheaper than 300 probes at 10 000 users; with more users it switches to probes), and
  `user_block` is a sequential scan of 40 rows. The test asserts that the ranking indexes are used, that the follow lookup uses an index of `user_follow` (either one) and that `user_monthly_points` and `user_stats` are never scanned sequentially. Reproduce: `./gradlew test --tests '*LeaderboardIndexIT'` and read
  the `=== PLAN` blocks of the test output (`backend/build/test-results/test/TEST-com.gezgin.gamification.LeaderboardIndexIT.xml`).
- **`monthly_leaderboard_entry (month, rank, user_id, points, last_changed_at)`** (V16): the frozen ranking of a finalized month (BR-11.2). `month` references `monthly_close` with `ON DELETE CASCADE` (the entries exist exactly when the month is closed; a test that deletes the
  marker removes them), `rank >= 1`, `points > 0`, primary key `(month, rank)`. **No identity snapshot** (the brief asked for "basic identity"; BR-16.11 and section 9 keep only rank and points when the account goes, so a stored name or username would be personal data
  kept after deletion): `LeaderboardArchive` joins the live account for the admin and shows no identity once the reference is cleared. **`user_id` has no foreign key on purpose**: an entry insert would take a key-share lock on every ranked account while the close holds the
  month's row locks, the opposite of an account deletion (account row first, then the monthly rows), a deadlock; instead `PointsAccountEraser` (order 12) deletes the monthly rows and then `UPDATE monthly_leaderboard_entry SET user_id = NULL WHERE user_id = ?` through the partial
  index `ix_monthly_leaderboard_entry_user` (a close that holds the rows is waited for first, so its committed entries are cleared too; `LeaderboardErasureIT` races the two).
- **The close procedure** (`MonthlyClose`, one transaction per month, `READ COMMITTED`), the refined D-076 contract:
  1. `pg_advisory_xact_lock(CLOSE_RUNS, 0)` (one close at a time, so months are closed in order and two instances cannot interleave), then `monthly_close` is looked at: closed means done (BR-11.3).
  2. The probable winners (the top three ranked users, read without locks) get their account rows `FOR NO KEY UPDATE` and their statistics rows `FOR UPDATE`, each in ascending id order within one statement (the "Lock order" tiers 3 and 4). The winner grant
     (`BadgeEngine.grantMonthlyWinner`) takes exactly these rows, and a statistics row is never requested after a month lock is held.
  3. The **month gate**, exclusively: `pg_advisory_xact_lock(MONTH_GATE, hashtext(month))`. Every ledger award takes the same key shared after its statistics lock (`PointRepository.lockMonthGate`), so the close waits for awards of that month in flight and an award waits for a
     close in flight; an award for a month that is not being closed takes it without waiting. Then the marker: `INSERT INTO monthly_close ... ON CONFLICT DO NOTHING` (0 rows: closed meanwhile, done).
  4. `FOR SHARE` on every `user_monthly_points` row of the month with points, ascending by user id (`ORDER BY user_id FOR SHARE`: the lock node sits above the sort). A reversal (`FOR UPDATE` on the row) waits and, once the close has committed, finds the marker (`PointLedger.reverse` looks
     in a separate statement after the lock) and leaves the month alone; a reversal that ran first has already reduced the row the next statement reads.
  5. One `INSERT ... SELECT row_number() OVER (ORDER BY points DESC, last_changed_at, user_id)` freezes the ranking: dense ranks 1..n over the rows with points whose account is verified and not suspended (BR-10.7: a suspended user is not ranked and cannot win; if unsuspended
     later the frozen month does not change).
  6. Ranks 1 to 3 (fewer when fewer are ranked, BR-11.6) get their winner badge and a `MONTHLY_CHAMPION` notification (`NotificationDirectory.createSafely`, with the month and the badge id). If a winner was not among the users locked in step 2 (the top changed between the read and the locks)
     the transaction is rolled back and repeated (at most five times) instead of waiting for a statistics row while holding the month, so the close cannot deadlock with an award or a deletion.
  Either the whole month is closed or nothing is (a trigger that fails the second badge leaves no marker, no entry, no badge and no notification: `MonthlyCloseIT`).
- **Notifications and push (BR-11.4).** The notification rows are created inside the close transaction (so a rollback leaves none and they commit with the badges) and the push is handed to the notification module's after-commit dispatcher, so nothing is sent for a month that did not
  commit. A winner whose badge already existed (the grant returned empty) gets no second notification.
- **When it runs.** `MonthlyCloseJob`: once at `ApplicationReadyEvent` (catch-up) and then every `gezgin.leaderboard.close-interval` (default `PT10M`; `PT24H` in `application-test.yml`). A month is due when it has ended in Europe/Istanbul plus `gezgin.leaderboard.close-grace`
  (default `PT5M`: a check-in stamped before midnight has long committed). `closeDueMonths` walks every month from the earliest month that has monthly rows to the last due one, oldest first, skips closed ones and stops at the first failure, so a month that nobody scored in (inside
  that range) is closed with a marker and no entries and a month is never finalized before an earlier one. `closeMonth(month)` refuses (`IllegalArgumentException`) a month that is not due: a running month is never frozen.
- **Late awards for a closed month (the D-076 decision).** `PointLedger.insertAward` takes the month gate shared, then looks at `monthly_close` in a fresh statement. If the month is closed the award is still recorded in the ledger and added to `user_stats.total_points` (BR-4.7: the total is
  the sum of the ledger, and the user did earn it) but touches no monthly row: `affects_month` is NULL, exactly like the reversal of a finalized month (BR-6.4), so `user_monthly_points(user, m)` stays the sum of the ledger rows with `affects_month = m`. The frozen ranking and the
  winner badges are never changed afterwards. The alternative (refusing the award) would fail a check-in for a clock edge. The gate also makes the opposite order exact: a close that has not started waits for the award in flight and ranks its result, including a user who had no
  monthly row at all (`MonthlyCloseIT`, both cases; without the gate the row of such a user would be missed).
- **Races with a real check-in.** `CheckInMonthlyCloseRaceIT` (P5-GATE) races a real check-in creation and a real deletion against `closeMonth` in both orders at the month edge, holding the request open inside its transaction with `testsupport/CheckInTransactionGate`: the award in flight is waited for and ranked, an award or reversal after the close is late (no monthly row, frozen rank or winner badge changes), `user_monthly_points` equals the ledger rows with `affects_month`, nobody deadlocks.
- **Archive for the admin API.** `LeaderboardArchive` (public): `closedMonths()` (month, `finalizedAt`, number of ranked users, newest first) and `ranking(month, first, afterRank)` (page of the frozen ranking by rank, `first` 1 to 200, default 50; empty for a month that is not closed; the live
  `username`, `firstName`, `lastName` of the account while it exists, null after its deletion). P6-01 adds `adminMonthlyLeaderboard(month)` over it and the admin check.
- **Account deletion** is described above (the eraser clears the reference; lock order unchanged: account row, statistics row, then monthly rows and entries). A user's winner badges go with `BadgeAccountEraser` and their notifications with the notification eraser.

### Statistics (P5-06)

No migration and no new table or index: `userStatistics` reads the stored counters and the user's own rows through keys that already exist. Every statement binds the user's id, so the work is proportional to that user's data, never to the table.

- **One snapshot.** `StatisticsService.statistics` runs in one read-only `REPEATABLE READ` transaction (like the leaderboard read), so the counters, the visit rows and the check-in rows are read from the same snapshot. The visibility decision (`ProfileDirectory.user`, the single policy, BR-12.8) is read in it too; hidden content gives null before any statistic is read. About 8 short statements, none of them proportional to other users.
- **Counted set.** Every non-deleted check-in: the set of `user_stats.checkin_count`, `user_place_visit.visit_count` and the visit map. Non-scoring and flagged check-ins are travel and count (BR-21.2); rewards use scoring-eligible check-ins only (`BadgeMetrics`, `ChallengeEngine`), so the same user can have more check-ins here than a badge rule sees.
- **Statements** (`StatisticsRepository`, constants of the same name; `VisitMapRepository.CITY_GROUPS`):

  | Figure | Statement | Key it uses |
  |---|---|---|
  | counters (`totalCheckIns`, `uniquePlaces`, `citiesVisited`, `countriesVisited`, `totalPoints`, `badgesEarned`, `challengesCompleted`) | `SELECT ... FROM user_stats WHERE user_id = ?` | `user_stats_pkey` |
  | `monthlyPoints`, `month` | `SELECT points FROM user_monthly_points WHERE user_id = ? AND month = ?` (the month of the injected clock in the app time zone; 0 without a row) | `user_monthly_points_pkey` |
  | `mostVisitedPlace` | `user_place_visit` of the user ordered by `visit_count DESC, last_visit_at DESC, place_id ASC LIMIT 1` | `user_place_visit_pkey` (range), top-1 sort |
  | `mostVisitedCity` | the groups of the visit map (`CITY_GROUPS`: the one definition of BR-1.3) with `sum(visit_count)` and `max(last_visit_at)`, ordered `visit_sum DESC, last_visit_at DESC, key COLLATE "C"`, `LIMIT 1` | `user_place_visit_pkey` (range), `place_pkey`, `province_pkey`, hash aggregate |
  | `longestStreakDays` | distinct local days (`created_at AT TIME ZONE :zone`) of the non-deleted check-ins, `day - row_number()` as the island id, the largest island (0 without check-ins) | the user's range of `checkin` (`ix_checkin_user_created`, or another index that starts with `user_id`) |
  | `categoryDistribution` | distinct visited places grouped by `place.category_code`, `count DESC, category_code COLLATE "C"` | `user_place_visit_pkey` (range), `place_pkey` |
  | `provinces.visitedCodes`, `provinces.visited` | `SELECT DISTINCT province_code` of the visited places with `country_code = 'TR'`, ascending | `user_place_visit_pkey` (range), `place_pkey` |
  | `provinces.total` | `SELECT count(*) FROM province` (`BadgeRepository.provinceCount`, 81 seeded rows; the same number the provinces badge targets) | primary key, 81 rows |

- **Orders.** `uuid` compares as unsigned bytes in PostgreSQL (the order of the lower-case canonical text), so `place_id ASC` puts `00000000-...` before `ffffffff-...`; Java's `UUID.compareTo` compares signed halves and says the opposite. The contract is the database order (`StatisticsIT` pins it with two such ids). The city key is compared in byte order (`COLLATE "C"`): `'06'` before `'34'` before `'DE:Berlin'`; the category code the same way.
- **City visit count.** `sum(visit_count)` over the visited places of the city equals the user's non-deleted check-ins in the city, because `visit_count` is the number of non-deleted check-ins at the place (a delete recounts the row, a place without any has no row). A place that is in no city (a Turkish place without a province, a foreign place without a first-level area) is excluded by the same `WHERE` as the visit map, so it is never the most visited city.
- **Streak.** A day is a calendar day of `gezgin.app-timezone` (Europe/Istanbul, UTC+3): a check-in at 20:59 UTC and one at 21:00 UTC are on different days, and a run crosses month and year boundaries because the islands are over dates. Several check-ins on a day count once; a deleted check-in disappears from the days, so deleting the middle of a run splits it.
- **Plans** (`StatisticsIndexIT`: 3 000 other users with 60 check-ins each, one user with 3 000 check-ins at 300 places, `ANALYZE`d; PostgreSQL 18, warm cache). The test asserts that the key of the user is used and that no large table is scanned sequentially; it accepts any index that starts with `user_id` for the check-in range (the planner took `uq_checkin_user_request` here, `ix_checkin_user_created` has the same prefix), so a different choice among them does not fail it. Read the `=== PLAN` blocks of `backend/build/test-results/test/TEST-com.gezgin.gamification.StatisticsIndexIT.xml`.

  | Statement | Plan | Time |
  |---|---|---|
  | counters | `Index Scan using user_stats_pkey` | 0.04 ms |
  | monthly points | `Index Scan using user_monthly_points_pkey` | 0.02 ms |
  | most visited place | `Bitmap Index Scan on user_place_visit_pkey` (300 rows), top-N heapsort | 0.4 ms |
  | most visited city | the same range, hash join with `place`/`province`, `HashAggregate` over 300 rows, top-N sort | 0.7 ms |
  | longest streak | `Bitmap Index Scan` of the user's range of `checkin` (3 000 rows), sort of the days, `WindowAgg`, `HashAggregate` | 1.4 ms |
  | categories | the same range, hash join with `place`, `HashAggregate` | 0.4 ms |
  | provinces | the same range, hash join with `place`, sort, `Unique` | 0.4 ms |

  The streak reads every non-deleted check-in of the user (a user with 100 000 check-ins reads 100 000 index entries and heap rows; no index was added because the plan is proportional to the user's own data and a covering index on `(user_id, created_at) WHERE deleted_at IS NULL` would be the next step if a profile ever needs it).

### Admin (V17, P6-01)

- **`admin_audit_log`** (BR-20.4). `id`, `admin_id` (`user_account`, `ON DELETE SET NULL`), `action` (for example `BADGE_UPDATE`; the list is in `docs/ops/ADMIN_API.md`), `entity_type`,
  `entity_id` (a UUID with no foreign key, it may name any table), `entity_key` (the key or code of an entity without an id: a setting, a point rule, a category), `before_json` and `after_json`
  (`jsonb`: the **changed fields** only, with a creation having no `before_json`; ids and settings, never a name or an email of a person; free text written by an administrator, such as a report note,
  is not copied in), `created_at`. Indexes: `ix_admin_audit_created (created_at DESC, id DESC)` (the log read), `ix_admin_audit_type_created (entity_type, created_at DESC, id DESC)`,
  `ix_admin_audit_admin (admin_id, created_at DESC, id DESC) WHERE admin_id IS NOT NULL` (the filter and the foreign key), `ix_admin_audit_entity (entity_id) WHERE entity_id IS NOT NULL`.
- **Append-only.** The code has an insert (`AuditLog.record`, `Propagation.MANDATORY`, so it only runs inside the transaction of the write) and a read. `trg_admin_audit_log_guard` (`BEFORE UPDATE OR DELETE`)
  refuses every `DELETE` and every `UPDATE` except one that leaves all other columns as they are and sets `admin_id` or `entity_id` to NULL, which is exactly what an account deletion needs (the foreign key
  does the first; `AuditAccountEraser`, `@Order(45)`, does the second for the rows with `entity_type = 'USER'`). `TRUNCATE` is not a row operation and is not blocked: only the database owner or a test can
  use it. A test proves the trigger, the same-transaction rule (an audit insert that fails rolls the write back) and the clearing (`AdminAuditIT`).
- **Audit rows after an account deletion** (section 9): the rows stay; `admin_id` of the deleted administrator and `entity_id` of the deleted user are NULL, so nothing says who or to whom. Other rows name
  content ids (check-in, comment, photo, report), which are not personal data.
- **`place.active`** (default true), **`place.admin_fields`** (`TEXT[]`, the edited column names) and **`place.admin_edited`** (true when `admin_fields` is not empty). `active = false` removes the place from nearby search, text search, explore and the city lists (`PlaceRepository.FRESH`
  includes `p.active`) and from new check-ins (`PlaceRepository.findActive`, used by `CheckInService.create`); `find` (history, the detail query, deletion of an old check-in) is unchanged. `PlaceAdmin.update` adds to `admin_fields` every column it changed (`name`, `category_code`, `latitude`, `longitude`, `address`, `locality`, `admin_area`, `province_code`). `PlaceStore.upsert` freezes exactly those columns on a provider refresh (`CASE WHEN '<field>' = ANY(place.admin_fields)`); every other field, `country_code` and `last_synced_at` follow the provider, and `search_text` is rebuilt from the resulting values. So an edit survives a refresh (D-057) and no provider content older than `places.cacheRefreshDays` is served except the fields the administrator chose to own. `PlaceService.ingest` drops inactive rows, so no path that stores provider results can return a hidden place (`PlaceRow.active`). `place.checkin_radius_m` and `country_code` are not editable through the API.
- **`place_category.icon_key`** (backfilled with the lower-cased code, `-` for `_`; checked like `badge.artwork_key`) and **`active`** (default true). `placeCategories` lists the active ones; badge conditions and
  places keep naming an inactive category. The sixteen codes are a closed set (the enum of the contract), so no row is added or deleted. `PlaceRow` now carries the category's icon key so a place shows the edited key.
- **`report.resolution_note`** (`VARCHAR(500)`): the optional note of a resolution. It is about the reported user, so it goes with the report when that account is deleted (section 10, V12). `ck_report_resolution`
  still holds: `status`, `resolved_by` and `resolved_at` are written by one statement.
- **Indexes for the statistics and the lists.** `ix_user_account_created (created_at)` (accounts created in a window), `ix_user_session_created (created_at)` (sessions started or refreshed in a window: the
  "active" statistic), and `ix_checkin_flagged_page (created_at DESC, id DESC) WHERE moderation_flag IS NOT NULL AND deleted_at IS NULL` (the list of flagged check-ins pages by `(created_at, id)`; the V8 index
  `ix_checkin_flagged` has only the time and, on a small table, the planner preferred walking `ix_checkin_created` and filtering, which on a large table would read every check-in to find the few flagged ones).
  `AdminStatsIT` runs `EXPLAIN` with sequential scans disabled and asserts the index of every period and list statement: active users (`ix_user_session_created` and `ix_checkin_created`), accounts, check-ins,
  `ix_report_status_created` without a sort, `ix_checkin_flagged_page`, `ix_feedback_created` and `ix_admin_audit_created`. The statistics are computed on demand, no counter is maintained.
- **Lock order of the admin writes** (section 10, "Lock order"). Suspension locks the account row `FOR NO KEY UPDATE` (step 3), then revokes the sessions (the push tokens follow by the event, in the same
  transaction); it takes nothing else. A badge leaving or joining the active collection updates the holders' `user_stats` rows with one statement that locks them `FOR UPDATE` in ascending user id order (step 4):
  a concurrent grant (account `FOR NO KEY UPDATE`, then its own statistics row) or account deletion (one ascending statement) cannot form a cycle with it, because it takes no account row. The removal of a
  check-in or a photo locks the owner's account and statistics rows and then the check-in row, exactly as the owner's delete does; the removal of a comment locks the owner's account row `FOR KEY SHARE` and the
  check-in row, as a comment delete does, without the viewer's row (there is none). Adding a badge takes the transaction advisory lock `gezgin-badge-catalog-order` first, so catalog positions stay
  unique and consecutive without a retry; a report resolution is one conditional `UPDATE` (the loser of two racing administrators gets `AlreadyResolved` and its transaction rolls back, audit row included).
  **Badge row (added in the fix round).** `BadgeAdmin.update` takes the badge row `FOR NO KEY UPDATE` first, then (when the badge enters or leaves the active collection) the holders' statistics rows. `BadgeEngine.earn` takes, after the account and statistics locks of its own user and after its `earned_badge` insert succeeded, the badge row `FOR SHARE` and re-reads `active` and `in_collection`: if the badge was switched off it deletes the row it just inserted and earns nothing. Every admin badge write (create and update) first takes the transaction advisory lock `gezgin-badge-catalog-order`, so **at most one administrator holds a badge row at a time**. What is guaranteed: (a) an administrator holds the badge row and then waits only for statistics rows of users who hold that badge; (b) an engine transaction holds a statistics row and waits for a badge row only for a badge its user does not hold yet (the insert is the test); (c) with one administrator at a time, a cycle would need an administrator who waits for a statistics row held by an engine transaction that waits for a badge row held by an administrator, and the only badge row held is the waiting administrator's own, which its user holds, so (b) excludes it. A cycle through two administrators holding two different badge rows (A2 holds B2 and waits for the statistics row of a holder W of B2, whose check-in waits for B3 held by A3, who waits for the statistics row of a holder X of B3, whose check-in waits for B2) is impossible because A3 cannot hold B3 while A2 holds B2. Either the update commits first (the engine sees it and does not earn) or the engine commits first (the update waits for it and counts the new holder). `AdminRaceIT` forces both orders and the stale-read window with the gate and a held transaction. Two administrators editing one badge are serialized by the same row lock, so neither works from a stale `active` flag.
- **`rule_params` casts.** The zone SQL (`ExploreRepository.GRANTS_BADGE`, `ZONE_COLUMNS`) casts `rule_params->>'lat'` and the other keys, so a row whose parameters are not numbers would fail the query. Only the admin API writes `rule_params` after the seed, and it validates them with the engine's parser before storing, so the casts cannot meet a bad row; do not write the column any other way.
- **Reads across modules.** Each module exposes its admin face (`AccountAdmin`, `BadgeAdmin`, `ChallengeAdmin`, `PointRuleAdmin`, `AdminSettings`, `PlaceAdmin`, `ReportAdmin`, `CheckInModeration`,
  `CommentModeration`) and the admin module only orchestrates and audits. Two read models join tables of other modules, which ARCHITECTURE section 10 lists: the report list (`ReportAdmin`, joins the
  tables of the targets for the summary) and the active-user statistic (`AccountAdmin.activeUsers`, reads `checkin`).
