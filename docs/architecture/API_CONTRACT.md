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
| `placeCategories` (query) *(implemented)* | authenticated | none | `[PlaceCategory!]!` (16, fixed order, localized names) | `UNAUTHENTICATED` |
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

**Social** (P4-01): `follow`, `unfollow`, `removeFollower`, `cancelFollowRequest`,
`acceptFollowRequest`, `rejectFollowRequest`, `followers(userId)`, `following(userId)`,
`incomingFollowRequests`, `blockUser`, `unblockUser`, `blockedUsers`, `homeFeed`, `likeCheckIn`,
`unlikeCheckIn`, `checkInLikers`, `comments(checkInId)`, `addComment`, `deleteComment`,
`searchUsers`, `searchCities`, `exploreSections(position)`, `city(code)`, `notifications`,
`unreadNotificationCount`, `markNotificationRead`, `markAllNotificationsRead`,
`registerPushToken`, `unregisterPushToken`, `reportContent`.

**Gamification** (P5-01): the fields of `CheckInResult` exist since P3-01 and are filled by Phase 5; adds
`badgeCollection(userId)`, `badge(id)`,
`challenges(section)`, `leaderboard(audience, period)`, `userStatistics(userId)`, `pointHistory`.

**Admin** (P6-01): `adminUsers`, `adminSuspendUser`, `adminUnsuspendUser`, `adminBadges` and
upsert, `adminChallengeTemplates` and upsert, `adminCreateChallenge`, `adminPointRules` and
update, `adminConfig` and update, `adminUpdatePlace`, `adminReports`, `adminResolveReport`,
`adminRemoveContent`, `adminMonthlyLeaderboard(month)`, `adminUsageStats`, `adminFeedback`.

## 11. Current contract notes

*(Maintained by the backend developer: deviations from the baseline, deprecations, open change requests.)*

- **Schema files** live in `backend/src/main/resources/graphql/`. `system.graphqls` (P0-04) declares
  `scalar DateTime`, `enum Language { TR EN }`, `type AppInfo` and `type Query { ping appInfo }`.
  Later files add fields with `extend type Query` / `extend type Mutation`; the first mutation file
  declares `type Mutation`.
- **`appInfo` is public** (P0-04). The baseline public list in section 3 did not name it; it is
  needed before sign-in for the minimum-version check and the language list and exposes no user data.
- **`DateTime`** output is always UTC with exactly three fractional digits and a `Z` suffix
  (`2026-01-15T10:00:00.000Z`). Input must be a string ending in `Z` (fractional seconds optional,
  offsets such as `+03:00` are rejected).
- **Errors rejected by graphql-java itself** (not by our resolvers) keep graphql-java's standard
  `message`, `locations` and `extensions.classification`, and get a section 5 code so clients can
  rely on `extensions.code` for every error:
  syntax errors, schema validation errors (unknown field, wrong argument type), invalid variable
  or literal values (for example a malformed `DateTime`), disabled introspection and aborted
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
  which keeps `Place` cheap in lists. `obtainableBadges` exists now and is an empty list until Phase 5 (P5-02 fills it,
  BR-7.8); `BadgeSummary` and `ChallengeSummary` gain fields additively later.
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
  because that decision is per author it examines at most 1000 rows per request, after which it returns what it has with
  `hasNextPage: true` and a cursor that continues after the last examined row.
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
