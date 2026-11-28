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
| Stub (P2-04) | Every call by an authenticated caller answers 501 `{ "code": "NOT_IMPLEMENTED" }`; anonymous callers get 401 `{ "code": "UNAUTHENTICATED" }`. |
| Download | `GET /api/media/files/{key}`: `url` and `thumbnailUrl` of a `Photo` point to this path, where `{key}` is an unguessable random key, different for the display version and the thumbnail. Clients use the URL exactly as returned and never build or parse it. The URL may be absolute or relative to the API base URL. Whether the download additionally requires a bearer token is decided by P2-05 (ARCHITECTURE §6) and recorded in §11; the mobile client sends its token on media requests either way. Unknown key: 404 `{ "code": "NOT_FOUND" }`. |
| Security chain | Exactly `POST /api/media` and `GET /api/media/files/*` are opened; they answer their own 401. Every other path stays denied. |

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

**Profile, settings and media** (contract final since P2-04; P2-05 implements the resolvers, none is
implemented yet: every one answers `NOT_IMPLEMENTED` to an authenticated caller). Schema files:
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

Input rules (enforced by P2-05, `VALIDATION_FAILED` with `fields`): names 1 to 50 after trimming;
username as D-046; bio at most 160 characters after trimming (empty clears); social link URL
`https` only, a host, no credentials or whitespace, at most 200 characters, at most one link per
platform; feedback text 1 to 2000 after trimming, `appVersion` 1 to 32; an omitted or null
`updateProfile` field is unchanged; a media id and its `clear...` flag together are rejected; media ids
must belong to the viewer and be unattached (`MEDIA_INVALID` otherwise).

**Places and check-ins** (P3-01): `placeCategories`, `nearbyPlaces(position, query)`,
`searchPlaces(text, near)`, `place(id)`, `createCheckIn`, `updateCheckIn`, `deleteCheckIn`,
`checkIn(id)`, `userCheckIns(userId)`, `placeCheckIns(placeId)`, `visitedPlaces(userId)`
(map data: one entry per place with visit count, last visit, coordinates), `visitedRegions(userId)`
(cities and countries).

**Social** (P4-01): `follow`, `unfollow`, `removeFollower`, `cancelFollowRequest`,
`acceptFollowRequest`, `rejectFollowRequest`, `followers(userId)`, `following(userId)`,
`incomingFollowRequests`, `blockUser`, `unblockUser`, `blockedUsers`, `homeFeed`, `likeCheckIn`,
`unlikeCheckIn`, `checkInLikers`, `comments(checkInId)`, `addComment`, `deleteComment`,
`searchUsers`, `searchCities`, `exploreSections(position)`, `city(code)`, `notifications`,
`unreadNotificationCount`, `markNotificationRead`, `markAllNotificationsRead`,
`registerPushToken`, `unregisterPushToken`, `reportContent`.

**Gamification** (P5-01): fields added to `CheckInResult` (points breakdown, new badges,
completed challenges, challenge progress), `badgeCollection(userId)`, `badge(id)`,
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
  paths are open at the chain only so their controller can answer a JSON 401 body (section 8).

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
