# API Contract Rules

> **Status: BASELINE → LIVING.** Sections 1–9 are binding conventions. Section 10 is a
> baseline inventory that the backend developer refines in each contract task and keeps
> current. The schema files are the contract; this document explains how to write and change it.

---

## 1. Source of truth

- The GraphQL schema lives in `backend/src/main/resources/graphql/` as `.graphqls` files,
  split by domain (`identity.graphqls`, `checkin.graphqls`, ...).
- The mobile app generates its types and typed documents from those files directly
  (monorepo path). Generated code is committed and never edited by hand.
- If the contract and any document disagree, the schema files win and the document is fixed.

## 2. Conventions

- **Naming:** types `PascalCase`; fields and arguments `camelCase`; enum values
  `UPPER_SNAKE_CASE`; mutations are verbs (`createCheckIn`), queries are nouns (`homeFeed`).
- **Mutations** take one `input` object and return a payload type (never a bare scalar), so
  fields can be added without breaking clients.
- **IDs:** `ID` scalar carrying a UUID string.
- **Time:** custom scalar `DateTime`, ISO-8601 in UTC. The client formats for the locale.
- **Nullability:** non-null by default for fields that always exist; nullable only when
  absence is meaningful (for example hidden content, optional data).
- **Enums over strings** for every closed set (categories, statuses, notification types, reasons).
- **Localization:** server-owned display text (badge names, challenge titles, category
  names) is resolved from the request's `Accept-Language` header (`tr` default, `en`).
  Error messages are not localized by the server; the client maps codes to text.
- **Numbers that are rules** (points, radii, limits) are returned by the API where the UI
  needs to display them; they are never duplicated in the client.
- **Descriptions:** every type, field and argument that is not self-evident has a schema description.

## 3. Authentication

- Header `Authorization: Bearer <access token>`.
- Public operations (no token): `ping`, `appInfo`, `register`, `verifyEmail`, `resendVerificationCode`,
  `login`, `refreshSession`, `requestPasswordReset`, `resetPassword`, `staticPage`. Everything else
  requires a valid token of a verified, non-suspended user.
- Public operations are declared in exactly one way in the backend: the `@PublicOperation`
  annotation on the controller method. Every other root Query and Mutation field requires an
  authenticated principal (deny by default), enforced before the resolver runs.
- A missing, invalid or expired token never produces an HTTP error on `/graphql`: the request
  continues as anonymous and protected operations answer `UNAUTHENTICATED` (HTTP 200).
- Admin operations are prefixed `admin` and require role `ADMIN`.
- Expired access token → `UNAUTHENTICATED`; the client refreshes once and retries.

## 4. Pagination

- Lists that can grow use cursor pagination: arguments `first` (bounded, default 20, max 50)
  and `after`; result type `XConnection { edges { cursor node } pageInfo { hasNextPage endCursor } }`.
- Cursors are opaque. Ordering is stable (for example `createdAt desc, id desc`).
- Leaderboards return rank-ordered pages plus the viewer's own entry (BR-10.6).
- Small bounded sets (categories, provinces, a check-in's photos) are plain lists.

## 5. Errors

Business and validation failures are GraphQL errors with `extensions.code` set to one of
the codes below, plus optional structured details. HTTP status stays 200 for GraphQL.
The REST media endpoints use matching HTTP statuses and the same `code` in a JSON body.

| Code | Meaning | Details in `extensions` |
|---|---|---|
| `UNAUTHENTICATED` | Missing, invalid or expired access token | — |
| `INVALID_CREDENTIALS` | Wrong login or password | — |
| `EMAIL_NOT_VERIFIED` | Sign-in before verification | `email` (normalized address of the account) |
| `ACCOUNT_SUSPENDED` | Account is suspended | — |
| `FORBIDDEN` | Authenticated but not allowed | — |
| `NOT_FOUND` | Missing, or hidden by privacy or blocking | — |
| `VALIDATION_FAILED` | Input violates a rule | `fields`: list of `{ field, rule }` |
| `USERNAME_TAKEN` / `EMAIL_TAKEN` | Uniqueness conflict | — |
| `INVALID_CODE` / `CODE_EXPIRED` / `TOO_MANY_ATTEMPTS` | Verification or reset code problems | — |
| `RATE_LIMITED` | Too many requests | `retryAfterSeconds` |
| `LOCATION_REQUIRED` / `LOCATION_INACCURATE` | Check-in location problems | `maxAccuracyMeters` |
| `TOO_FAR_FROM_PLACE` | Outside the allowed radius | `distanceMeters`, `allowedMeters` |
| `PLACE_NOT_FOUND` | Unknown place or provider reference | — |
| `MEDIA_INVALID` / `MEDIA_TOO_LARGE` | Upload rejected | `maxBytes` |
| `NOT_IMPLEMENTED` | Contract exists, implementation pending (development only) | — |
| `INTERNAL_ERROR` | Unexpected failure | correlation id only |

Rules: codes are stable; adding a code is a contract change; the mobile app has a localized
message for every code and a generic fallback for unknown ones (BR-23).

## 6. Idempotency and retries

- `createCheckIn` requires `clientRequestId` (UUID generated once per compose session);
  repeating it returns the original result (BR-3.2).
- Toggle-like mutations (`like`, `unlike`, `follow`, `unfollow`, `block`, mark-read) are
  idempotent and return the resulting state.
- The client may retry any query, any idempotent mutation, and `createCheckIn` with the same id.

## 7. Viewer-relative data and privacy shaping

- Types expose viewer-relative fields so the client never computes relationships:
  `User.viewerRelationship` (`SELF`, `FOLLOWING`, `REQUESTED`, `NONE`),
  `User.isContentHidden`, `CheckIn.viewerHasLiked`, `CheckIn.viewerCanEdit`,
  `CheckIn.viewerCanDelete`, `Comment.viewerCanDelete`, `Place.viewerVisitCount`.
- When content is hidden by privacy (BR-12.7), basic profile fields resolve normally and
  content fields resolve to `null` / empty with `isContentHidden: true`. No error is raised.
- Blocked or suspended targets resolve as `NOT_FOUND` everywhere.
- Aggregate counts never leak hidden rows (likers lists, comment lists and search skip blocked users).
- **Phase 4 refinements (P4-01).** `CheckIn.likeCount` and `commentCount` are the maintained counters (BR-14.1, BR-14.5): they
  may exceed the length of `checkInLikers` and `comments` by the rows of users that are hidden from the viewer (blocked or
  suspended), which are never listed, so a count reveals no identity and the client never assumes count equals list length.
  `User.followsViewer` and `User.hasRequestedViewer` describe the edge from that user to the viewer and are false for `SELF`.
  Every connection of users (`followers`, `following`, likers, search) returns `User` nodes with `viewerRelationship`, so the
  row needs no second request. The blocked list returns `BlockedUser` (basic identity), the only place a blocked user is shown.
  `Notification` references (actor, check-in, comment) follow the same rules as the objects themselves: a notification whose
  actor is blocked or suspended, or whose check-in or comment is gone or invisible, is not listed (BR-15.7).
- **`User` (defined in P2-04, `profile.graphqls`).** Always resolved for a visible user: id, username,
  names, bio, `avatar`, `cover`, `isPrivate`, `hometown`, `followersCount`, `followingCount`,
  `uniquePlacesCount`, `checkInsCount`, `earnedBadgesCount`, `totalPoints` (BR-12.7 "basic profile").
  Content: `socialLinks` (empty list when hidden) and every content field later phases add
  (check-ins, badges, visit map, statistics, follower and following lists): null or empty when
  `isContentHidden` is true. `isContentHidden` is true exactly when the BR-12.7 content cells are "no"
  for the viewer (private account, viewer is not an approved follower); it is never true for `SELF`.
  `viewerRelationship` is `SELF`, `FOLLOWING`, `REQUESTED` or `NONE`. A blocked (either direction) or
  suspended user is not a `User` with flags but `NOT_FOUND`. Fields a later phase adds to `User` follow
  this same rule and are described on the type.
- **Phase 5 refinements (P5-01).** Badges, badge progress and statistics are content of the subject user (BR-12.7): hidden means empty
  lists plus `isContentHidden` (`badgeCollection`, `badge`) or null (`userStatistics`), never an error; blocked or suspended is
  `NOT_FOUND`. The viewer's challenges, point history and leaderboard entry are their own data. Leaderboard rows omit blocked pairs
  and suspended users and show private accounts with basic identity (BR-10.7, BR-10.8). Details in section 10, "Gamification".
- Own profile: `Account.profile: User!` (additive field of the account owner's view) or
  `user(id)` with the own id; both return the same shape with `viewerRelationship: SELF`.

## 8. Media (REST)

- `POST /api/media` — multipart upload of one image (authenticated). Response:
  `{ id, url, thumbnailUrl, width, height }`. The id is then passed to GraphQL mutations
  (`createCheckIn.mediaIds`, `updateProfile.avatarMediaId`, ...).
- Limits and accepted types per BR-17. Errors use §5 codes.
- Download URLs are returned inside GraphQL types (`Photo { url thumbnailUrl width height }`).

**Definition (P2-04; implemented by P2-05).**

| Item | Definition |
|---|---|
| Upload | `POST /api/media`, `Content-Type: multipart/form-data`, exactly one part named `file` holding one image (JPEG, PNG or WebP, at most `media.maxUploadBytes`, BR-17.2). Header `Authorization: Bearer <access token>`. |
| Success | HTTP 201, `{ "id": "<uuid>", "url": "...", "thumbnailUrl": "...", "width": 1080, "height": 1440 }`. The file is owned by the uploader and unattached (BR-17.3) until a mutation uses its id. `width`/`height` describe the display version. |
| Failure body | Always JSON `{ "code": "<§5 code>", ...details }` (no other fields, no internal text). |
| 400 | `MEDIA_INVALID`: no `file` part, more than one file, not a decodable JPEG/PNG/WebP (the real content is checked, not the declared type or extension). |
| 401 | `UNAUTHENTICATED`: missing, invalid or expired token (REST answers the HTTP status, unlike GraphQL). |
| 413 | `MEDIA_TOO_LARGE` with `maxBytes` (the effective limit). |
| 429 | `RATE_LIMITED` with `retryAfterSeconds` and a `Retry-After` header. |
| Download | `GET /api/media/files/{key}` (implemented in P2-05). `url` and `thumbnailUrl` of a `Photo` point to this path, where `{key}` is a random 256-bit key (43 URL-safe characters), different for the display version and the thumbnail. Clients use the URL exactly as returned and never build or parse it. The URL is absolute: `gezgin.media.public-base-url` (environment variable `GEZGIN_MEDIA_PUBLIC_BASE_URL`, required outside the `dev` and `test` profiles, startup fails without it), in `dev` and `test` otherwise the origin the client used for the GraphQL request. **A bearer token is required** (JSON 401 otherwise) and **the visibility of the owning content is checked on every request** (decision below). The answer is 200 with `Content-Type: image/jpeg`, `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: private, max-age=86400` and `Content-Length`. A key that is unknown, belongs to an object the caller may not see, or whose file is missing answers 404 `{ "code": "NOT_FOUND" }` (the three cases are indistinguishable). |
| Processing | The real type is detected from the leading bytes, not from the declared type or name: JPEG, PNG and WebP are accepted, everything else is `MEDIA_INVALID`. A genuine PNG named `.jpg` is a PNG and passes. Images with more than `gezgin.media.image.max-pixels` (default 16,000,000, which fits a 12 megapixel phone photo; the client resizes before upload, BR-17.1) pixels are refused from the header before decoding, for JPEG, PNG and WebP alike. At most `gezgin.media.image.max-concurrent` (default 2) images are processed at once; a request that finds no free slot within one second answers 429 `RATE_LIMITED` with `retryAfterSeconds`. The EXIF orientation of a JPEG is applied, transparency is flattened onto white, and two new JPEG files are written from the pixels alone, so no EXIF, GPS, XMP, ICC or comment survives: a display version (long edge at most `gezgin.media.image.display-max-edge`, default 1600, never enlarged, quality 0.85) and a thumbnail (long edge at most 320, quality 0.8). `width` and `height` of the response describe the display version. |
| Size limits | The image file may have at most `media.maxUploadBytes` (BR-2, default 5 MiB). A declared `Content-Length` larger than that plus 64 KiB of multipart framing is refused with 413 before the body is read. A body of unknown length (chunked) is stopped by the multipart ceiling `spring.servlet.multipart.max-request-size` (6 MB by default), which also caps the effective limit: `maxBytes` in the 413 body is the smaller of the setting and the ceiling minus the framing allowance. |
| Rate limit | 60 uploads per user and 200 per client address per hour (`gezgin.media.upload.*`, family `media` of the in-memory limiter, the address counted first, D-050). |
| Cleanup | An upload that nothing used within 24 hours (`gezgin.media.cleanup.unattached-ttl`) is deleted with its files by a job that runs at startup and then hourly (BR-17.3). Replacing or clearing an avatar or cover deletes the old image at once. |
| Security chain | Exactly `POST /api/media` and `GET /api/media/files/*` are opened and both need a bearer token: the chain answers 401 `{ "code": "UNAUTHENTICATED" }` before any body is read. Every other path stays denied. |

**Download access decision (P2-05, ARCHITECTURE section 6, BR-17.5).** URLs are only ever returned inside authorized GraphQL responses and keys are unguessable, and in addition every download needs a bearer token and passes the visibility policy: the owner always may; nobody else sees an unattached upload; an avatar or cover is basic profile (BR-12.7) and is visible whenever the owner is visible (not suspended); a check-in photo is content and is visible only when the visibility policy shows the owner's content to the caller. The decision is re-evaluated on each request, so a URL that a follower or a stranger obtained while the account was public stops working the moment the account turns private or the follower is removed; only copies that a device already cached remain (they are sent with `private` cache headers). The mobile client sends its token on media requests.

## 9. Changing the contract

1. Contract changes are made only by the backend developer inside a task whose brief allows it
   (the `Contract:` tasks, or a follow-up task created by the Coordinator).
2. The mobile developer never edits schema files. If the UI needs something the contract
   lacks, the mobile developer finishes what is possible and reports a
   `CONTRACT_CHANGE_REQUEST` (what, why, proposed shape). The Coordinator schedules it.
3. Additive changes are preferred. Removing or renaming requires updating every mobile
   document in the same roadmap task or an immediately following one.
4. A contract task is complete when: the schema is valid, the backend boots with every
   operation mapped (unimplemented ones return `NOT_IMPLEMENTED`), §10 is updated, and the
   mobile code generation has been re-run against the new schema with the regenerated files
   under `mobile/src/graphql/` included in the change (the backend developer runs the
   generation command; this is the only mobile path the backend developer touches).
5. **Drift check:** `npm run codegen:check` in `mobile/` regenerates and fails if the
   committed generated code differs. It is part of the mobile verification gate.

## 10. Operation inventory

Baseline list of what the app needs. Names are indicative; the contract tasks finalize
them and mark each as *(implemented)* when the resolver is real.

**System:** `ping` *(implemented)*, `appInfo` *(implemented)*: server version, minimum supported
app version, supported languages (`Language` enum, Turkish first), default language and
`serverTime`. Both are public.

**Identity** (contract final since P2-01; implemented in P2-02).
Schema: `identity.graphqls`. All inputs are `input` objects named `<Operation>Input`.

| Operation | Access | Input fields | Payload | Error codes |
|---|---|---|---|---|
| `register` | public | firstName, lastName, username, email, password, passwordConfirmation | `CodeRequestPayload` (no tokens) | `VALIDATION_FAILED`, `USERNAME_TAKEN`, `EMAIL_TAKEN`, `RATE_LIMITED` |
| `verifyEmail` | public | email, code, device? | `AuthPayload` (signs in) | `VALIDATION_FAILED`, `INVALID_CODE`, `CODE_EXPIRED`, `TOO_MANY_ATTEMPTS`, `ACCOUNT_SUSPENDED`, `RATE_LIMITED` |
| `resendVerificationCode` | public | email | `CodeRequestPayload` | `VALIDATION_FAILED`, `RATE_LIMITED` |
| `login` | public | login (email or username), password, device? | `AuthPayload` | `VALIDATION_FAILED`, `INVALID_CREDENTIALS`, `EMAIL_NOT_VERIFIED` (with `extensions.email`), `ACCOUNT_SUSPENDED`, `RATE_LIMITED` |
| `refreshSession` | public | refreshToken | `AuthPayload` (rotated pair) | `UNAUTHENTICATED`, `ACCOUNT_SUSPENDED` |
| `logout` | authenticated | refreshToken | `SuccessPayload` | `UNAUTHENTICATED` |
| `requestPasswordReset` | public | email | `CodeRequestPayload` | `VALIDATION_FAILED`, `RATE_LIMITED` |
| `resetPassword` | public | email, code, newPassword, device? | `AuthPayload` (signs in) | `VALIDATION_FAILED`, `INVALID_CODE`, `CODE_EXPIRED`, `TOO_MANY_ATTEMPTS`, `ACCOUNT_SUSPENDED`, `RATE_LIMITED` |
| `changePassword` | authenticated | currentPassword, newPassword | `SuccessPayload` | `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `VALIDATION_FAILED`, `RATE_LIMITED` |
| `deleteAccount` | authenticated | password | `SuccessPayload` | `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `RATE_LIMITED` |
| `me` (query) | authenticated | none | `Account` | `UNAUTHENTICATED` |

Types: `Account` (id, email, username, role, emailVerified, firstName, lastName, language,
createdAt), `AuthPayload` (accessToken, accessTokenExpiresAt, refreshToken,
refreshTokenExpiresAt, account), `CodeRequestPayload` (email, resendCooldownSeconds,
codeTtlMinutes), `SuccessPayload` (success), `DeviceInput` (label?, platform?), enums `Role`
(`USER`, `ADMIN`) and `DevicePlatform` (`IOS`, `ANDROID`). `RATE_LIMITED` always carries
`retryAfterSeconds`; `VALIDATION_FAILED` carries `fields`.

**Profile, settings and media** *(implemented in P2-05; contract final since P2-04.)* Notes: §11, "Profile,
media and settings implementation notes (P2-05)". Schema files:
`profile.graphqls` (`User`, `Province`, `SocialLink`, profile operations), `settings.graphqls`
(notification preferences, static pages, feedback), `media.graphqls` (`Photo`); additive field
`Account.profile: User!` in `identity.graphqls`. REST media: §8.

| Operation | Access | Input | Payload | Error codes |
|---|---|---|---|---|
| `user(id, username)` (query) | authenticated | exactly one of `id`, `username` | `User!` | `UNAUTHENTICATED`, `VALIDATION_FAILED` (none or both), `NOT_FOUND` (unknown, blocked either way, suspended) |
| `provinces` (query) | authenticated | none | `[Province!]!` (81, by plate code) | `UNAUTHENTICATED` |
| `notificationPreferences` (query) | authenticated | none | `[NotificationPreference!]!` (all 8 types) | `UNAUTHENTICATED` |
| `staticPage(slug)` (query) | **public** | `slug: StaticPageSlug!` (`HELP`, `PRIVACY_POLICY`, `TERMS_OF_USE`) | `StaticPage!` | none expected |
| `Account.profile` (field) | authenticated (inside `me`) | none | `User!` | `UNAUTHENTICATED` |
| `updateProfile` | authenticated | firstName?, lastName?, username?, bio?, avatarMediaId?, clearAvatar?, coverMediaId?, clearCover? | `ProfilePayload { user, account }` | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `USERNAME_TAKEN`, `MEDIA_INVALID` |
| `setProfilePrivacy` | authenticated | isPrivate | `ProfilePayload` | `UNAUTHENTICATED` |
| `setHometown` | authenticated | provinceCode? (null clears) | `ProfilePayload` | `UNAUTHENTICATED`, `VALIDATION_FAILED` |
| `setSocialLinks` | authenticated | links: [{ platform, url }] (replaces the set) | `ProfilePayload` | `UNAUTHENTICATED`, `VALIDATION_FAILED` |
| `setLanguage` | authenticated | language (`TR`, `EN`) | `ProfilePayload` | `UNAUTHENTICATED` |
| `updateNotificationPreference` | authenticated | type, pushEnabled | `NotificationPreferencesPayload { preferences }` (all 8) | `UNAUTHENTICATED` |
| `sendFeedback` | authenticated | text, appVersion | `SuccessPayload` | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `RATE_LIMITED` |

Types: `User` (id, username, firstName, lastName, bio?, avatar?, cover?, isPrivate, hometown?,
followersCount, followingCount, uniquePlacesCount, checkInsCount, earnedBadgesCount, totalPoints,
socialLinks, viewerRelationship, isContentHidden), `Photo` (id, url, thumbnailUrl, width, height),
`Province` (code, name, artworkKey), `SocialLink` (platform, url), `NotificationPreference` (type,
pushEnabled), `StaticPage` (slug, title, body, updatedAt), enums `ViewerRelationship` (`SELF`,
`FOLLOWING`, `REQUESTED`, `NONE`), `SocialPlatform` (`INSTAGRAM`, `X`, `FACEBOOK`, `TIKTOK`, `YOUTUBE`,
`LINKEDIN`, `WEBSITE`), `NotificationType` (the eight of BR-15.1), `StaticPageSlug`.

Input rules (enforced, `VALIDATION_FAILED` with `fields`): names 1 to 50 after trimming;
username as D-046; bio at most 160 characters after trimming (empty clears); social link URL
`https` only, a host, no credentials or whitespace, at most 200 characters, at most one link per
platform; feedback text 1 to 2000 after trimming, `appVersion` 1 to 32; an omitted or null
`updateProfile` field is unchanged; a media id and its `clear...` flag together are rejected; media ids
must belong to the viewer and be unattached (`MEDIA_INVALID` otherwise).

**Places and check-ins** (contract final since P3-01). *Implemented in P3-02:* `placeCategories`, `nearbyPlaces`, `searchPlaces`,
`place`. *Implemented in P3-03:* `checkInRules`, `checkIn`, `userCheckIns`, `placeCheckIns`, `createCheckIn`, `updateCheckIn`, `deleteCheckIn`. *Implemented in P3-07:* `visitedPlaces`, `visitedRegions` (notes: §11, "Visit map implementation notes (P3-07)"); every operation of the contract is now implemented. Notes: §11, "Places and check-ins decisions (P3-01)" and "Check-in implementation notes (P3-03)". Schema files: `place.graphqls`
(categories, `Place`, search), `checkin.graphqls` (`CheckIn`, `CheckInResult`, mutations, `checkInRules`),
`visit.graphqls` (visit map), `gamification.graphqls` (result shapes that Phase 5 fills), `common.graphqls` (`PageInfo`,
`PositionInput`). All operations are authenticated; all inputs are `input` objects named `<Operation>Input`.

| Operation | Access | Input | Payload | Error codes |
|---|---|---|---|---|
| `placeCategories` (query) *(implemented)* | authenticated | none | `[PlaceCategory!]!` (16 in fixed order, localized names; an administrator can switch a category off, P6-01, and it then drops out of the list) | `UNAUTHENTICATED` |
| `nearbyPlaces` (query) *(implemented)* | authenticated | `position: PositionInput!`, `query?` (name filter, at least 2 characters), `limit` (default 20, 1 to 50) | `[NearbyPlace!]!` (`place`, `distanceMeters`), nearest first | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `RATE_LIMITED` |
| `searchPlaces` (query) *(implemented)* | authenticated | `text!` (2 to 100), `near?`, `limit` (default 20, 1 to 50) | `[PlaceSearchResult!]!` (`place`, `distanceMeters?`) | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `RATE_LIMITED` |
| `place(id)` (query) *(implemented)* | authenticated | `id` | `Place!` (with the viewer's visit info) | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `PLACE_NOT_FOUND` |
| `checkInRules` (query) *(implemented)* | authenticated | none | `CheckInRules!` (`maxPhotos`, `captionMaxLength`, `maxUploadBytes`) | `UNAUTHENTICATED` |
| `checkIn(id)` (query) *(implemented)* | authenticated | `id` | `CheckIn!` | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `NOT_FOUND` (unknown, deleted, blocked or suspended author, hidden by privacy) |
| `userCheckIns` (query) *(implemented)* | authenticated | `userId!`, `placeId?` (only visits at that place), `first` (default 20, max 50), `after?` | `CheckInConnection!`, newest first; empty when the user's content is hidden | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `NOT_FOUND` (unknown, blocked, suspended user), `PLACE_NOT_FOUND` |
| `placeCheckIns` (query) *(implemented)* | authenticated | `placeId!`, `first`, `after?` | `CheckInConnection!` with only the check-ins the viewer may see (BR-13.3) | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `PLACE_NOT_FOUND` |
| `visitedPlaces(userId)` (query) | authenticated | `userId!` | `[VisitedPlace!]!` (one per place, plain list), empty when hidden | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `NOT_FOUND` |
| `visitedRegions(userId)` (query) | authenticated | `userId!` | `VisitedRegions!` (`cities`, `countries`), empty when hidden | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `NOT_FOUND` |
| `createCheckIn` *(implemented)* | authenticated | `clientRequestId!`, `placeId!`, `position?` (`latitude`, `longitude`, `accuracyMeters?`, `isMocked`), `caption?`, `mediaIds` (ordered) | `CheckInResult!` | in BR-3 order: `UNAUTHENTICATED`, `ACCOUNT_SUSPENDED`, (replay returns the stored result), `VALIDATION_FAILED` (`fields`), `PLACE_NOT_FOUND`, `LOCATION_REQUIRED`, `LOCATION_INACCURATE` (`maxAccuracyMeters`), `TOO_FAR_FROM_PLACE` (`distanceMeters`, `allowedMeters`), `RATE_LIMITED` (`retryAfterSeconds`) |
| `updateCheckIn` *(implemented)* | authenticated | `checkInId!`, `caption?` (null unchanged, empty clears), `mediaIds?` (null unchanged, a list replaces the set) | `UpdateCheckInPayload { checkIn }` | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `NOT_FOUND`, `FORBIDDEN` |
| `deleteCheckIn` *(implemented)* | authenticated | `checkInId!` | `DeleteCheckInPayload { success, user }` | `UNAUTHENTICATED`, `VALIDATION_FAILED`, `NOT_FOUND`, `FORBIDDEN` |

Types: `PlaceCategory` (code, name, iconKey), `Place` (id, name, category, address?, locality?, adminArea?,
provinceCode?, countryCode, latitude, longitude, photo?, grantsBadge, obtainableBadges, viewerVisitCount,
viewerFirstVisitAt?, viewerLastVisitAt?), `PlacePhoto` (url, attribution?), `NearbyPlace`, `PlaceSearchResult`,
`CheckIn` (id, author, place, caption?, photos, createdAt, editedAt?, viewerCanEdit, viewerCanDelete),
`CheckInConnection` / `CheckInEdge` / `PageInfo`, `CheckInRules`, `CheckInResult` (checkIn, isReplay, scoringEligible,
nonScoringReason?, points, newBadges, completedChallenges, challengeProgress, user), `PointsBreakdown` (lines, total),
`PointLine` (reason, amount), `BadgeSummary` (id, code, name, group, tier, artworkKey, rewardPoints), `ChallengeSummary`
(id, title, current, target, status, rewardPoints, rewardBadge?, endsAt), `VisitedPlace` (placeId, name, category,
latitude, longitude, visitCount, firstVisitAt, lastVisitAt), `VisitedRegions`, `VisitedCity` (key, name, provinceCode?,
countryCode, placesCount, lastVisitAt), `VisitedCountry` (countryCode, name, placesCount, lastVisitAt); enums
`PlaceCategoryCode` (the 16 of SEED_CATALOG section 1), `NonScoringReason` (`SAME_PLACE_COOLDOWN`,
`IMPLAUSIBLE_TRAVEL`, `MOCKED_LOCATION`), `PointReason` (the codes of SEED_CATALOG section 2), `BadgeGroup`,
`BadgeTier`, `ChallengeStatus`.

Input rules (enforced by the backend, `VALIDATION_FAILED` with `fields`): `clientRequestId`, `placeId`, `userId` and
media ids are UUIDs (rule `Format`); caption at most `checkin.captionMaxLength` after trimming (empty is none); media ids at
most `checkin.maxPhotos`, no duplicates, each owned by the viewer and unattached (BR-3.3 makes a bad media id a
`VALIDATION_FAILED`, not `MEDIA_INVALID`); latitude -90 to 90, longitude -180 to 180; a nearby `query` and a search `text`
trimmed to at least 2 characters.

Privacy (API_CONTRACT section 7 applied): content of a user hidden by BR-12.7 gives an empty connection or list (never
`null`, never an error); a blocked or suspended user gives `NOT_FOUND`; a single check-in that the viewer may not see gives `NOT_FOUND`.
`Place` itself is not user content and is readable by every signed-in user.

**Social, feed, discovery, notifications and reports** (contract final since P4-01; implemented by P4-02 to P4-05, each
operation is marked *(implemented)* here when its resolver is real). Notes: §11, "Social contract decisions (P4-01)".
Schema files: `social.graphqls` (follow, requests, blocking, `UserConnection`), `feed.graphqls` (feed, likes, comments),
`explore.graphqls` (user and city search, explore sections, city page), `notification.graphqls` (notifications, push
tokens), `moderation.graphqls` (reports); additive fields `User.followsViewer` and `User.hasRequestedViewer` in
`profile.graphqls` (both resolve since P4-02), `CheckIn.likeCount`, `commentCount` and `viewerHasLiked` in `checkin.graphqls`. All operations are
authenticated and all mutation inputs are `input` objects named `<Operation>Input` (the one exception is
`markAllNotificationsRead`, which has nothing to choose). Every list is a connection per §4 (`first` 1 to 50, default 20,
`after`; an out-of-range `first` or a bad cursor is `VALIDATION_FAILED` with field `first` or `after`). An id that is not a
UUID is `VALIDATION_FAILED` (rule `Format`). Every operation of this section is implemented (P4-02 to P4-05); none answers `NOT_IMPLEMENTED` any more.

*Follow, requests, blocking (P4-02, implemented).*

| Operation | Input | Payload | Behavior and error codes |
|---|---|---|---|
| `follow` *(implemented)* | `userId` | `FollowPayload { user, viewer }` | Public target: the follow exists at once (`FOLLOWING`) and the target gets `NEW_FOLLOWER`. Private target: a request (`REQUESTED`) and `FOLLOW_REQUEST`. Idempotent. At most `follow.maxPerHour` (BR-2, default 60) follows and requests are created per user in an hour (a fixed in-memory window, D-022, D-088); only a call that really creates one counts, so a repeat, a self-follow and every refused call cost nothing, and 0 refuses every new follow or request. Beyond the limit nothing is created and the answer is `RATE_LIMITED` with `retryAfterSeconds` (the seconds until the hour closes; 3600 when the limit is 0). `acceptFollowRequest`, likes, blocks and profile edits are not limited. `VALIDATION_FAILED` (self), `NOT_FOUND` (unknown, blocked either way, suspended), `RATE_LIMITED` |
| `unfollow` *(implemented)* | `userId` | `FollowPayload` | Deletes the follow; no follow is a no-op; a pending request is not touched. `VALIDATION_FAILED`, `NOT_FOUND` |
| `removeFollower` *(implemented)* | `userId` | `FollowPayload` | Deletes that user's follow of the viewer; no notification, no block. Idempotent. `VALIDATION_FAILED`, `NOT_FOUND` |
| `cancelFollowRequest` *(implemented)* | `userId` | `FollowPayload` | Withdraws the viewer's pending request; none is a no-op. `VALIDATION_FAILED`, `NOT_FOUND` |
| `acceptFollowRequest` *(implemented)* | `userId` | `FollowPayload` | A pending request becomes a follow and the requester gets `FOLLOW_REQUEST_ACCEPTED`; already following is a no-op success; neither is `NOT_FOUND`. `VALIDATION_FAILED`, `NOT_FOUND` |
| `rejectFollowRequest` *(implemented)* | `userId` | `FollowPayload` | Deletes the pending request, no notification; none is a no-op. `VALIDATION_FAILED`, `NOT_FOUND` |
| `blockUser` *(implemented)* | `userId` | `BlockPayload { userId, isBlocked, viewer }` | BR-12.9. Idempotent. `VALIDATION_FAILED` (self), `NOT_FOUND` (unknown, suspended, or the user has blocked the viewer) |
| `unblockUser` *(implemented)* | `userId` | `BlockPayload` | Idempotent; an existing user the viewer did not block is a no-op success. `VALIDATION_FAILED`, `NOT_FOUND` (unknown, suspended, or a user who blocked the viewer and whom the viewer did not block: the answer is identical to an unknown id, so it never reveals a block by the other side) |
| `followers(userId, first, after)` (query) *(implemented)* | | `UserConnection` | Newest follow first. Empty when the user's content is hidden (`User.isContentHidden`). Blocked and suspended users left out. `VALIDATION_FAILED`, `NOT_FOUND` |
| `following(userId, first, after)` (query) *(implemented)* | | `UserConnection` | As `followers`. |
| `incomingFollowRequests(first, after)` (query) *(implemented)* | | `FollowRequestConnection` (`node { user, createdAt }`) | Newest first; blocked and suspended requesters left out. `VALIDATION_FAILED` |
| `incomingFollowRequestCount` (query) *(implemented)* | | `Int!` | Counts exactly what `incomingFollowRequests` lists. |
| `blockedUsers(first, after)` (query) *(implemented)* | | `BlockedUserConnection` (`node { id, username, firstName, lastName, avatar, blockedAt }`) | Most recently blocked first. The one place where a blocked user is visible, as a `BlockedUser`, never a `User`. `VALIDATION_FAILED` |

*Feed, likes, comments (P4-03, implemented).*

| Operation | Input | Payload | Behavior and error codes |
|---|---|---|---|
| `homeFeed(first, after)` (query) *(implemented)* | | `CheckInConnection` | BR-13.1: own and approved followees' non-deleted check-ins, `createdAt desc, id desc`. Blocked and suspended authors left out. Empty for a viewer who follows nobody and never checked in. `VALIDATION_FAILED` |
| `likeCheckIn` *(implemented)* | `checkInId` | `LikePayload { checkIn }` | BR-14.1, BR-14.2. Idempotent; the owner may like their own check-in (no notification). `VALIDATION_FAILED`, `NOT_FOUND` (unknown, deleted or invisible check-in, BR-13.4) |
| `unlikeCheckIn` *(implemented)* | `checkInId` | `LikePayload` | Idempotent. `VALIDATION_FAILED`, `NOT_FOUND` |
| `checkInLikers(checkInId, first, after)` (query) *(implemented)* | | `UserConnection` | Most recent like first. Blocked (either way) and suspended likers left out. `VALIDATION_FAILED`, `NOT_FOUND` |
| `comments(checkInId, first, after)` (query) *(implemented)* | | `CommentConnection` | Oldest first. Comments of blocked and suspended authors left out. `VALIDATION_FAILED`, `NOT_FOUND` |
| `commentRules` (query) *(implemented)* | | `CommentRules { maxLength }` | `comment.maxLength` from configuration (BR-2). |
| `addComment` *(implemented)* | `checkInId`, `body` | `AddCommentPayload { comment, checkIn }` | Order: visible check-in (`NOT_FOUND`); input (`VALIDATION_FAILED`, field `body`, rule `NotBlank` or `Size`); the same text by the same user on the same check-in within 30 seconds (`VALIDATION_FAILED`, field `body`, rule `Duplicate`); more than `comment.maxPerMinute` in a minute (`RATE_LIMITED` with `retryAfterSeconds`). The check-in owner gets `CHECKIN_COMMENTED` unless the author is the owner. |
| `deleteComment` *(implemented)* | `commentId` | `DeleteCommentPayload { success, checkIn }` | The comment's author or the check-in owner (BR-14.5); a repeat by them answers success. `VALIDATION_FAILED`, `NOT_FOUND` (unknown comment, deleted or invisible check-in), `FORBIDDEN` (visible, neither author nor owner) |

*Search, explore, city (P4-05).*

| Operation | Input | Payload | Behavior and error codes |
|---|---|---|---|
| `searchUsers(text, first, after)` (query) *(implemented)* | `text` 2 to 100 characters after trimming | `UserConnection` | BR-19.1. Folded text (case, accents, Turkish dotted and dotless i) matched as prefix or contains against first name, last name, username and the full name. Order: prefix before contains, then username, then id. The viewer, blocked (either way) and suspended users are excluded; private users appear with basic identity and `isContentHidden`. Nodes carry `viewerRelationship`. `VALIDATION_FAILED`, `RATE_LIMITED` |
| `searchCities(text, first, after)` (query) *(implemented)* | as above | `CityConnection` | BR-19.3. The 81 provinces and other cities known from stored places, same folding; order prefix, name, code. `VALIDATION_FAILED`, `RATE_LIMITED` |
| `searchPlaces` (query) *(implemented)* | | | Unchanged (see "Places and check-ins"). |
| `exploreSections(position?)` (query) *(implemented)* | `position?` | `[ExploreSection!]!` | BR-19.4. With a position `NEARBY`, `POPULAR`, `BADGE_PLACES`; without one `NEARBY` is absent and `distanceMeters` is null. Each section has a server-sized preview (`places`) and `hasMore`. `VALIDATION_FAILED` (position out of range) |
| `exploreSection(kind, position?, first, after)` (query) *(implemented)* | | `ExplorePlaceConnection` | The full list of one section, same order as its preview. `NEARBY` without a position is `VALIDATION_FAILED` (field `position`, rule `Required`). |
| `city(code)` (query) *(implemented)* | plate code or `<country>:<area>` | `City!` | BR-19.5. `badge` is the city badge of the catalog (P5-03; null for a city without one). `placeGroups` (LANDMARKS, HISTORIC_TOURIST, OTHER, with counts) and `places(group, first, after)` (a `PlaceConnection`). `VALIDATION_FAILED`, `NOT_FOUND` (unknown city) |

*Notifications and push (P4-04, implemented).*

| Operation | Input | Payload | Behavior and error codes |
|---|---|---|---|
| `notifications(first, after)` (query) *(implemented)* | | `NotificationConnection` | Newest first. Omits notifications of blocked (either way) or suspended actors (BR-15.7) and those whose target is deleted or invisible. `VALIDATION_FAILED` |
| `notification(id)` (query) *(implemented)* | `id` | `Notification!` | For opening a push (its data carries `notificationId`). `VALIDATION_FAILED`, `NOT_FOUND` (unknown, not the viewer's, not listed) |
| `unreadNotificationCount` (query) *(implemented)* | | `Int!` | Counts exactly the unread ones that `notifications` lists. |
| `markNotificationRead` *(implemented)* | `notificationId` | `{ notification, unreadCount }` | Idempotent; keeps the first `readAt`. `VALIDATION_FAILED`, `NOT_FOUND` |
| `markAllNotificationsRead` *(implemented)* | none | `{ unreadCount }` | Idempotent; `unreadCount` is 0. |
| `registerPushToken` *(implemented)* | `token`, `platform` (`IOS`, `ANDROID`) | `SuccessPayload` | Expo push token `ExponentPushToken[...]` or `ExpoPushToken[...]`, at most 255 characters, else `VALIDATION_FAILED` (field `token`, rule `Format`). Idempotent; a token held by another account moves to the viewer. `RATE_LIMITED` |
| `unregisterPushToken` *(implemented)* | `token` | `SuccessPayload` | Idempotent; an unknown token or another user's is a no-op success. `VALIDATION_FAILED` (empty) |

*Reports (P4-05).*

| Operation | Input | Payload | Behavior and error codes |
|---|---|---|---|
| `reportContent` *(implemented)* | `targetType` (`USER`, `CHECKIN`, `COMMENT`, `PHOTO`), `targetId`, `reason` (`SPAM`, `INAPPROPRIATE`, `HARASSMENT`, `FAKE`, `OTHER`), `note?` (at most 500 after trimming) | `ReportPayload { reportId, status, alreadyReported }` | BR-20.1: one OPEN report per (reporter, target); a repeat returns the open report with `alreadyReported: true` and changes nothing (the first reason and note stay); a target whose earlier report was resolved starts a new one. Order: input (`VALIDATION_FAILED`: `targetId` `Format`, `note` `Size`, own content `OwnContent`), target visible to the viewer (`NOT_FOUND`), existing open report, rate limit (`RATE_LIMITED`, repeats not counted). |

Types: `UserConnection` / `UserEdge`, `FollowRequest` with edge and connection, `BlockedUser` with edge and connection,
`FollowPayload`, `BlockPayload`, `Comment` (id, checkInId, author, body, createdAt, viewerCanDelete) with edge and connection,
`CommentRules` (maxLength), `LikePayload`, `AddCommentPayload`, `DeleteCommentPayload`, `City` (code, name, provinceCode?,
countryCode, placesCount, badge?, placeGroups, `places(group, first, after)`) with edge and connection, `CityPlaceGroupInfo`,
`PlaceEdge` / `PlaceConnection`, `ExploreSection` (kind, places, hasMore), `ExplorePlace` (place, distanceMeters?,
recentCheckInCount) with edge and connection, `Notification` (id, type, target, actor?, checkIn?, comment?, badge?, challenge?,
month?, createdAt, readAt?, isRead) with edge and connection, `MarkNotificationReadPayload`, `MarkAllNotificationsReadPayload`,
`ReportPayload`; enums `CityPlaceGroup`, `ExploreSectionKind`, `NotificationTarget` (`USER`, `CHECKIN`, `BADGE`, `CHALLENGE`,
`LEADERBOARD`), `ReportTargetType`, `ReportReason`, `ReportStatus` (`OPEN`, `ACTIONED`, `DISMISSED`). New fields on existing
types: `User.followsViewer`, `User.hasRequestedViewer`, `CheckIn.likeCount`, `CheckIn.commentCount`, `CheckIn.viewerHasLiked`.

**Notification references (the eight types).** One flat `Notification` carries them all; the references that do not belong to
the type are null. `target` tells the client which screen to open.

| `type` | `target` | Set references | Row opens |
|---|---|---|---|
| `NEW_FOLLOWER` | `USER` | `actor` (the follower) | the actor's profile |
| `FOLLOW_REQUEST` | `USER` | `actor` (the requester) | the requests list or the actor's profile |
| `FOLLOW_REQUEST_ACCEPTED` | `USER` | `actor` (who accepted) | the actor's profile |
| `CHECKIN_LIKED` | `CHECKIN` | `actor`, `checkIn` | the check-in |
| `CHECKIN_COMMENTED` | `CHECKIN` | `actor`, `checkIn`, `comment` | the check-in, at the comment |
| `BADGE_EARNED` | `BADGE` | `badge` | the badge (filled since P5-03) |
| `CHALLENGE_COMPLETED` | `CHALLENGE` | `challenge` | the challenge (filled by Phase 5) |
| `MONTHLY_CHAMPION` | `LEADERBOARD` | `month` (`YYYY-MM`), `badge` (the winner badge of the rank, since P5-05) | that month's leaderboard (created by the monthly close, P5-05) |

Push messages carry `data: { notificationId, type }`; tapping one reads `notification(id)` and routes by `target`.

**Gamification** (contract final since P5-01; implemented in P5-02 to P5-06). Schema: `gamification.graphqls` (P3-01 types, grown),
`badge.graphqls`, `challenge.graphqls`, `leaderboard.graphqls`, `statistics.graphqls`, `points.graphqls`. Every operation is a query,
authenticated. Every operation of this section is implemented (P5-02 to P5-06); none answers `NOT_IMPLEMENTED` any more. There is no mutation:
rewards are granted by the check-in, the challenge and monthly-close jobs, never by a client call (BR-4.9). No error code was added.
The fields of `CheckInResult` exist since P3-01; P5-02 to P5-04 fill them (decision D-060: through `CheckInAwards`). `points` is filled since P5-02 (the five BR-4.4 lines, one per reason in the order of `PointReason`, and their total; replays show the stored lines); `newBadges` is filled since P5-03 (the badges the check-in earned, in catalog order, also in a replay); `completedChallenges` and `challengeProgress` are filled since P5-04 (the challenges the check-in completed, and the active challenges whose progress it changed with the progress they had then; also in a replay).

| Operation | Access | Input | Payload | Error codes |
|---|---|---|---|---|
| `badgeCollection(userId)` *(implemented, P5-03)* | authenticated; any visible user | `userId` | `BadgeCollection!` | `VALIDATION_FAILED`, `NOT_FOUND` (unknown, blocked either way, suspended) |
| `badge(id, userId?, month?)` *(implemented, P5-03)* | authenticated; `userId` defaults to the viewer | `id`, `userId?`, `month?` (`YYYY-MM`, monthly badges only) | `BadgeDetail!` | `VALIDATION_FAILED` (id, `month`), `NOT_FOUND` (unknown or inactive badge; unknown, blocked or suspended user) |
| `challenges(section, first, after)` *(implemented, P5-04)* | authenticated; the viewer's own progress only | `section` (`ACTIVE`, `COMPLETED`, `PAST`), `first`, `after` | `ChallengeConnection!` | `VALIDATION_FAILED` (`first`, `after`) |
| `leaderboard(audience, period, first, after)` *(implemented, P5-05)* | authenticated | `audience` (`GLOBAL`, `FRIENDS`), `period` (`THIS_MONTH`, `ALL_TIME`), `first`, `after` | `LeaderboardConnection!` | `VALIDATION_FAILED` (`first`, `after`) |
| `userStatistics(userId)` *(implemented, P5-06)* | authenticated; any visible user | `userId` | `UserStatistics` (null when hidden) | `VALIDATION_FAILED`, `NOT_FOUND` |
| `pointHistory(first, after)` *(implemented, P5-02)* | authenticated; the viewer's own ledger only | `first`, `after` | `PointTransactionConnection!` | `VALIDATION_FAILED` (`first`, `after`) |

Types: `BadgeCollection` (badges, earnedCount, totalCount, hometown, monthlyBadges, isContentHidden), `UserBadge` (badge, isEarned,
earnedAt, month, progress), `BadgeProgress` (current, target), `BadgeCondition` (rule, target, fromHour, toHour, categories, text),
`BadgeDetail` (badge, isEarned, earnedAt, month, progress, condition, relatedPlace, relatedCity, isContentHidden), `ChallengeEdge` /
`ChallengeConnection`, `LeaderboardEntry` (rank, user, points, specialBadge), `LeaderboardEdge`, `LeaderboardViewer` (isRanked, rank,
points, specialBadge), `LeaderboardConnection` (audience, period, month, edges, pageInfo, viewer), `UserStatistics` (totalCheckIns,
uniquePlaces, citiesVisited, countriesVisited, totalPoints, monthlyPoints, month, badgesEarned, challengesCompleted, mostVisitedPlace,
mostVisitedCity, longestStreakDays, categoryDistribution, provinces), `MostVisitedPlace`, `MostVisitedCity`, `CategoryCount`,
`ProvinceProgress` (visited, total, visitedCodes), `PointTransaction` (id, amount, reason, reversedReason, createdAt, month, placeName,
badge, challengeTitle) with edge and connection (the connection adds `totalPoints` and `monthlyPoints`); enums `BadgeRuleType`,
`ChallengeSection`, `ChallengeRuleType`, `ChallengeUnit`, `LeaderboardAudience`, `LeaderboardPeriod`. Fields added to P3-01 types
(additive only): `BadgeSummary.description`, `BadgeSummary.inCollection`; `ChallengeSummary.description`, `ruleType`, `unit`, `startsAt`,
`completedAt`, `remainingSeconds`, `periodMonth`. `PointsBreakdown`, `PointLine` and `PointReason` are unchanged.

*Behavior.*

- **Collection and detail.** `badgeCollection.badges` is always the complete catalog of the 50 collection badges in catalog order
  (landmarks, cities, achievements as in SEED_CATALOG section 3), each with earned or locked state, never a partial list.
  `monthlyBadges` holds the monthly winner badges the user earned (`inCollection` false, 0 points), most recent month first; their name
  carries the month. `hometown` is the hometown province whose artwork is the hometown badge (BR-8); it is basic profile and is
  shown even when content is hidden. `earnedCount` is the number of earned collection badges and equals `User.earnedBadgesCount`
  (monthly winner badges are in neither number). `BadgeProgress` is present on every collection row (BR-7.6): 0 of `target` locked,
  `target` of `target` earned; landmark, city, first-check-in and monthly badges report 0/1 or 1/1, the provinces badge 81, count badges their `n`.
  `badge` detail adds the `condition` as data plus one localized sentence, the seeded place of a landmark (`relatedPlace`) and the city
  of a city badge (`relatedCity`).
- **Artwork.** No image URL exists anywhere (D-011). `artworkKey` is the badge code in lowercase with `_` replaced by `-`
  (`lm-topkapi`, `city-istanbul`, `ach-first-step`, `monthly-champion`, `monthly-second`, `monthly-third`); the hometown keys are
  `hometown-<plate code>` (`Province.artworkKey`, `01` to `81`). The app draws a badge from key, `group` and `tier` and falls back to a
  neutral drawing of the group for a key it does not know.
- **Challenges.** `ACTIVE`: instances running now not completed by the viewer, soonest `endsAt` first. `COMPLETED`: completed by the
  viewer in any period, most recent `completedAt` first. `PAST`: ended instances not completed (status `EXPIRED`), most recent `endsAt`
  first. Ties by id descending. An instance the viewer never touched shows `current` 0 (BR-9.2). `remainingSeconds` is computed by the
  server so the client needs no clock; `unit` names what `current` and `target` count.
- **Leaderboard.** Order: points descending, earlier time the score was reached, lower user id (BR-10.4). `rank` is the dense position
  in the list the viewer can see (BR-10.5): users the viewer cannot see (blocked either way, suspended, deleted) are not in the list,
  so ranks are consecutive 1..n for every viewer. Users with 0 points in the period are not ranked. Every response carries `viewer`
  whichever page was asked for: `isRanked` true with `rank` and `points`, or `isRanked` false, `rank` null, `points` 0 (BR-10.6). The viewer is
  also an edge of the list when their rank falls on the page, so the client pins `viewer` below the list only when it is not there.
  `THIS_MONTH` is the calendar month of the app time zone and `month` names it (`YYYY-MM`); `ALL_TIME` has `month` null. `FRIENDS` is
  the approved followees plus the viewer. A private account is a row with basic identity (`isContentHidden` on the user, BR-10.8).
  `specialBadge` is the most recent monthly winner badge (BR-10.9). A page can be empty (no points this month, nobody scoring among the friends).
- **Statistics.** Every figure of BR-21.1 over non-deleted valid check-ins; `longestStreakDays` is computed on app-time-zone calendar days
  across month boundaries; `provinces.total` is 81 and `visitedCodes` lists the plate codes; `categoryDistribution` counts distinct
  visited places per category. `mostVisitedPlace` and `mostVisitedCity` are null without a check-in.
  *Implementation (P5-06).* The set is every non-deleted check-in, saved non-scoring and flagged ones included (the set of
  `User.checkInsCount` and the visit map, so the figures agree with the profile, BR-21.2); rewards still use scoring-eligible check-ins only.
  The counter figures are the `user_stats` row, `monthlyPoints` and `month` are the current month of the app time zone from the injected clock
  (0 without a row), `provinces.total` is the number of seeded `province` rows, and everything is read in one `REPEATABLE READ` read-only
  transaction. Ties: the place by most check-ins, then the later last visit, then the lower place id in PostgreSQL's `uuid` order (unsigned bytes,
  the order of the canonical lower-case text; not Java's `UUID.compareTo`); the city by most check-ins in it, then the more recent last visit in
  it, then the lower city key in byte order (`"06"` before `"34"` before `"DE:Berlin"`). A place without a city (a Turkish place without a province,
  a foreign place without a first-level area) is in no city. Categories: distinct visited places, largest first, then the category code in byte order.
- **Point history.** The viewer's ledger lines newest first (`createdAt` descending, id descending): awards and `REVERSAL` rows
  (negative `amount`, `reversedReason` names what was taken back). The connection also returns the viewer's `totalPoints` and `monthlyPoints`.

*Privacy shaping (BR-12.7, section 7).* Badges, badge progress and statistics are content of the subject user. When that content is
hidden from the viewer (private account, viewer not an approved follower) nothing is raised: `badgeCollection` returns empty
`badges` and `monthlyBadges` with `isContentHidden` true (and the always-visible `earnedCount` and `hometown`); `badge` returns the
catalog data with `isEarned` false, no `earnedAt`, no `progress` and `isContentHidden` true; `userStatistics` is null. An unknown,
blocked (either way) or suspended user is `NOT_FOUND` in all three. The viewer's own data is never hidden. Challenges, the point
history and the viewer entry of a leaderboard are the viewer's own and have no subject user. Leaderboard rows go through the one
visibility policy (BR-12.8): blocked pairs and suspended users are omitted, private accounts appear with basic identity.

**Admin** (P6-01, implemented; schema file `admin.graphqls`; one example request per operation in `docs/ops/ADMIN_API.md`). Every root field
whose name starts with `admin` requires the role `ADMIN`: anonymous is `UNAUTHENTICATED`, an authenticated non-admin is `FORBIDDEN`, both before
the resolver runs and decided by the name alone in `DenyByDefaultInstrumentation` (an admin field can never be public, and a new one cannot be
forgotten; `AdminAuthorizationIT` enumerates the fields from the runtime schema). The role is the account's current role (D-047). Every write
appends one `admin_audit_log` row in its own transaction (BR-20.4); reads are not audited. No error code was added. Lists are connections
(`first` 1 to 50, default 20) ordered newest first; the plain lists are bounded.

| Operation | Kind | What it does |
|---|---|---|
| `adminUsers(search, suspended, unverified, first, after)` | query | Users with role, verified, suspended, created and the counters; folded search over username, email and names |
| `adminSuspendUser(input: {userId})`, `adminUnsuspendUser` | mutation | BR-12.10; sessions and push tokens revoked, sign-in `ACCOUNT_SUSPENDED`; follows kept; an `ADMIN` account is refused (`userId` / `AdminAccount`) |
| `adminBadges`, `adminCreateBadge`, `adminUpdateBadge` | query, mutations | Definitions validated by the engine's parser; effective at the next check-in (ADM-9); earned badges never revoked |
| `adminChallengeTemplates`, `adminCreateChallengeTemplate`, `adminUpdateChallengeTemplate` | query, mutations | BR-9.3 rules validated by the engine's parser; an active monthly template gets its current instance at once |
| `adminChallenges(templateId, first, after)`, `adminCreateChallenge(input)` | query, mutation | Instances; a one-off instance has no period key, an explicit window and the template's snapshot (D-082) |
| `adminPointRules`, `adminUpdatePointRule(input: {code, amount})` | query, mutation | Amounts 0 to 100000; the next award uses it, never retroactive |
| `adminConfig`, `adminUpdateConfig(input: {key, value})` | query, mutation | Every BR-2 key with type, default, value and bounds; a null value clears the override; effective without a restart |
| `adminPlaces(search, active, first, after)`, `adminUpdatePlace(input)` | query, mutation | Name, category, coordinates, address, locality, area, province, `active`; only the fields edited stay frozen over a provider refresh (D-057) |
| `adminPlaceCategories`, `adminUpdatePlaceCategory(input)` | query, mutation | Names, icon key, `active`; the sixteen codes are a closed set |
| `adminReports(status = OPEN, targetType, first, after)`, `adminResolveReport(input)` | query, mutation | Through `ix_report_status_created`, with a target summary; `ACTIONED` or `DISMISSED`, optional note, optionally the whole target |
| `adminRemoveContent(input: {targetType, targetId, reason, resolveOpenReports})` | mutation | `CHECKIN`, `COMMENT` or `PHOTO` through the owner's deletion paths; idempotent |
| `adminFlaggedCheckIns(first, after)` | query | Check-ins with a moderation flag that still exist |
| `adminClosedMonths`, `adminMonthlyLeaderboard(month, first, after)` | queries | The frozen ranking of a closed month over `LeaderboardArchive` (`first` up to 200); an open month is `NOT_FOUND` |
| `adminUsageStats(from, to)` | query | Users, check-ins and active users for `[from, to)` (default the last 30 days, at most 366) |
| `adminFeedback(first, after)` | query | Feedback newest first (BR-20.5) |
| `adminAuditLog(entityType, action, adminId, first, after)` | query | The audit log newest first |

*Deviations from the planned list and decisions recorded here (P6-01).*
- The planned `adminBadges and upsert` became `adminCreateBadge` and `adminUpdateBadge` (the code, the group and the catalog position are
  immutable, so an update cannot be a create); likewise for templates. `adminCreateChallenge` makes the one-off instance. Added reads:
  `adminChallenges`, `adminPlaces`, `adminPlaceCategories`, `adminFlaggedCheckIns`, `adminClosedMonths`, `adminAuditLog`.
- Rules are typed inputs (`AdminBadgeRuleInput { type, params }`, `AdminChallengeRuleInput`), not a JSON string, and are built into the stored JSON
  and parsed by `BadgeRule.parse` / `ChallengeRule.parse`, the parsers of the engine; a key the type does not use is `NotUsed`, a value the parser rejects
  is `Invalid`, with `field` the parameter (for example `rule.params.n`). The monthly winner badges are seeded and fixed: they cannot be created, and their rule
  and collection membership cannot be changed.
- **Badge counters.** `user_stats.badge_count` counts the holders' ordinary badges of the *active collection*. Deactivating a badge, or taking it out of the collection,
  lowers every holder's counter by one in the same transaction; reactivating raises it. `earnedCount` therefore never exceeds the earned rows the collection shows, and
  earned rows are never touched (BR-7.5). `BadgeEngine.grantReward` already refuses an inactive badge.
- **A landmark zone has one source** (D-080): the `LANDMARK_ZONE` parameters of the active badge. `Place.grantsBadge`, the explore badge places and the engine read them; the zone of the
  seeded landmark place rows (V7) is no longer read.
- **Suspension keeps the follows**, the content and the points; only sessions and push tokens are removed, and `adminUnsuspendUser` revokes any session that is still live, so no session outlives a suspension. Counters of other users that include the suspended user are not recomputed
  (consistent with BR-12.5). An administrator cannot be suspended.
- **Active user** (ADM-8): a session started or refreshed in the window, or an existing check-in created in it, counted once.
- **Categories** cannot be created or deleted (closed enum); names, icon key and `active` change. `Place.active` hides a place from search, explore and new check-ins and leaves history alone.
  The `placeCategories` query returns the active categories only.
- Admin writes take the locks the owning module already takes (account `FOR NO KEY UPDATE`, statistics rows in ascending id order, then check-in rows); see DATA_MODEL section 10 "Admin (V17, P6-01)".

## 11. Current contract notes

*(Maintained by the backend developer: deviations from the baseline, deprecations, open change requests.)*

- **Admin API (P6-01).** The admin operations and the decisions behind them are in section 10 "Admin"; the schema is `admin.graphqls` and the examples are in `docs/ops/ADMIN_API.md`. The admin types, the `AdminChallengeRecurrence` enum and the inputs are used by no mobile document, so `npm run codegen` changed no generated file. Existing non-admin operations and types are unchanged; the one visible effect on them is that `placeCategories` omits categories an administrator switched off and that a place the administrator hid is not offered by search, explore or a new check-in.
- **Schema files** live in `backend/src/main/resources/graphql/`. `system.graphqls` (P0-04) declares
  `scalar DateTime`, `enum Language { TR EN }`, `type AppInfo` and `type Query { ping appInfo }`.
  Later files add fields with `extend type Query` / `extend type Mutation`; the first mutation file
  declares `type Mutation`.
- **`appInfo` is public** (P0-04). The baseline public list in section 3 did not name it; it is
  needed before sign-in for the minimum-version check and the language list and exposes no user data.
- **`DateTime`** output is always UTC with exactly three fractional digits and a `Z` suffix
  (`2026-01-15T10:00:00.000Z`). Input must be a string ending in `Z` (fractional seconds optional,
  offsets such as `+03:00` are rejected).
- **Errors rejected by graphql-java itself** (not by our resolvers) get a section 5 code so clients can
  rely on `extensions.code` for every error. In the `dev` profile they keep graphql-java's standard `message`,
  `locations` and `extensions.classification`. Everywhere else (P6-02, ARCHITECTURE section 6) syntax,
  schema validation and variable or literal errors carry the single message `The request is not valid`, an empty
  `locations` list and no type, field, argument name or value, so an anonymous caller learns nothing about the schema
  and no suggestion text ever appears; the limit rejections (depth, complexity, root fields) and disabled introspection
  keep their own messages, which name nothing. Syntax errors, schema validation errors (unknown field, wrong argument type),
  invalid variable or literal values (for example a malformed `DateTime`), disabled introspection and aborted
  executions (query depth or complexity limit) all map to `VALIDATION_FAILED` (without `fields`).
  Any other unclassified engine error maps to `INTERNAL_ERROR` with a `correlationId` only.
- **Bean Validation** failures map to `VALIDATION_FAILED` with `fields: [{ field, rule }]`, where
  `rule` is the constraint name (for example `NotBlank`, `Size`, `Min`) and `field` the input property path.
- **`INTERNAL_ERROR`** carries `extensions.correlationId`, equal to the `X-Request-Id` response
  header; the message is the fixed text "Internal error". Clients may send `X-Request-Id`
  (8 to 64 characters of `A-Z a-z 0-9 . _ -`); otherwise the server generates one. Every HTTP
  response carries the header.
- **Limits:** query depth 15 and complexity 500 by default (`gezgin.graphql.max-depth`,
  `gezgin.graphql.max-complexity`). Introspection and GraphiQL exist only in the `dev` profile.
- **Denied HTTP paths:** everything except `POST /graphql`, `GET /actuator/health`, `POST /api/media`,
  `GET /api/media/files/*` and (dev only) `/graphiql` answers 401, including unknown paths. The two media
  paths need a bearer token like everything else and answer a JSON 401 body (section 8).

### Identity decisions (P2-01)

- **One auth payload.** `login`, `refreshSession`, `verifyEmail` and `resetPassword` all return `AuthPayload`
  (access token and expiry, refresh token and expiry, `account`). `register`, `resendVerificationCode`
  and `requestPasswordReset` return `CodeRequestPayload`, which has no tokens and also carries the
  server's `resendCooldownSeconds` and `codeTtlMinutes` (BR-2 `auth.*`) so the app never hard-codes them.
- **Verification and reset sign the user in** (fewest steps, UX-1): the emailed code proves the mailbox.
  A successful reset also marks the email verified and revokes every earlier session (BR-16.10). A suspended
  account still gets `ACCOUNT_SUSPENDED` instead of a session.
- **Logout identifies the session by the refresh token in the input**, not by a claim in the access token.
  The access token only authenticates the caller. Logout is idempotent: an unknown, already revoked or
  foreign refresh token answers `success: true` and changes nothing.
- **Refresh** takes only the refresh token and is public, as the mobile refresher calls it without an
  access token (D-045). Unknown, expired, revoked or reused tokens answer `UNAUTHENTICATED`; reuse also
  revokes the family (BR-16.8).
- **No enumeration (BR-16.3).** `resendVerificationCode` and `requestPasswordReset` answer identically for
  known and unknown emails, and their rate limits are keyed by the normalized email address whether or not an
  account exists, so `RATE_LIMITED` reveals nothing. `login` answers `INVALID_CREDENTIALS` for an unknown login
  and for a wrong password; `EMAIL_NOT_VERIFIED` is answered only after the password was correct and carries `extensions.email`, the account's normalized email, so a client that signed in with a username can open the verification screen; no other sign-in failure has details (P2-02).
  Only `register` reports duplicates (`USERNAME_TAKEN`, `EMAIL_TAKEN`).
- **Length limits (input validation):** first and last name 1 to 50 characters after trimming; username 3 to 20
  of `a-z 0-9 . _` (uppercase input is lowercased, reserved words rejected); email at most 254 characters;
  password 8 to 128 characters with a letter and a digit (the upper bound promised in D-024); sign-in
  password 1 to 128 (rules are not re-checked at sign-in); device label at most 100; codes exactly 6 digits.
  `login` is at most 254 characters. P2-02 enforces these with Bean Validation (`VALIDATION_FAILED`).
- **`Account` is the account owner's view only.** The public `User` and profile types arrive with P2-04 and
  are not defined here. `me` is a root Query field declared with `extend type Query`; `identity.graphqls`
  declares `type Mutation` (D-035), and the test-only probe schema extends it.

### Identity implementation notes (P2-02)

- **Session id.** The `sid` claim of an access token is the id of the refresh token family (one family per
  sign-in). Rotation keeps the family, so the access token issued before a refresh keeps working until it
  expires; revoking the family (logout, reuse, password reset or change, deletion, suspension) stops every
  access token of it on the next request (D-047). The role in `me` and in authorization always comes from the
  account row, never from the token.
- **`EMAIL_NOT_VERIFIED` carries `extensions.email`**, the account's normalized email, so a client that signed in
  with a username can open the verification screen. It is raised only after a correct password; no other sign-in
  failure has details.
- **Rate limits** (in-memory, per instance, D-022): the resend cooldown is `auth.codeResendCooldownSeconds`, keyed
  by purpose and normalized email whether or not an account exists; the other thresholds are configuration
  (`gezgin.auth.limits.*`, defaults in `AuthProperties`): 10 failed sign-ins per login and 50 per client address
  per 15 minutes; 10 code verification attempts per email and purpose per 15 minutes (on top of
  `auth.codeMaxAttempts` per code); 5 code emails per email and purpose and 30 per address per hour; 10
  registrations per address per hour; 10 wrong current passwords per account per 15 minutes for
  `changePassword` and `deleteAccount`. A failed sign-in counter is cleared by a successful sign-in.
- **Reuse of a rotated refresh token** revokes the family and answers `UNAUTHENTICATED`, including when two
  requests race with the same token: at most one succeeds.
- **Language** of a new account comes from the first supported language in `Accept-Language`, else Turkish.
- **Reserved usernames** (compared without `.` and `_`): admin, administrator, root, system, support, help,
  gezgin, moderator, mod, staff, official, team, security, abuse, postmaster, webmaster, noreply, info, contact,
  api, www, mail, null, undefined, anonymous, yonetici, destek. They fail with `VALIDATION_FAILED`
  (`field: username`, `rule: Reserved`); a password confirmation mismatch fails with `rule: Mismatch`.
- **Limits added in P2-02 fix rounds.** An operation may have at most 10 root fields, aliases counted individually
  (`gezgin.graphql.max-root-fields`); more is `VALIDATION_FAILED`. A `/graphql` body over 64 KiB
  (`gezgin.graphql.max-request-bytes`) is answered with HTTP 413 and a `VALIDATION_FAILED` error body. Rate-limit
  keys use the client address, with IPv6 clients grouped by /64; the limiter state is partitioned by key family
  (login, verify, code, cooldown, register, password) with 20,000 keys each (`gezgin.rate-limit.max-keys-per-family`).

### Profile, media and settings decisions (P2-04)

- **Schema files:** `profile.graphqls`, `settings.graphqls`, `media.graphqls`, all `extend type Query` /
  `extend type Mutation` (D-035). Stub controllers live in the owning modules: `profile`
  (`ProfileController`, `StaticPageController`), `notification` (`NotificationPreferenceController`),
  `moderation` (`FeedbackController`), `media` (`MediaController`). P2-05 replaces the bodies.
- **Payloads, not bare types.** The five profile mutations all return `ProfilePayload { user, account }`:
  `account` is included because names, username and language live on `Account` too, so the client refreshes
  both cache entries from one response. `updateNotificationPreference` returns the full set of eight.
- **`updateProfile` semantics:** omitted or null = unchanged (so Spring binding needs no absent-versus-null
  distinction); clearing is explicit: empty `bio`, `clearAvatar: true`, `clearCover: true`.
- **`setHometown`** takes a nullable `provinceCode`; null or omitted clears. Unknown code is `VALIDATION_FAILED`.
- **Own profile** is `Account.profile: User!` (no extra round trip after `me`); `user(id)` also works for the own id.
- **`provinces` is authenticated** (reference data used only after sign-in); `staticPage` is the only new public
  operation. Province names are not localized (Turkish proper names).
- **Social platforms:** `INSTAGRAM`, `X`, `FACEBOOK`, `TIKTOK`, `YOUTUBE`, `LINKEDIN`, `WEBSITE`. Any `https` URL is
  accepted for every platform (host checks per platform would be brittle: x.com/twitter.com, fb.com, short links).
- **Static page body** is plain text: paragraphs separated by a blank line, a paragraph starting with `# ` is a
  heading, nothing else is markup. The mobile app renders it with plain text components.
- **Counts** on `User` are always visible (BR-12.7 basic profile), including for private accounts; `isContentHidden`
  concerns only content.
- **Media REST:** see section 8. Success is HTTP 201. Download path `GET /api/media/files/{key}`; the download
  access decision (bearer required or not) is P2-05's, per ARCHITECTURE section 6.

### Profile, media and settings implementation notes (P2-05)

No schema change: the contract of P2-04 is implemented as it was committed.

- **One visibility policy.** `com.gezgin.social.VisibilityPolicy.of(viewerId, targetId)` returns the relationship
  (`SELF` or `NONE` today) and whether content is hidden, or empty when the target does not exist for the viewer
  (unknown, suspended, not yet verified; Phase 4 adds blocked). `user`, `Account.profile` and `User.socialLinks` use
  only its answer; `socialLinks` is not even queried when the policy hides content. Phase 4 fills the follow lookup and
  the block lookup inside the policy, resolvers stay as they are. Media downloads use it too (section 8).
- **`user(id | username)`:** exactly one argument, otherwise `VALIDATION_FAILED` (`field: id`, `rule: ExactlyOneOfIdAndUsername`);
  a malformed id is `VALIDATION_FAILED` (`rule: Format`); unknown, suspended and unverified users are `NOT_FOUND`. A username
  is matched case-insensitively.
- **`Account.profile`** always describes the account itself (the viewer is the account), also inside the payload of
  `login` or `verifyEmail`.
- **`updateProfile`** is one transaction with the profile row locked: when any part fails (taken username, foreign media
  id) nothing changes. Violations are collected (`fields` lists every wrong input). Rules and rule names: names `NotBlank` /
  `Size`; username `Size` / `Pattern` / `Reserved`; bio `Size`; both a media id and its clear flag `Conflict`; a NUL
  character `InvalidCharacters`. Names and bio are trimmed, an empty bio clears it.
- **Avatar and cover.** The media must belong to the caller and be unattached (`MEDIA_INVALID` otherwise, also for a
  malformed id). Attaching is one atomic statement, so a cleanup and an attach cannot both win. The replaced or cleared
  image is deleted at once (row now, files after commit) so its URL stops working immediately. Sending the id of the
  image that is already the current avatar is a no-op, so a retry after a lost response is safe.
- **`setProfilePrivacy`** stores the flag. The BR-12.6 effect (accepting all pending follow requests when the account goes
  public) arrives with the follow requests of Phase 4; there are none to accept before that.
- **`setHometown`:** a code is validated against the `province` table (`VALIDATION_FAILED`, `field: provinceCode`,
  `rule: Unknown`); null or an omitted code clears it.
- **`setSocialLinks`** replaces the whole set in one transaction; `VALIDATION_FAILED` rules per link: `Scheme`, `Host`,
  `Credentials`, `Whitespace`, `Size`, `Format`, `NotBlank`, `Duplicate` (a second link of one platform). Links come back
  in the order of the `SocialPlatform` enum. The URL is stored as sent (trimmed).
- **`setLanguage`** stores `user_profile.language`, which `Account.language` shows and the mail language uses.
- **Notification preferences:** only overrides are stored; the list always has the eight types in the order of the
  `NotificationType` enum, defaults on.
- **`sendFeedback`:** text and version are trimmed; limits 2000 and 32 characters. Rate limit: 5 per user and 30 per client
  address per hour (`gezgin.feedback.*`), counted before validation, address first; the error is `RATE_LIMITED` with
  `retryAfterSeconds`.
- **`staticPage`:** the language is the first supported language of `Accept-Language`, else the default (Turkish). The texts
  are plain files `backend/src/main/resources/static-pages/<slug>.<tr|en>.txt` (`help`, `privacy-policy`, `terms-of-use`),
  loaded and checked at startup. The privacy policy and terms are clearly marked placeholders (HUMAN_TODO H-009: the owner
  replaces the files; `updated:` in the header becomes `updatedAt`).
- **Media URLs** are absolute (section 8). The mobile client may still treat them as opaque strings.
- **REST media errors:** `MEDIA_INVALID` 400, `MEDIA_TOO_LARGE` 413 (`maxBytes`), `RATE_LIMITED` 429 (`retryAfterSeconds`,
  `Retry-After`), `UNAUTHENTICATED` 401, `NOT_FOUND` 404; an unexpected failure is 500 `{ "code": "INTERNAL_ERROR",
  "correlationId": ... }`.

### Places and check-ins decisions (P3-01)

- **Provider places always have an internal id.** `nearbyPlaces` and `searchPlaces` upsert the provider results they
  return (BR-18.1, BR-18.3, BR-18.6), so every `Place` has an id and `createCheckIn` takes only `placeId`. BR-3.4's
  "resolved from the provider reference" therefore happens at search time; `PLACE_NOT_FOUND` answers an unknown id
  everywhere (`place`, `placeCheckIns`, `userCheckIns(placeId)`, `createCheckIn`). The price is that a search writes to the
  database (P3-02 decides the storage rules after checking the provider terms, BR-18.3).
- **Search results are bounded lists, not connections.** `nearbyPlaces` (within `places.nearbyRadiusMeters`, a server
  rule that is not an argument) and `searchPlaces` return at most `limit` entries (default 20, max 50) ordered by distance
  or relevance. They are the answer of one search that mixes stored and provider data, which has no stable cursor; the
  client narrows with `query` or `text`. This is the exception to section 4 for bounded results.
- **Place detail and its check-ins.** `place(id)` carries the viewer's visit info (`viewerVisitCount`,
  `viewerFirstVisitAt`, `viewerLastVisitAt`) and `grantsBadge`; the check-ins come from `placeCheckIns(placeId)` (a connection),
  which keeps `Place` cheap in lists. `obtainableBadges` is filled since P5-03 (BR-7.8); `BadgeSummary` and `ChallengeSummary` gain fields additively later.
- **Categories.** `PlaceCategoryCode` is the stable enum; `PlaceCategory` adds the localized name and `iconKey`
  (lowercase code with hyphens). The radius classes are rule values and are not exposed. A new category later is an
  additive enum value; the app falls back to the `other` icon.
- **Rule values for the app** come from `checkInRules { maxPhotos captionMaxLength maxUploadBytes }` (authenticated,
  read from BR-2 configuration). The check-in radius and the accuracy limit reach the app only inside the
  `TOO_FAR_FROM_PLACE` and `LOCATION_INACCURATE` details.
- **Check-in position.** `position` of `createCheckIn` is nullable so that `LOCATION_REQUIRED` stays reachable; inside it
  `accuracyMeters` is nullable (some devices report none) and a missing accuracy is `LOCATION_INACCURATE` (it cannot be shown to
  be within the limit). `isMocked` defaults to false. No output type has a position field (BR-3.11).
- **`scoringEligible` is only in `CheckInResult`.** It and its reason are returned once, to the author, when the check-in is
  created (and on a replay). `CheckIn` does not carry them: the moderation flags of BR-3.9 and BR-3.10 must not be readable
  by other users and the journal does not need them.
- **Replay is visible.** `CheckInResult.isReplay` is true when the same `clientRequestId` returns the stored result. The
  content is the original result (points lines from the ledger of that check-in, badges and challenges attributed to it); the
  client may show it as it would a fresh one.
- **Gamification shapes exist from now.** `CheckInResult` always has `points { lines total }`, `newBadges`,
  `completedChallenges` and `challengeProgress` (the active challenges whose progress this check-in changed); until Phase 5 the
  last three are empty. `PointReason` is the full list of SEED_CATALOG section 2 (`REVERSAL` never appears in a result), so
  Phase 5 adds no enum value for check-ins. Phase 5 may only add fields. `CheckInResult.user` and `DeleteCheckInPayload.user`
  return the viewer's updated profile, so the client refreshes counts and total points from the mutation.
- **`updateCheckIn`** takes `caption` and `mediaIds` with the profile convention (null or omitted unchanged, empty caption
  clears); a `mediaIds` list is the complete new ordered set, which covers add, remove, replace and reorder (CHK-10). Removed
  photos are deleted. The pre-edit order of errors: unknown, deleted or invisible is `NOT_FOUND`, visible but foreign is `FORBIDDEN`,
  then validation. Points never change (BR-4.8). `CheckIn.editedAt` needs a column that P3-03 adds.
- **`deleteCheckIn` is idempotent for the owner.** Deleting an already deleted check-in of the viewer answers `success: true`
  (a retry after a lost answer is safe, section 6); for anyone else a deleted or unknown check-in is `NOT_FOUND`, a visible
  foreign one `FORBIDDEN`.
- **Visibility.** `checkIn(id)` answers `NOT_FOUND` for everything the viewer may not see (BR-13.2). `userCheckIns` and
  `placeCheckIns` omit what is hidden: a hidden user's journal is an empty connection with `isContentHidden` on `User`,
  `placeCheckIns` silently leaves out hidden and blocked authors. Connections are newest first (`createdAt` descending, `id`
  descending), page size `first` 1 to 50 (default 20), opaque cursors. All of it goes through `VisibilityPolicy` (BR-12.8);
  until Phase 4 fills its follow and block lookups, only the viewer's own and public users' content is visible.
- **Visited places.** `visitedPlaces(userId)` is a plain list: the map clusters on the device and needs all markers, an
  entry is small (id, name, category, position, count, two dates), and one user has at most a few thousand distinct places.
  It is lean on purpose; the sheet of a marker reads `place(id)` and the visits come from `userCheckIns(userId, placeId)`
  (a connection, newest first). `visitedRegions(userId)` gives `cities` (BR-1.3: key is the plate code in Turkey, otherwise
  `<country>:<adminArea>`) and `countries` (name in the request language), each with the number of distinct places and the last visit.
- **Pagination type.** `PageInfo` (`hasNextPage`, `endCursor`) is defined once in `common.graphqls`; Phase 4 connections reuse it.
- **No error code was added.** Section 5 already has every code used here.
- **Codegen.** `npm run codegen` ran against the new schema; the generated client contains only the types that mobile
  documents use, so it did not change until the mobile tasks add documents.

### Places implementation notes (P3-02)

No schema or error-code change. How the four place operations behave where the contract leaves room:

- **Where results come from.** With no Google key (the default) every answer is read from the stored places: the 25 seeded
  landmarks and any provider place stored earlier. With the Google adapter switched on, `nearbyPlaces` and `searchPlaces` ask
  Google first, store what it returns (BR-18.3, BR-18.6) and then answer from the stored places, so every `Place` has an id. A
  Google failure (quota, key rejected, outage) is logged and the stored places answer alone: the client never sees a provider error.
- **`nearbyPlaces`.** The radius is the runtime setting `places.nearbyRadiusMeters`. `query` is folded (case, accents, Turkish
  letters including the dotted and dotless i) and matched as a substring of the folded name; the English names of landmarks are
  searchable with `searchPlaces`, not with this filter. `distanceMeters` is the haversine distance rounded up; the list is ordered
  by that distance, then name (case-insensitive), then id. A valid position far from everything gives an empty list.
- **`searchPlaces`.** Every word of the folded text must occur in the place's name, English name (landmarks), address, locality
  or admin area. Order: name starts with the text, name contains the text, other matches; inside a group the nearest first when
  `near` is given, otherwise by name. With Google switched on, Google's own results come first in Google's order, then the
  stored matches that were not among them.
- **`place(id)`.** `viewerVisitCount` and the two dates come from `user_place_visit` (0 and null without a row; P3-03 writes it).
  `grantsBadge` is true when the place lies within the zone radius of a seeded landmark (provider `SEED`, external id `LM_*`,
  radius = the landmark's check-in radius override), a landmark being inside its own zone (D-017). A Google place whose data is
  older than `places.cacheRefreshDays` is refreshed from Google when it is read; a failed refresh serves the stored data.
- **Stale provider data is not listed.** Nearby and search leave out a stored provider place whose last sync is older than
  `places.cacheRefreshDays` (BR-18.3, storage policy of P3-02); it comes back as soon as the provider returns it again.
  Seeded landmarks are always listed.
- **Rate limit.** Every `nearbyPlaces` and `searchPlaces` request that passes validation counts against one budget per user:
  `gezgin.places.limits.searches-per-user-per-minute` (default 60) in a one-minute window. `place(id)` and `placeCategories`
  are not limited. The error is `RATE_LIMITED` with `retryAfterSeconds`.
- **Validation.** `position` out of range, `query` shorter than 2 characters after trimming (an empty string too), `text`
  outside 2 to 100 characters after trimming, `limit` outside 1 to 50 and a malformed place id are `VALIDATION_FAILED`
  (`fields` names the argument, for example `position.latitude`, `query`, `text`, `limit`, `id`); a well-formed unknown id is
  `PLACE_NOT_FOUND`. An explicit `limit: null` means the default 20.
- **Language.** `PlaceCategory.name` follows `Accept-Language` (first supported language, otherwise Turkish), like the static pages.
  `Place.name` and the address are stored in one language (Turkish for landmarks and for Google data requested with
  `languageCode=tr`).
- **Photos.** `Place.photo` is null for every place in this version: Google photo names expire and photo URLs need the server key,
  so the adapter does not request photos (storage policy of P3-02). The columns `photo_url` and `photo_attribution` exist for
  seed or admin data.

### Check-in implementation notes (P3-03)

- **Order and answers.** `createCheckIn` follows BR-3 exactly and the first failure answers. Authentication is checked before the
  resolver runs; an account that was suspended or whose email is unverified after sign-in has no usable session (D-047), so
  `ACCOUNT_SUSPENDED` is only reachable from `login`, and a signed-in call of such an account is `UNAUTHENTICATED`. A malformed
  `clientRequestId` is `VALIDATION_FAILED` before the replay lookup (there is nothing to look up). Within the input step all
  violations are reported together in `fields` (`clientRequestId`, `placeId`, `caption`, `mediaIds`, `position.latitude`,
  `position.longitude`, `position.accuracyMeters`; rules `Format`, `Size`, `Unique`, `Range`, `Unavailable`).
- **Replay (BR-3.2).** Decided before any other check, so a retry that would now fail rate limits or validation still gets the
  stored result. The result is rebuilt from the stored check-in: the check-in as it is now (an edited caption shows), the stored
  `scoringEligible` and `nonScoringReason`, and the stored awards; `user` is the current profile. A replay of a check-in that was
  deleted since is `NOT_FOUND` and creates nothing (the request id stays used).
- **Location and distance.** Missing accuracy is `LOCATION_INACCURATE`; accuracy equal to `checkin.maxAccuracyMeters` passes. The
  distance is the haversine of ARCHITECTURE section 3.4 in meters; `TOO_FAR_FROM_PLACE` is raised when it is greater than the
  effective radius (exactly at the radius passes) and reports `distanceMeters` rounded up and `allowedMeters`.
- **Rate limits.** The hourly window is the sliding 60 minutes before the request (a check-in exactly one hour old no longer
  counts); the daily window is the current Europe/Istanbul calendar day. Deleted check-ins count. `retryAfterSeconds` is
  the time until the limit lets one more check-in in (when both apply, the longer wait), rounded up, at least 1.
- **Not scoring (BR-3.8 to BR-3.10).** The cooldown window is the last `checkin.samePlaceCooldownHours` hours exclusive of its
  start (a check-in exactly that old does not count); deleted ones count. Implausible travel compares with the viewer's most
  recent check-in, deleted ones included, by the positions of the two places (not the unverified device positions); a check-in in
  the same instant is an unbounded speed. When several reasons apply the most serious is reported: `MOCKED_LOCATION`, then
  `IMPLAUSIBLE_TRAVEL`, then `SAME_PLACE_COOLDOWN`. `checkin.moderation_flag` is set (`MOCKED_LOCATION` or `IMPLAUSIBLE_TRAVEL`,
  whichever applied, mocked first) for BR-3.9 and BR-3.10 whatever reason was reported; a cooldown is not flagged.
- **Editing.** `NOT_FOUND` for an unknown or deleted check-in and for one the viewer may not see, then `FORBIDDEN`, then input
  validation. `editedAt` is set only when the caption or the photo list actually changes. Photos that are removed are deleted at
  once (rows now, files after commit); `mediaIds` names kept photos by their current media id.
- **Deleting.** The photos of a deleted check-in are deleted at once (rows now, files after commit), so their URLs stop working.
  The visit and the counters are recounted in the same transaction (a place with no remaining visit has no `user_place_visit`
  row). A repeated delete by the owner answers `success: true` without publishing an event.
- **Lists.** Cursors are opaque and encode the position `(createdAt, id)` in microseconds (a time outside 1970 to 9999 is a malformed cursor); `first` outside 1 to 50 and a bad
  cursor are `VALIDATION_FAILED` (field `first` or `after`). `placeCheckIns` filters each author through the visibility policy;
  since P4-02 the policy supplies the filter as a SQL predicate (D-066), so the page is filtered and paged in the database: it is
  full whenever enough visible check-ins exist and `hasNextPage` is exact (the 1000-row scan bound of P3-03 is gone).
- **Events and awards (binding for P5-02 to P5-04).** `com.gezgin.checkin.CheckInCreated` and `CheckInDeleted` are published
  inside the transaction. Phase 5 listeners (synchronous `@EventListener`, ordered points, badges, challenges) record their awards in
  `CheckInCreated.awards()`; the check-in service stores that snapshot in `checkin.awards` and builds `CheckInResult` from it,
  and a replay restores it. See `CheckInAwards` for the accumulator and `CheckInRewardsController` for the three reward lists that
  P5-03 and P5-04 resolve from the stored ids.


### Visit map implementation notes (P3-07)

- **Where.** `VisitMapQueries` and `VisitMapRepository` in the `checkin` module; the resolvers sit in `CheckInController`. No schema
  change and no migration: the queries read `user_place_visit` (primary key user, place) joined with `place`, and `province` for the
  Turkish city names.
- **Cost.** `visitedPlaces` is one statement, `visitedRegions` two (cities, countries), plus the constant visibility lookups; the
  number of statements does not depend on the size of the map (`VisitMapIT` counts them for a user with 2 000 places and 4 000
  check-ins). The grouping happens in SQL, so the cities and countries need no per-place work.
- **Order.** Places: last visit descending, then place id descending. Cities and countries: last visit descending, then country
  code and city group ascending. Ties are therefore stable.
- **Cities (BR-1.3, D-060).** Turkey: the province (key = plate code, name from `province`); a Turkish place without a province is in
  no city. Elsewhere: country plus first-level administrative area, compared with `lower(btrim(...))`; a place without an area is in
  no city. When spellings differ only by case or spaces, the first spelling in code-point order names the city and forms the key
  (for example `DE:Bavaria`). The sets always equal the `user_stats.city_count` and `country_count` counters (tested).
- **Country names.** From the JDK locale data (CLDR), `Locale.getDisplayCountry` in Turkish or English chosen by the request
  language (`Accept-Language`, default language when absent or unsupported); the country code itself when the JDK has no name.
- **Privacy.** The viewer's own map is always shown; another user's only when `VisibilityPolicy` (through `CheckInAccess`) says the
  content is visible; hidden gives empty lists with no error; unknown, blocked or suspended is `NOT_FOUND`; a malformed id is
  `VALIDATION_FAILED`.

### Social contract decisions (P4-01)

- **Files and names.** New files `social.graphqls`, `feed.graphqls`, `explore.graphqls`, `notification.graphqls` and
  `moderation.graphqls`; additive fields only in `profile.graphqls` (`User.followsViewer`, `User.hasRequestedViewer`) and
  `checkin.graphqls` (`CheckIn.likeCount`, `commentCount`, `viewerHasLiked`). No type, field or argument was removed or renamed.
- **One payload for every follow operation.** `FollowPayload { user, viewer }` returns the other user as the viewer sees them
  now (`user.viewerRelationship` answers "Following or Request Sent?" for a private account, so there is no separate result
  enum) and the viewer's own profile (the new `followingCount`). Blocking cannot return a `User` (the other user is `NOT_FOUND`
  after it), so `BlockPayload { userId, isBlocked, viewer }` has no user object.
- **Idempotency of the toggles (section 6).** Every toggle returns the resulting state and never fails on a repeat: follow,
  unfollow, remove, cancel, reject, block, unblock, like, unlike, mark read and token registration. `acceptFollowRequest` is a
  no-op success when the user already follows the viewer (a retry), and `NOT_FOUND` when there is neither a request nor a
  follow. `unblockUser` succeeds for an existing user who has not blocked the viewer, and is `NOT_FOUND` for one who blocked the viewer without being blocked back (identical to an unknown id; refines D-064 item 4). `addComment` is the
  one non-idempotent mutation; it has duplicate and rate rules instead.
- **No outgoing request list.** The client cancels from the profile (`viewerRelationship: REQUESTED`), so
  `outgoingFollowRequests` does not exist. `incomingFollowRequestCount` serves the badge of the requests entry.
- **Lists.** Newest first for followers, following, requests, blocked users, likers (by like time), the feed and notifications;
  oldest first for comments. Cursors encode `(timestamp, id)` as for check-ins. Search orders by match quality, so its cursor
  encodes the rank tuple; the order is deterministic and stable while no user is created.
- **Notification shape.** One flat `Notification` object type with nullable references and a `target` discriminator, not an
  interface or union: all eight types are in one list, the client needs one fragment, and Phase 5 only fills `badge` and
  `challenge` (they resolve to `null` until then, which the contract already allows). `BadgeSummary` and `ChallengeSummary` are
  reused. The server sends no display text (BR-15.3). `Notification.comment` is for navigation only; the comment of a deleted
  check-in is gone with it.
- **Push.** `registerPushToken(token, platform)` with Expo push tokens (D-014): accepted shapes `ExponentPushToken[...]` and
  `ExpoPushToken[...]` (both are used by Expo's documentation and libraries), at most 255 characters. A token belongs to one
  user at a time: registering it for a new account moves it, so a shared device does not receive the previous account's pushes.
  The client calls `unregisterPushToken` before signing out (BR-15.6). Push data holds only `notificationId` and `type`.
- **Reports.** A repeated report on the same open target is a success with `alreadyReported: true`, not an error, so the dialog
  shows the same thank-you and the client needs no error path; the first reason and note stay. Reporting needs the target to be
  visible (`NOT_FOUND` otherwise), which means a user reports before blocking. Own content and oneself are `VALIDATION_FAILED`
  (rule `OwnContent`). A photo is reported by `Photo.id`.
- **Comments.** The composer limit is exposed as `commentRules { maxLength }` next to `checkInRules`; the per-minute limit is
  not exposed because the client only reacts to `RATE_LIMITED` with `retryAfterSeconds`. A duplicate within 30 seconds is
  `VALIDATION_FAILED` on `body` with rule `Duplicate`; no new error code is needed.
- **Search and folding.** `searchUsers` and `searchCities` take `text` of 2 to 100 characters after trimming (the length rule of
  `searchPlaces`) and fold case, accents and the Turkish pair dotted and dotless i (`I`, `i`, the dotted capital and the dotless
  letter all match) before matching. Place search stays a bounded list (section 11, P3-01); users and cities are connections
  because they can grow.
- **Explore.** `exploreSections(position?)` returns previews of server-chosen size (a configuration value to be added by P4-05,
  at most 10) with `hasMore`; `exploreSection(kind, ...)` is the paginated "see all". `NEARBY` exists only with a position
  (omitted otherwise, never an empty placeholder); `ExplorePlace.recentCheckInCount` is the scoring-eligible check-ins of the
  last 30 days, an aggregate that reveals no identity (BR-13.5).
- **City page.** `City.code` is the key of `VisitedCity.key`. `placeGroups` lists the three groups with counts; `places(group,
  first, after)` pages one group, because a city can hold thousands of places. A place is in one group: LANDMARKS when it grants
  a badge, else HISTORIC_TOURIST for the categories historic site, museum, ancient city, monument, place of worship and tourist
  area, else OTHER. `badge` is null until Phase 5.
- **Stubs and current app.** Every new operation is mapped and answers `NOT_IMPLEMENTED` until its task. The new `CheckIn` fields are
  real so that no current query breaks: the counts read the existing columns (not maintained before P4-03) and `viewerHasLiked`,
  `User.followsViewer` and `User.hasRequestedViewer` are false until P4-02 and P4-03. This described the state after P4-01; all these operations were implemented by P4-05.
- **No error code was added.** Section 5 has every code used here. No migration was made; the tables of DATA_MODEL sections 4, 5
  and 7 exist as design only (P4-02 to P4-05 create them); where the push token is stored (DATA_MODEL section 3 sketches
  `user_session.push_token`, which would be per session, not per device) is for P4-04 to decide within the behavior above.
- **Codegen.** `npm run codegen` ran; the generated client holds only what mobile documents use, so it did not change.

### Social implementation notes (P4-02)

- **Where.** Module `social`: `SocialController` (thin), `SocialService` (input checks, payloads, lists), `SocialGraph` (the rules, one
  transaction per operation, no dependency on `profile` so that `ProfileService` can call it for the privacy switch),
  `SocialRepository` (SQL), `VisibilityPolicy` and `VisibilityFacts` (the single decision point), `SocialAccountEraser` (order 25).
  Migration V9 (DATA_MODEL section 10, "Social tables (V9, P4-02)").
- **Self and malformed ids.** A malformed `userId` is `VALIDATION_FAILED` (field `userId`, rule `Format`); the viewer's own id is
  `VALIDATION_FAILED` (field `userId`, rule `NotSelf`) on every follow and block operation, checked before any lookup.
- **Order of checks.** Input (`VALIDATION_FAILED`), then the user as the viewer sees it (`NOT_FOUND` for unknown, suspended or blocked in
  either direction), then the state change. `acceptFollowRequest` with neither a request nor a follow is `NOT_FOUND`.
  `blockUser` of a user who blocked the viewer is `NOT_FOUND`; `unblockUser` is a success for an existing, unsuspended user unless that user blocked the viewer and the viewer did not block them (then `NOT_FOUND`, as for an unknown id).
- **Payloads.** After the change both users are read again inside the same transaction: `FollowPayload.user` is the other user as the
  viewer sees them now (`viewerRelationship`, `isContentHidden`, `followersCount`), `viewer` is the viewer's own profile
  (`followingCount`, `followersCount`).
- **Lists.** `followers`, `following` and `incomingFollowRequests` page by `(time, user id)` descending with an opaque cursor
  (`TimeIdCursor`: `t1|<microseconds>|<id>`, Base64 URL). The time is the follow time (an accepted request is dated when it was
  accepted, not when it was made) or the request time. Blocked (either way), suspended and unverified users are filtered in SQL by the
  policy's predicate, so a page is never short because of them and `hasNextPage` is exact. A list of a user whose content is hidden
  from the viewer is an empty connection with `hasNextPage: false`. `incomingFollowRequestCount` runs the same predicate, so it
  equals the number of listed requests. `blockedUsers` lists the viewer's blocks newest first; a user who has also blocked the
  viewer, or who is suspended, is left out.
- **Counters.** `User.followersCount` and `followingCount` are `user_stats.follower_count` and `following_count`, changed only when a
  row was really inserted or deleted, in the transaction of the change. They count approved follows and include suspended followers
  (the lists leave those out), like the like and comment counters of D-064.
- **Privacy switch (BR-12.6).** `setProfilePrivacy(false)` accepts every pending request in the same transaction: the follows are
  created (dated at the switch), the requests deleted, both counters corrected, and each requester gets `FollowRequestAccepted`
  (and the account gets no `NEW_FOLLOWER`). `setProfilePrivacy(true)` keeps every follower.
- **Events (for P4-04).** `com.gezgin.social.FollowCreated` (public account followed: `NEW_FOLLOWER` for the followee),
  `FollowRequestCreated` (`FOLLOW_REQUEST` for the target) and `FollowRequestAccepted` (`FOLLOW_REQUEST_ACCEPTED` for the requester,
  published for an explicit accept and for each auto-accepted request). They are published inside the transaction with
  `ApplicationEventPublisher`, synchronous `@EventListener` like the check-in events, and only when a row really changed (never for a
  repeat call). Listeners must not let a delivery problem escape, because an exception rolls the follow back.
- **Media.** A downloaded avatar or cover follows basic-profile rules: served when the owner exists for the viewer; the avatar (not the
  cover) is also served to the user who blocked the owner, because the blocked list shows it; never to the owner's blocked user. A check-in photo is served when the
  policy shows the owner's content, and the owner always passes as `SELF`.
- **Not in this task.** The BR-12.9 effects on likes, comments and notifications (hidden between a blocked pair, no new like or comment
  on each other) belong to P4-03 and P4-04, which must read blocks through `VisibilityPolicy` (`ofAll`, `foundSql`,
  `contentVisibleSql`). The suspension action and the revocation of the suspended user's sessions (BR-12.10) are P6-01.
- **Locks.** Stats rows are always locked through `SocialRepository.lockStats` (database ordering of the uuid) before they are changed,
  also for the two rows of one follow; the account eraser locks its own stats row too. A privacy switch to public takes the exclusive
  graph lock only when requests are pending; otherwise it locks the owner's account row alone.

### Feed, likes and comments implementation notes (P4-03)

- **Where.** Module `feed`: `FeedController` (thin), `LikeService`, `CommentService`, `FeedRepository` (SQL), `FeedAccountEraser` (order 26),
  the events. The home feed query itself lives in the check-in module (`CheckInQueries.homeFeed`, `CheckInRepository.feedPage`) because it
  selects check-in rows and builds `CheckIn` views; the feed module reaches the check-in module only through the public
  `CheckInDirectory` (visibility-checked lookup and lock, counters, view). Migration V10 (DATA_MODEL section 10, "Likes and comments").
- **Home feed.** Own check-ins (decision: BR-13.1 says "plus the viewer's own", so a user who has checked in sees their own check-ins even
  when they follow nobody) and those of the approved followees, non-deleted, filtered in SQL by `VisibilityPolicy.contentVisibleSql`
  (blocked, suspended and unverified authors are left out even when a stale follow row exists; a followed private account stays visible
  because the follow is approved). Order and cursor: keyset on `(created_at desc, id desc)` (`CheckInCursor`, the same opaque cursor as
  the other check-in lists, microsecond precision), so a page is a position, not an offset: check-ins that arrive while the viewer
  reads are always newer than everything already listed and never shift, repeat or skip a row of the later pages (the mobile merge of
  D-065 relies on this). Pages are exact (`first` rows whenever enough visible rows exist, `hasNextPage` exact); there is no N+1: the
  authors, places, photos and the viewer's likes of a page are loaded in a fixed number of statements. One limit of any
  `created_at` keyset: a check-in whose transaction commits after a later-created one was already served can appear only on a refresh,
  not on the following pages.
- **Likes.** `likeCheckIn` and `unlikeCheckIn` return the check-in after the change (`likeCount`, `commentCount`, `viewerHasLiked`).
  The primary key decides whether a row changed; `like_count` changes, and the event is published, only then, inside the transaction.
  A hidden, deleted, blocked-pair, suspended-owner or unknown check-in is `NOT_FOUND`, identical in all cases (also for unlike). The
  visibility decision is taken under the locks of DATA_MODEL section 10. `viewerHasLiked` is computed per page in one statement by
  `CheckInViewAssembler` and is correct in every place a `CheckIn` appears. `checkInLikers` lists the users most recent like first
  (`TimeIdCursor`, `likedAt desc, userId desc`), leaving out in SQL (`foundSql`) blocked (either direction), suspended and unverified users;
  a private account that liked is listed with its basic profile (`User.isContentHidden`), like in every user list.
- **Comments.** The order of checks of `addComment` is the contract's: visible check-in (`NOT_FOUND`), input (`body`: `NotBlank` after
  trimming, `Size` above `comment.maxLength` counted in code points), duplicate (same trimmed text, same author, same check-in, a live
  comment created less than 30 seconds ago: `Duplicate`), rate (`comment.maxPerMinute` comments by the author, deleted ones included, with
  a creation time in the last 60 seconds: `RATE_LIMITED`, `retryAfterSeconds` = whole seconds, rounded up, until the oldest relevant
  one leaves the window). One user's comments run one after the other (account lock), so both limits are exact under concurrent calls.
  The list is oldest first (`created_at, id`, `TimeIdCursor`); comments of authors who do not exist for the viewer (blocked either way,
  suspended) are left out in SQL. `viewerCanDelete` is "the viewer is the author or the owner of the check-in" in the list and in the
  add payload (always true for the new comment of its author).
- **Deleting a comment.** The author and the owner of the check-in (BR-14.5). The comment row stays with `deleted_at` (so a repeat by them
  is a success and the counter changes once); a deleted comment is `NOT_FOUND` for everyone else. `FORBIDDEN` only for someone who can see
  the check-in and the live comment and is neither author nor owner. When the author does not exist for the viewer (blocked, suspended) the
  comment is `NOT_FOUND` for the viewer, who cannot see it listed either.
- **Counters.** `likeCount` and `commentCount` count rows of hidden users too, so they may exceed the lists (D-064). `commentCount` counts
  live comments only.
- **BR-6.7 and BR-12.9 (decisions).** A deleted check-in keeps inert like and comment rows that no read reaches (every operation looks the
  check-in up first and treats a deleted one as unknown); counters keep equal to the rows. A block deletes nothing: likes and comments of
  the pair are hidden through the policy in both directions and come back when the block is lifted; neither can like or comment on the
  other's check-ins. The notifications between the pair are P4-04's (BR-15.7).
- **Events (for P4-04).** `com.gezgin.feed.CheckInLiked` (`checkInId`, `ownerId`, `likerId`, `at`), `CheckInUnliked` (same fields; for
  BR-14.2 "unliking removes that notification if still unread") and `CommentAdded` (`commentId`, `checkInId`, `ownerId`, `authorId`, `at`).
  They are published synchronously inside the transaction, only when a row really changed, and never when the actor is the owner (BR-15.2).
  The 24-hour rule of BR-14.2 ("re-liking within 24 hours does not notify again") is the listener's: the like row of an earlier like is
  gone after an unlike, so the listener keeps its own notification row (or timestamp) as the memory. Listeners must not let a delivery
  problem escape, because an exception rolls the like or comment back.
- **Account deletion.** The account's likes and comments are erased and the counters on the check-ins of other users corrected in the same
  transaction (`FeedAccountEraser`, order 26); those on its own check-ins go with the check-ins.
- **Duplicate window boundary.** A comment is a duplicate when the earlier live comment with the same trimmed text, author and check-in is
  strictly younger than 30 seconds; at exactly 30.000 seconds the same text is allowed (tested at 29.999 s and 30.000 s).
- **Control characters (all free text).** One shared check, `ControlCharactersInstrumentation` (module `common.graphql`), runs before the
  resolver of every root field and inspects every string argument, also inside input objects and lists, so no stored free text can
  contain one: comment body, check-in caption, names, bio, username, social link URLs, feedback text, search text and any future
  input. A string with U+0000 (which PostgreSQL cannot store and would otherwise be `INTERNAL_ERROR`), another C0 control (U+0001 to
  U+0008, U+000B, U+000C, U+000E to U+001F) or DEL (U+007F) is `VALIDATION_FAILED` with `fields: [{ field, rule: "Characters" }]`,
  `field` being the input field or argument name (`body`, `caption`, `bio`, ...). Tab, line feed and carriage return are allowed
  (multi-line text). This check comes before the field rules (`NotBlank`, `Size`, `Format`) of the resolver, and the profile rule
  `InvalidCharacters` (section 11, P2-04) still applies afterwards to the fields that have it.
- **Not in this task.** Reporting a comment (P4-05), notification rows (P4-04).

### Notifications and push implementation notes (P4-04)

- **Where.** Module `notification`: `NotificationController` (thin), `NotificationService` (list, read, mark), `NotificationDirectory`
  (the public way to create a notification, for Phase 5), `NotificationListeners` (the social and feed events, and `SessionsRevoked`),
  `PushTokenService`, `PushDispatcher` with the `PushSender` port (`LoggingPushSender` default, `ExpoPushSender`), `PushTexts`.
  Migration V11 (DATA_MODEL section 10, "Notifications and push (V11, P4-04)").
- **Creation.** `NEW_FOLLOWER` from `FollowCreated`, `FOLLOW_REQUEST` from `FollowRequestCreated`, `FOLLOW_REQUEST_ACCEPTED` from
  `FollowRequestAccepted`, `CHECKIN_LIKED` from `CheckInLiked`, `CHECKIN_COMMENTED` from `CommentAdded`. Never when actor and recipient
  are the same (also a database check). The three user-only types are not created again while the recipient has an unread notification of
  that type from that actor (a follow and unfollow loop cannot flood). The badge, challenge and champion types have no trigger yet;
  `NotificationDirectory.create(NewNotification)` is the API the Phase 5 engines call inside their transaction.
- **Likes (BR-14.2).** A like notifies the owner unless the same liker already caused a notification on that check-in within
  `gezgin.notification.like-renotify-hours` (24); an unlike removes the notification while it is unread, and the window is remembered in
  `checkin_like_notice`. So like, unlike, like within 24 hours leaves the owner with no notification; after 24 hours the like notifies
  again.
- **Hiding (BR-15.7).** At read time, by one SQL predicate shared by `notifications`, `notification(id)`, `markNotificationRead` and
  `unreadNotificationCount`: a notification whose actor is blocked (either way) or suspended, or whose check-in or comment is deleted,
  is not listed, not counted, and is `NOT_FOUND` by id. Nothing is deleted, so an unblock brings them back. A page is filled from the
  shown rows only (`hasNextPage` is exact), `markAllNotificationsRead` marks every row of the viewer (hidden ones too), and the unread
  count it returns is therefore 0.
- **Push.** After commit only (a synchronization of the business transaction), on a virtual thread, to all tokens of the recipient, only
  when `NotificationPreferenceService.isPushEnabled` for the type. Data is `{ notificationId, type }`; title and body are localized in
  the recipient's language (`PushTexts`; the actor by first name; never comment or caption text). No push when the actor does not exist
  for the recipient. Any failure of the sender, of the delivery or of the notification listener is logged by exception type and swallowed:
  the like, comment, follow or accept commits. `DeviceNotRegistered` removes that token. Receipts (the later delivery check) are not polled.
- **Push tokens.** One row per device in `push_token` (not `user_session.push_token`, DATA_MODEL section 10). Format
  `Expo(nent)?PushToken[...]` without spaces or brackets inside, at most 255 characters; otherwise `VALIDATION_FAILED` (`token`, `Format`);
  empty is `NotBlank`. `registerPushToken` allows 30 calls per user and hour (`gezgin.notification.register-per-hour`), `RATE_LIMITED`
  after that; the call is checked for input first. `unregisterPushToken` removes only the caller's token. Sign-out, reuse of a refresh
  token, password reset and password change remove the tokens of the ended sessions (BR-16.9), so the client's `unregisterPushToken` before
  sign-out is a convenience, not the only protection.
- **Order of checks.** `notification(id)` and `markNotificationRead`: malformed id `VALIDATION_FAILED` (`id` or `notificationId`,
  `Format`), then `NOT_FOUND`. `notifications`: `first` outside 1 to 50 is `VALIDATION_FAILED` (`first`, `Range`), a bad cursor
  (`after`, `Cursor`).
- **No schema change, no codegen.** The `*.graphqls` files are untouched.

### Search, explore and reports implementation notes (P4-05)

- **Folding.** The text is trimmed (2 to 100 characters counted in code points, `VALIDATION_FAILED` on `text` with rule `Size`), folded with
  `TextFolding` and matched against the stored values folded by the SQL function `gezgin_fold` (migration V12; a test proves it equals the
  Java function), so `i`, `I`, the dotted capital I and the dotless i all match each other and Turkish letters match their plain forms.
  `%` and `_` in the text are literals. The checks run in this order: input, page size and cursor, then the per-user limit (60 per minute,
  `gezgin.social.searches-per-user-per-minute`, `gezgin.places.limits.searches-per-user-per-minute`; a request that fails validation is not counted).
- **User search.** A user matches when the first name, the last name, the username or `first last` starts with the text (rank 0) or contains
  it (rank 1). Order: rank, username (lower case, code-point order), id. The viewer, blocked users in either direction, suspended and
  unverified users are filtered in SQL with `VisibilityPolicy.foundSql`, in the statement that cuts the page, so a page is never short
  and `hasNextPage` is exact. Users are built by the profile module through the policy (a private account appears with basic identity).
- **Cursors of ranked lists.** User search, city search and the explore and city place lists use one opaque cursor (`RankCursor`) that
  holds the ascending sort tuple of the last row. A malformed cursor, or one whose id part is not a UUID where an id is expected, is
  `VALIDATION_FAILED` on `after` with rule `Cursor`. Because it names a position by values, it stays valid when rows appear or vanish.
- **City search.** The 81 provinces always exist (also with no stored place, `placesCount` 0) and the other cities come from the stored
  places: country plus first-level area compared case-insensitively, keyed `CC:Name` with the first spelling in code-point order, exactly
  `VisitedCity.key` (D-062). A place without an area, or a Turkish place without a province, belongs to no city. Provider rows older than
  `places.cacheRefreshDays` are not counted or listed, as in place search. Order: prefix before contains, then folded name, then code.
- **Explore.** `exploreSections` answers `NEARBY` (only with a position), `POPULAR`, `BADGE_PLACES`; `exploreSection` is the same query with a
  page size and cursor, so a preview is the first rows of "see all". The preview size is the runtime setting `explore.previewSize`
  (default 10), clamped to 1 to 10. `distanceMeters` is filled for every section when a position is given (rounded up; it never changes
  the order of `POPULAR`). `NEARBY` uses the nearby radius setting and the provider path of `nearbyPlaces` and shares its per-user budget;
  `POPULAR` and `BADGE_PLACES` have their own budget for "see all" (the same size, 60 per minute). Order: `NEARBY` distance (rounded up),
  name, id; `POPULAR` recent check-ins descending, name, id; `BADGE_PLACES` distance with a position, otherwise recent check-ins, name, id.
- **Popular.** `recentCheckInCount` counts scoring-eligible, not deleted check-ins of the last 30 days (`created_at >=` now minus 30
  days) of every account that is not suspended, private accounts and users who block the viewer included: it is a global aggregate, the
  same for every viewer, so ordering and cursors do not depend on who asks, and it reveals no identity (BR-13.5). A place without such
  a check-in is not popular. `place.checkin_count_30d` stays unused: the count is computed from `checkin` (index `ix_checkin_popular`).
- **Badge places and `grantsBadge`.** `BADGE_PLACES` lists exactly the places for which `Place.grantsBadge` is true; the SQL form of the
  zone rule (`ExploreRepository.GRANTS_BADGE`) is tested against the Java rule (`LandmarkZones`) on a grid around a landmark.
- **City page.** `city(code)` resolves a province code (`01` to `81`) or `CC:Area` in any spelling and answers the canonical key; an
  unknown or malformed code is `NOT_FOUND`, a blank one `VALIDATION_FAILED` (`code`, `NotBlank`). Groups: `LANDMARKS` (the place grants a
  badge), `HISTORIC_TOURIST` (not a landmark and category `HISTORIC_SITE`, `MUSEUM`, `ANCIENT_CITY`, `MONUMENT`, `PLACE_OF_WORSHIP` or
  `TOURIST_AREA`), `OTHER`; every place is in exactly one group and the three counts add up to `placesCount`. Landmarks are ordered by name
  (then id), the other groups by recent check-ins descending, then name, then id. `badge` is null.
- **Reports.** `reportContent` checks in the order of section 10. Visibility is never decided in the moderation module: a user by the
  policy (a private user can be reported: the basic profile is visible), a check-in and a photo (`Photo.id`) through
  `CheckInDirectory`, a comment through `FeedDirectory` plus the visibility of its check-in. Hidden, blocked, suspended, deleted and
  unknown targets are all `NOT_FOUND`; own content (a user, check-in, comment or photo of the reporter) is `VALIDATION_FAILED`
  (`targetId`, `OwnContent`) and is checked once the target is known to exist. `note` is trimmed, empty means none, at most 500 code points.
  A `targetId` that is not a UUID is `Format`. Both input violations are reported together.
- **Report limit.** At most `report.maxPerHour` (default 10) new reports per user in a sliding hour (the reports with `created_at` in
  the last hour, resolved ones included); the answer carries `retryAfterSeconds` until the oldest counted report leaves the window. A
  repeat on an open report is answered before the limit and is not counted. One reporter's reports run one after the other (the
  reporter's account row is locked), so duplicates and the limit are exact; `uq_report_open` is the final guard.
- **No schema change, no codegen.** The `*.graphqls` files are untouched.

### Gamification contract decisions (P5-01)

- **Schema files and stubs.** New: `badge`, `challenge`, `leaderboard`, `statistics`, `points` (`*.graphqls`); `gamification.graphqls`
  only grew. The six queries are stubs in `gamification/GamificationController` (they throw `NOT_IMPLEMENTED`; anonymous callers are
  `UNAUTHENTICATED` first, deny by default) over the view records of `GamificationViews`, which P5-02 to P5-06 fill without changing a
  field. Existing resolvers (`Place.obtainableBadges`, `City.badge`, `Notification.badge` and `challenge`, the three reward lists of
  `CheckInResult`) are unchanged: they keep their empty and null answers until P5-03 and P5-04. `GamificationContractIT` holds a document
  that selects every field of each operation; `PrivacyEnumerationIT` lists the six roots as `NOT_IMPLEMENTED`, to be moved to `OWN` or a
  probed kind (with the probe) by the task that makes each real.
- **No mutations and no new error code.** Rewards come only from the check-in, challenge and monthly-close paths. Every failure fits an
  existing code (`VALIDATION_FAILED`, `NOT_FOUND`).
- **Collection shape.** One round trip returns the whole page of the badges screen: the 50 rows with state and progress, the "x / 50"
  numbers (`earnedCount`, `totalCount`), the hometown province and the monthly winner badges. The catalog data stays in `BadgeSummary`;
  the state of one user lives in `UserBadge`, so the same summary serves place, city, notification and result. A monthly winner badge
  is one definition earned once per month: `UserBadge.month` and the month in the name tell them apart, and `badge(id, month)` selects one.
- **`earnedBadgesCount` is the collection count.** `User.earnedBadgesCount` and `BadgeCollection.earnedCount` count earned collection
  badges only; monthly winner badges and the hometown badge are shown separately (BR-7.2, BR-8.2).
- **Hidden content.** Per BR-12.7 and section 7: collection lists empty with `isContentHidden`, badge detail without state,
  statistics null; never an error, and `NOT_FOUND` for blocked or suspended users. The hometown stays visible (basic profile).
- **Challenges are the viewer's own.** There is no `userId` argument: challenge progress of other users is not exposed, so no privacy
  decision is needed. Every section is a connection (the completed and past sets grow every month).
- **Leaderboard.** One query, one connection type extended with `viewer`, so the viewer entry cannot be forgotten (`LeaderboardViewer`
  is non-null). Ranks are dense over the rows the viewer can see; a block therefore never leaves a gap, and the viewer's rank can differ
  between viewers when blocks differ (decision for P5-05, open to a documented refinement). `LeaderboardEntry.user` is a `User`, so a
  row opens the profile and carries `viewerRelationship` and `isContentHidden` without a second request. A past-month archive is not a
  user-facing feature (PRD section 22 shows no archive), so no winners query is added; the admin archive is P6-01.
- **Statistics are nullable, not an error,** when hidden, because there is no meaningful empty value for a set of figures; the client
  already reads `User.isContentHidden`.
- **Point history** is the viewer's own and carries what a ledger row can show without more requests: place name, badge, challenge title
  and the reversed reason. It returns the totals too, so the screen header needs no second query. A line for `CHECKIN_BASE` and the like
  has `badge` and `challengeTitle` null.
- **Check-in result unchanged.** `PointsBreakdown`, `PointLine`, `PointReason` and the three reward lists are enough for the celebration
  (CHK-12, CHK-13): points and totals from the breakdown, the badge and challenge summaries now carry description, unit and the new
  progress, and `CheckInResult.user` carries the new totals.
- **Artwork keys** follow the format in section 10; P5-03 seeds them and P5-07 renders them. The key of a monthly winner badge is the
  same for every month (`monthly-champion`); the month is data (`UserBadge.month`).
- **Code generation.** `npm run codegen` was re-run. The generated client contains only the operations the app writes (preset
  `client`, operation types only), so no file under `mobile/src/graphql/` changed; `codegen:check` passes.

### Points engine (P5-02)

- **`pointHistory(first, after)` is real.** The viewer's own ledger, newest first (`createdAt` descending, then id descending), page size 1 to 50
  (default 20, else `VALIDATION_FAILED` on `first`), opaque keyset cursor (a malformed one is `VALIDATION_FAILED` on `after`). `totalPoints` is
  `user_stats.total_points` (the sum of the whole ledger) and `monthlyPoints` the current app-timezone month's `user_monthly_points`. A row
  shows its `amount` (negative for a `REVERSAL`), `reason`, `reversedReason` (the reason of the award a reversal takes back), `createdAt`,
  `month` (the month of creation, so a reversal made in February of a January award says `2026-02`) and `placeName`. `placeName` is the place of
  the check-in for check-in awards and for the reversals of them, and the place of a `FIRST_VISIT_PLACE` award or its reversal (the schema
  description says so since the P5-02 fix round; no shape change); it is null for city and country bonuses, badge and challenge rows and
  when the place is gone. `badge` and `challengeTitle` are null until P5-03 and P5-04 resolve them from the row's source (the view carries the
  non-schema `sourceType` and `sourceId` for that). The deleted check-in's place still labels the reversal, because the ledger is the user's own.
- **`CheckInResult.points`** carries what the points listener recorded: `CHECKIN_BASE`, `CHECKIN_WITH_PHOTO`, `FIRST_VISIT_PLACE`,
  `FIRST_VISIT_CITY`, `FIRST_VISIT_COUNTRY` (BR-4.4), one line per reason in the order of the enum and a total; a non-scoring check-in has no
  lines and total 0. A replay returns the stored lines even when a rule amount changed since. `User.totalPoints` (the result's `user`
  and `deleteCheckIn.user`) is the ledger total after the transaction.
- **No operation changes points directly (BR-4.9).** There is no mutation or input field named for points; the only writers are the check-in
  listeners, the award API used by the badge and challenge engines and, later, the admin API (P6-01). `PointsIT` scans the schema for it.

### Badge engine (P5-03)

- **`badgeCollection(userId)` and `badge(id, userId?, month?)` are real.** No schema or field changed (the mobile code generation was not re-run). `badgeCollection.badges` is the active
  collection in catalog order (`badge.sort_order`); `totalCount` is its size (50 with the seed), `earnedCount` is `User.earnedBadgesCount` (the counter `user_stats.badge_count`, collection badges only).
  `progress` is `current` of `target`, never above the target: count rules read the user's scoring-eligible, non-deleted check-ins (`FIRST_CHECKIN` 0/1 or 1/1, `ALL_TR_PROVINCES` over the number of
  provinces, 81), landmark, city and monthly badges 0/1 until earned, and an earned badge is `target` of `target`. `monthlyBadges` lists the user's monthly winner badges, most recent month first, with the
  month in the name (`Kasım 2026 Şampiyonu`, `November 2026 Champion`); they are in neither count. `badge` of a monthly badge with `month` answers that month (earned or not); without it the most recent earned month,
  or the unearned catalog entry with the generic name. `condition.target` is null for landmark, city and monthly rules, 1 for `FIRST_CHECKIN`, 81 for the provinces badge; `condition.text` is built from the rule
  data in the request language; `relatedPlace` is the seeded landmark place (with the viewer's visit fields) and `relatedCity` the city page entry of a city badge. Privacy as section 7 says:
  hidden content gives empty lists and `isContentHidden` (`earnedCount` and `hometown` stay), `badge` of hidden content has no state, no date and no progress but its catalog data; unknown, blocked
  (either way) and suspended users are `NOT_FOUND`; an unknown or inactive badge is `NOT_FOUND`; a malformed `id`, `userId` or a `month` that is not `YYYY-MM` is `VALIDATION_FAILED`.
- **Embedded badges.** `Place.obtainableBadges` (BR-7.8): the active landmark badges whose zone contains the place (distance from the zone centre to the place `<=` the radius), then the city badge of its
  city; it agrees with `Place.grantsBadge` for the seeded zones (a test checks every seeded landmark and rings of places around it). `City.badge` is the active city badge of the province (null for a province
  without one and for cities outside Turkey). `Notification.badge` resolves `BADGE_EARNED` and `MONTHLY_CHAMPION` (also for a badge deactivated since; the month names a monthly badge).
  `PointTransaction.badge` is filled for badge awards. `CheckInResult.newBadges` lists the badges of the check-in; the lines `BADGE_STANDARD` and `BADGE_SPECIAL` of `points` carry their points, so `points.total`
  includes them; a replay returns the stored ids and lines. The catalog is read once per request (kept in the GraphQL context), so lists of places, cities or notifications cost a fixed number of statements.
- **Names and amounts.** `BadgeSummary.name`, `description` and `rewardPoints` follow the request language and the badge's reward (its own number, else the tier amount from `point_rule`, 0 for monthly badges).
- **Hometown** (BR-8): unchanged since P2-05 (`User.hometown { code name artworkKey }`, `artworkKey` `hometown-<plate code>`); setting it awards nothing, creates no notification and no `earned_badge` row (tested).
- **Behavior notes.** Landmark and city badges are earned by a valid, unflagged check-in (BR-7.4, see "Flagged check-ins"); count badges only by scoring-eligible ones. A badge is never revoked: deleting a
  check-in keeps badge, points and count (BR-6.5). No error code was added.
- **Flagged check-ins (fix round 1).** A check-in whose reason is `MOCKED_LOCATION` or `IMPLAUSIBLE_TRAVEL` earns no landmark or city badge, now or later; a `SAME_PLACE_COOLDOWN` check-in stays valid for them;
  count badges still need a scoring-eligible check-in. `Place.obtainableBadges` and `grantsBadge` describe the place and are unchanged by this.
- **`earnedCount` after a deactivation (decided in P6-01).** `earnedCount` is the counter `badge_count`, which counts the holders' ordinary badges of the active collection: deactivating a badge, or taking it out of the collection, through the admin API lowers the counter of every holder by one (and reactivating raises it), so `earnedCount` never exceeds the earned rows `badges` shows. A bare database update of `badge.active` does not adjust it. `obtainableBadges` and `grantsBadge` both read the `LANDMARK_ZONE` rules of the active badges, so an admin edit of a zone moves both (section 10 "Admin").

### Challenge engine (P5-04)

- **`challenges(section, first, after)` is real.** No schema or field changed (the mobile code generation was not re-run). It is the viewer's own: no argument names another user. Orders as the schema says:
  `ACTIVE` soonest `endsAt` first, `COMPLETED` most recent `completedAt` first, `PAST` most recent `endsAt` first, ties by id descending; page size 1 to 50 (default 20, else `VALIDATION_FAILED` on `first`),
  an opaque keyset cursor on (the ordering time, id) (a malformed one is `VALIDATION_FAILED` on `after`).
- **Sections (BR-9.6).** `ACTIVE`: instances whose window contains the answer time and that the viewer has not completed, also those the viewer has no progress row for (`current` 0, BR-9.2); listing writes nothing.
  `COMPLETED`: every challenge the viewer completed, of any period. `PAST`: ended instances the viewer did not complete, with status `EXPIRED` and the progress reached; instances that ended before the viewer's account was created are
  left out (the viewer could not take part; recorded as D-proposal in the P5-04 report). A completed challenge is never in `PAST`.
- **Fields.** `status`: `COMPLETED` when the viewer's row is completed, else `EXPIRED` once `endsAt` has passed, else `ACTIVE` (expiry is a read-time rule, nothing is stored). `current` is within [0, `target`] (BR-9.7) and equals `target`
  when completed. `remainingSeconds` is computed at answer time from the server clock (rounded up, 0 once ended, also for a completed challenge of a past period). `title` is "<template name> \u— <month and year>" in the request
  language ("Night Traveler — December 2026", "Gece Gezgini — Aralık 2026"); `description` is built from the rule (hours as `21:00` and `06:00`, categories by their localized names) so it cannot disagree with what is counted; `unit`
  follows the rule type (`CHECKINS`, `DAYS`, `BADGES`, `PLACES`, `CITIES`); `periodMonth` is the app-timezone month of the instance (null for a one-off instance); `rewardBadge` is the reward badge or null (no seeded template has one).
- **`CheckInResult.completedChallenges`** lists the challenges the check-in completed (status `COMPLETED`, `current` = `target`, `completedAt`), in the order they were completed; `CheckInResult.challengeProgress` lists the active
  challenges whose progress the check-in changed, with `status` `ACTIVE` and the progress at that time, never one that the same check-in completed. Both are stored as ids and progress values in `checkin.awards`, so a replay (BR-3.2) shows the
  same lists (the progress is the value of the time of the check-in, the other fields are read now). The points of the completion are the line `CHALLENGE_COMPLETED` of `points`; a reward badge is in `newBadges` with its `BADGE_STANDARD`
  or `BADGE_SPECIAL` line.
- **`Notification.challenge`** resolves `CHALLENGE_COMPLETED` with the viewer's own row (the notification is the viewer's own); `PointTransaction.challengeTitle` is the title of the instance, in the request language, for `CHALLENGE_COMPLETED` rows.
- **Behavior notes.** Only scoring-eligible check-ins advance a challenge (BR-1.5): a same-place cooldown, mocked-location or implausible-travel check-in changes nothing. A completed challenge and its reward stay when check-ins are
  deleted (BR-6.6); active ones are recounted. No error code was added.

### Leaderboards and the monthly close (P5-05)

- **`leaderboard(audience, period, first, after)` is real; the schema is unchanged** (no codegen). Page size: an explicit `first` is 1 to 50 (else `VALIDATION_FAILED` on `first`); **when `first` is not sent the default is the BR-2 setting `leaderboard.pageSize` (50 by default, read on every request, clamped to 1 to 50), unlike the other connections** (BUSINESS_RULES outranks this document; the schema still declares `first = 20`, which the resolver ignores unless the client sent the argument, in the document or by a supplied variable); the cursor is opaque (a malformed, forged or foreign one is `VALIDATION_FAILED` on `after`). It is
  keyset-paged on the BR-10.4 order and carries the rank of its row, so a page needs no count. `endCursor` is set whenever the page has rows; `hasNextPage` is the truth.
- **D-074 confirmed: ranks are dense over the rows the viewer can see.** Users hidden from the viewer (blocked either way, suspended, unverified) are not in the list and leave no gap, so `viewer.rank` equals the position of the viewer's own row, and nothing about a block can be read from
  the numbers. Two viewers may therefore see different ranks for the same user when their blocks differ; this is intended. The viewer entry is computed in the same read-only `REPEATABLE READ` snapshot as the page. The frozen archive (below) has no viewer and ranks every ranked user.
- **Specifics.** `FRIENDS` is the approved followees plus the viewer (a pending request does not count); the viewer is part of the list when they have points. A private account is a row with basic identity (`isContentHidden` true) and **no `specialBadge`** unless the viewer
  may see its content: badges are content (BR-12.7), BR-10.8 allows only avatar, name, username and points for a stranger. The viewer's own row and `viewer.specialBadge` always show the viewer's badge. `specialBadge` is the most recent monthly winner badge by month, and within a
  month the best rank, as a `UserBadge` (`isEarned` true, `month` the month won, `progress` 1 of 1, the badge name with the month, for example "Aralık 2025 Şampiyonu").
- **Monthly close.** A backend job (no client operation), at startup and every ten minutes: every past month not yet closed, oldest first, is frozen, its top three get the winner badges and a `MONTHLY_CHAMPION` notification (`month` and `badge` set, target `LEADERBOARD`, push
  after the commit), once. The details, the lock protocol and the decision on late awards are in DATA_MODEL section 10 "Leaderboards and the monthly close (V16, P5-05)".
- **Archive for P6-01.** The public Java service `LeaderboardArchive` (`com.gezgin.gamification`) is what `adminMonthlyLeaderboard(month)` calls: `closedMonths()` and `ranking(month, first, afterRank)` (a page of rank, user id, username and names while the account exists,
  points, tie-break time; empty for a month that is not closed; `first` 1 to 200). The admin check is the caller's. No GraphQL type was added here.
- **Privacy.** `PrivacyEnumerationIT` classifies `Query.leaderboard` as a probed query: in every scenario (private owner, blocked either way, suspended) the owner's content is absent, the blocked, blocking and suspended owner is not a row of any of the four views and does not
  appear by id or username, and a private owner is a row with `isContentHidden` and no badge.
- **Use `viewer.rank` for "your rank".** The `rank` of a row is the cursor's rank plus its position, so it is stable while paging; `viewer.rank` is a live count taken in the same snapshot as the page. They agree within one response, but a page fetched later may show ranks that differ from a newer `viewer.rank` when points changed in between. A row the policy drops after the page was cut takes no rank and never appears in `endCursor`.

### Development clock control (P6-04, `dev` profile only, not part of the product contract)

Three REST paths exist **only in the `dev` profile** and are never available to the app: `GET /dev/clock`, `POST /dev/clock` and `POST /dev/jobs/run`. Outside `dev`
their beans do not exist and the paths answer like any other unknown path (the security chain denies them, `DevClockAbsentIT`). In `dev` every call needs the bearer
token of an account whose current role is `ADMIN` (401 without a valid token, 403 for another role, 200 otherwise; the chain and the controllers both check). They are
not GraphQL, have no schema, and the mobile app never calls them (they cannot be part of generated code).

- `GET /dev/clock` returns `{ "now", "realNow", "offsetSeconds" }` (ISO-8601 UTC instants and whole seconds).
- `POST /dev/clock` takes exactly one of `{ "instant": "<ISO-8601 instant>" }`, `{ "offsetSeconds": <long> }` or `{ "reset": true }` and returns the new state; any other body is
  400 `{ "error": ... }` and changes nothing. The one injected `Clock` of `dev` is `DevClock` (the system clock plus the offset), so tokens, rate-limit windows, check-in times,
  the monthly close and the challenge generation all move together.
- `POST /dev/jobs/run` runs what the two schedulers run, for the time of the clock, and returns `{ "closedMonths": [...], "challengeInstancesCreated": <int> }`:
  `MonthlyClose.closeDueMonths()` (BR-11, D-083) and `ChallengeInstanceService.ensureInstances()` (BR-9.1).

How to use it, and why the time travel of the API smoke runs on a throwaway database, is in `docs/ops/LOCAL_DEV.md` "Development clock control".
