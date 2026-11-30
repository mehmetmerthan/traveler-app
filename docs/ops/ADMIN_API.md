# Admin API

The administration interface of Gezgin (PRD section 30, BR-20.3, BR-20.4) is part of the one GraphQL endpoint. There is no admin web
panel in this run (OVR-5); everything below is called with `curl` or any GraphQL client. The mobile app does not use any of it.

- **What it can do:** list and suspend users; create and change badges, challenge templates and one-off challenge instances; change point
  rules and every runtime setting; edit places and categories; review and resolve reports; remove a check-in, a comment or a photo;
  read flagged check-ins, the monthly archive, usage statistics, feedback and the audit log.
- **Effective at once:** a badge, a challenge, a point rule or a setting created or changed here applies to the next request or the next
  check-in of the running application. The engine reads badge and challenge definitions and the point rules from the database on every use. Settings are read through the `RuntimeSettings` snapshot, which is dropped at the write and again after the commit, so the next request reloads it; there is no release of the backend or the
  app (ADM-9). The walkthrough at the end shows it.
- **Schema:** `backend/src/main/resources/graphql/admin.graphqls`; the contract is `docs/architecture/API_CONTRACT.md` section 10 "Admin".

## 1. Getting an administrator

An administrator is an ordinary account with the role `ADMIN`. The role is read from the account on every request (D-047), so it is the
account that counts, never a claim in the token: demoting an account or suspending it takes effect with the next request.

- **Local (`dev` profile).** `bash scripts/dev-up.sh` and `bash scripts/backend-run.sh` start the backend, which creates a verified
  administrator at startup with the local-only values documented in `docs/ops/LOCAL_DEV.md`: username `gezgin.admin`, password
  `DevAdmin-Local-1`. These values exist only in `application-dev.yml`; never use them anywhere else.
- **Production.** Set all three variables before the first start, with values only the owner knows (HUMAN_TODO H-013):
  `GEZGIN_AUTH_ADMIN_EMAIL`, `GEZGIN_AUTH_ADMIN_USERNAME`, `GEZGIN_AUTH_ADMIN_PASSWORD` (12 to 128 characters with at least one letter and one digit, BR-16.4 with a longer minimum; all three or none; a weaker value stops the start).
  At startup the account is created and verified, or an existing verified account with that email is promoted (its password is never
  overwritten); an existing unverified account with that email stops the start. The password is never logged. After the first sign-in
  change the password with `changePassword`.
- **An administrator cannot be suspended** (`adminSuspendUser` answers `VALIDATION_FAILED`, `userId` / `AdminAccount`), so the
  last administrator cannot be locked out by another administrator or by themselves.

### Signing in with curl

The examples use two shell variables. `URL` is the API (the `dev` profile listens on port 58080) and `TOKEN` is an access token.

```bash
URL=http://127.0.0.1:58080/graphql

# One helper for every example below: gql '<document>' '<variables as JSON>'
gql() {
  curl -s "$URL" -H 'Content-Type: application/json' -H "Authorization: Bearer $TOKEN" \
    -d "$(printf '{"query":%s,"variables":%s}' "$(printf '%s' "$1" | node -p 'JSON.stringify(require("fs").readFileSync(0,"utf8"))')" "${2:-{\}}")"
}

# Sign in (no token needed) and keep the access token; it lives 15 minutes (BR-2 auth.accessTokenMinutes).
TOKEN=$(curl -s "$URL" -H 'Content-Type: application/json' \
  -d '{"query":"mutation($i: LoginInput!) { login(input: $i) { accessToken refreshToken } }","variables":{"i":{"login":"gezgin.admin","password":"DevAdmin-Local-1","device":{"platform":"IOS"}}}}' \
  | node -p 'JSON.parse(require("fs").readFileSync(0,"utf8")).data.login.accessToken')
```

(`node` is only used to quote the JSON; `jq` does the same.) A request without a token answers `UNAUTHENTICATED` and a token of a
non-administrator answers `FORBIDDEN`, both with HTTP 200 and before anything is read or changed. Renew an expired token with
`refreshSession`.

## 2. Conventions

- **Errors** (`errors[0].extensions.code`, API_CONTRACT section 5). No new code was added.

  | Code | When in the admin API |
  |---|---|
  | `UNAUTHENTICATED` | No, invalid or expired token; a suspended, deleted or signed-out account |
  | `FORBIDDEN` | A valid token of an account that is not an administrator (any root field named `admin...`) |
  | `VALIDATION_FAILED` | Input is wrong. `extensions.fields` is a list of `{field, rule}`; the rules used here are in the table below |
  | `NOT_FOUND` | An unknown user, badge, template, place, report, content, or a month that is not closed |
  | `INTERNAL_ERROR` | A defect; carries a `correlationId` that is also the `X-Request-Id` header |

  | Rule | Meaning |
  |---|---|
  | `NotNull`, `NotBlank`, `Size`, `Range`, `Format` | The usual: missing, empty, too long, outside its bounds, not of the required form |
  | `Cursor` | A malformed `after` |
  | `Characters` | A text contains a control character (the same check as every free-text input) |
  | `Taken` | The code or the catalog position is used |
  | `Invalid` | A badge or challenge rule that the engine's own parser rejects; `field` names the parameter, for example `rule.params.n` |
  | `NotUsed` | A parameter the rule type does not use |
  | `NotAllowed` | A value that cannot be used here (a monthly badge group, a monthly badge as a reward, a point rule without a fixed amount, `USER` as removable content) |
  | `Conflict` | Two inputs that exclude each other (`useTierReward` with `rewardPoints`) |
  | `Unknown` | An unknown configuration key or an unknown province plate code |
  | `Window` | A usage window or a one-off challenge window that is empty, backwards, over its limit or already over |
  | `AlreadyResolved` | The report is not open any more |
  | `AdminAccount` | The operation does not apply to an administrator account |

- **Paging.** Lists are connections (`edges { cursor node }`, `pageInfo { hasNextPage endCursor }`): `first` 1 to 50 (default 20),
  `after` the opaque `endCursor`. The monthly leaderboard allows `first` up to 200 (default 50). Order is newest first unless a
  list says otherwise. Plain lists (badges, templates, point rules, settings, categories, closed months) are bounded and not paged.
- **Writes** are one transaction each: the change and its audit row commit together or not at all. Reads are not audited.
- **Ids** are UUIDs as strings; a malformed id is `VALIDATION_FAILED`. **Times** are UTC `DateTime` strings ending in `Z`.
- **Control characters** (other than tab, line feed and carriage return) in any text are refused.

## 3. Operations

Every example is `gql '<document>' '<variables>'` with the helper of section 1.

### Users (ADM-1)

**`adminUsers`** lists accounts, newest first. `search` matches username, email and names with Turkish folding (`I`, `İ`, `ı`, `i` are one
letter; accents and case are ignored; `%` and `_` are literal). `suspended` and `unverified` filter when given (`true` only those,
`false` only the others).

```bash
gql 'query($s: String, $susp: Boolean) { adminUsers(search: $s, suspended: $susp, first: 20) {
  edges { cursor node { id username email firstName lastName role verified suspended suspendedAt createdAt
                        checkInsCount followersCount followingCount badgesCount totalPoints } }
  pageInfo { hasNextPage endCursor } } }' '{"s":"celik","susp":false}'
```

**`adminSuspendUser`** (BR-12.10). The account row is locked, `suspended_at` is set, every session is revoked (so push tokens go too) and
the access token stops working at once (D-047). Sign-in answers `ACCOUNT_SUSPENDED`. The user disappears through the one visibility
policy from the profile, search, feeds, likes, comments, notifications and every leaderboard. Follows, check-ins, points and badges are
**kept**, so lifting the suspension restores everything; counters on other users (followers, likes) are not recomputed. Repeating it
changes nothing. **`adminUnsuspendUser`** lifts it and revokes any session that is still live (one created during the suspension), so no session outlives a suspension; the user signs in again.

```bash
gql 'mutation($id: ID!) { adminSuspendUser(input: {userId: $id}) { id suspended suspendedAt } }' '{"id":"<user id>"}'
gql 'mutation($id: ID!) { adminUnsuspendUser(input: {userId: $id}) { id suspended } }' '{"id":"<user id>"}'
```

### Badges (ADM-2, ADM-9)

**`adminBadges`** lists every badge, active or not, in catalog order, with the number of earned rows.

```bash
gql '{ adminBadges { id code group tier ruleType rule { lat lng radiusMeters countryCode provinceCode adminArea n fromHour toHour categories rank }
  rewardPoints effectiveRewardPoints artworkKey inCollection active sortOrder nameTr nameEn descriptionTr descriptionEn earnedCount } }' '{}'
```

**`adminCreateBadge`** creates an ordinary badge. The rule is validated by the parser the engine uses, so a definition that is accepted is
one the engine reads. `group` is `LANDMARK` (rule `LANDMARK_ZONE`), `CITY` (`CITY_VISIT`) or `ACHIEVEMENT` (the count and window rules;
`MONTHLY_RANK` and the monthly group are fixed and cannot be created). Parameters per rule type:

| Rule type | `params` |
|---|---|
| `LANDMARK_ZONE` | `lat` (-90..90), `lng` (-180..180), `radiusMeters` (at least 1) |
| `CITY_VISIT` | `countryCode` and either `provinceCode` (Turkey, plate code) or `adminArea` (elsewhere) |
| `FIRST_CHECKIN`, `ALL_TR_PROVINCES` | none |
| `DISTINCT_PLACES`, `DISTINCT_CITIES`, `DISTINCT_COUNTRIES`, `PHOTO_CHECKINS` | `n` (at least 1) |
| `NIGHT_CHECKINS` | `n`, `fromHour`, `toHour` (0..23, different; the window `[fromHour, toHour)` wraps midnight when `fromHour > toHour`; hours of the app time zone) |
| `CATEGORY_DISTINCT_PLACES` | `n`, `categories` (a non-empty list of category codes) |

`code` is upper case letters, digits and `_`, 3 to 40 characters, starting with a letter, unique. `artworkKey` is lower case words joined by
`-` (D-074; the code lower-cased with `_` as `-` when omitted); the app draws an unknown key as a neutral badge of the group. `tier` is
`STANDARD` by default; `rewardPoints` overrides the default of the tier (point rule `BADGE_STANDARD` or `BADGE_SPECIAL`); `inCollection`
and `active` default to true; `sortOrder` defaults to the next position.

```bash
gql 'mutation($i: AdminCreateBadgeInput!) { adminCreateBadge(input: $i) { id code effectiveRewardPoints sortOrder } }' '{"i":{
  "code":"LM_GALATA_BRIDGE","group":"LANDMARK","tier":"STANDARD",
  "rule":{"type":"LANDMARK_ZONE","params":{"lat":41.0206,"lng":28.9738,"radiusMeters":300}},
  "rewardPoints":60,"artworkKey":"lm-galata-bridge",
  "nameTr":"Galata Köprüsü","nameEn":"Galata Bridge",
  "descriptionTr":"Galata Köprüsü yakınında check-in yap.","descriptionEn":"Check in near the Galata Bridge."}}'
```

**`adminUpdateBadge`** changes any of tier, rule (the whole rule is replaced), reward, `useTierReward: true` (clears the override),
artwork, collection membership, `active` and the four texts; omitted fields stay. The code, the group and the catalog position never change.

- Earned badges are **never revoked** (BR-7.5, BR-6.5): a changed rule or a deactivation applies from the next evaluation, and a
  deactivated badge is not evaluated and not offered.
- **Counters (decision of P6-01).** `user_stats.badge_count`, shown as `earnedCount` next to `totalCount`, counts the holders' ordinary
  badges of the **active collection**. Taking a badge out of that set (`active: false` or `inCollection: false`) lowers the counter of
  every holder by one in the same transaction; putting it back raises it again. The earned rows are untouched, so a reactivated badge is
  still held, `earnedCount` never exceeds what the collection shows, and `totalCount` follows the active badges as before.
- **A landmark zone has one source.** `Place.grantsBadge`, the explore lists and the badge engine all read the `LANDMARK_ZONE` parameters
  of the active badges (D-080); editing the zone of a badge moves all of them in one transaction, and a deactivated landmark badge stops
  making places grant a badge.

```bash
gql 'mutation($i: AdminUpdateBadgeInput!) { adminUpdateBadge(input: $i) { id active rewardPoints effectiveRewardPoints rule { n } } }' '{"i":{
  "id":"<badge id>","rule":{"type":"DISTINCT_PLACES","params":{"n":15}},"useTierReward":true}}'
gql 'mutation($i: AdminUpdateBadgeInput!) { adminUpdateBadge(input: $i) { id active } }' '{"i":{"id":"<badge id>","active":false}}'
```

### Challenges (ADM-3, ADM-9)

**`adminChallengeTemplates`** lists the templates, **`adminChallenges`** the instances, latest start first (`templateId` narrows it; an
instance shows how many users have progress and how many completed it).

```bash
gql '{ adminChallengeTemplates { id code ruleType target fromHour toHour categories rewardPoints rewardBadgeId recurrence active nameTr nameEn } }' '{}'
gql 'query($t: ID) { adminChallenges(templateId: $t, first: 20) { edges { node { id templateCode periodKey titleEn target rewardPoints
  startsAt endsAt participants completions } } pageInfo { hasNextPage endCursor } } }' '{"t":"<template id>"}'
```

**`adminCreateChallengeTemplate`** validates the rule with the parser of the engine for every BR-9.3 type: `CHECKINS_IN_HOURS` needs
`fromHour` and `toHour` (0..23, different); `CATEGORY_DISTINCT_PLACES` needs `categories`; the other six types
(`PHOTO_CHECKINS`, `CONSECUTIVE_DAYS`, `BADGES_EARNED`, `WEEKEND_CHECKINS`, `NEW_CITIES`, `TOTAL_CHECKINS`) take only `target`. `target` is 1 to
10000, `rewardPoints` 0 to 100000, `rewardBadgeId` an active ordinary badge (granted on completion, BR-9.4), `recurrence` `MONTHLY` (the
default: an instance for every calendar month of the app time zone) or `NONE` (only one-off instances). An **active monthly template gets
its instance for the current month at once**, through the same idempotent generation the hourly job and the first check-in of a month use.

```bash
gql 'mutation($i: AdminCreateChallengeTemplateInput!) { adminCreateChallengeTemplate(input: $i) { id code recurrence active } }' '{"i":{
  "code":"MORNING_TRAVELER","rule":{"type":"CHECKINS_IN_HOURS","target":3,"fromHour":5,"toHour":9},
  "rewardPoints":80,"nameTr":"Sabah Gezgini","nameEn":"Morning Traveler"}}'
```

**`adminUpdateChallengeTemplate`** changes the rule (replaced whole), reward, reward badge (`clearRewardBadge: true` removes it),
recurrence, `active` and the names. Instances that exist keep the snapshot of the rule and the reward they were created with (BR-9.1),
so an edit never changes a running or finished challenge.

```bash
gql 'mutation($i: AdminUpdateChallengeTemplateInput!) { adminUpdateChallengeTemplate(input: $i) { id target rewardPoints active } }' '{"i":{
  "id":"<template id>","rule":{"type":"CHECKINS_IN_HOURS","target":4,"fromHour":5,"toHour":9},"rewardPoints":100}}'
```

**`adminCreateChallenge`** creates a **one-off instance** of a template (D-082): no period key, an explicit window `[startsAt, endsAt)`
(`endsAt` after `startsAt` and after now, at most 366 days), the title defaults to the template's names, and the rule and the reward are
snapshotted from the template. Any template can be the source; a `NONE` template exists for this. The engine advances it like any other
instance for check-ins created inside the window.

```bash
gql 'mutation($i: AdminCreateChallengeInput!) { adminCreateChallenge(input: $i) { id periodKey titleEn startsAt endsAt target rewardPoints } }' '{"i":{
  "templateId":"<template id>","startsAt":"2026-12-20T00:00:00Z","endsAt":"2027-01-03T00:00:00Z","titleEn":"Winter break sprint"}}'
```

### Point rules (ADM-4)

**`adminPointRules`** lists the seven rules with a fixed amount; **`adminUpdatePointRule`** sets one (0 to 100000;
`CHALLENGE_COMPLETED` and `REVERSAL` have no fixed amount). `PointRules` reads the table on every use, so the next award uses the new
amount. It is **never retroactive**: the ledger keeps the amounts it was written with (BR-4.2). A badge with a reward override does not
follow its tier rule.

```bash
gql '{ adminPointRules { code amount } }' '{}'
gql 'mutation($c: PointReason!, $a: Int!) { adminUpdatePointRule(input: {code: $c, amount: $a}) { code amount } }' '{"c":"CHECKIN_BASE","a":12}'
```

### Configuration (BR-2)

**`adminConfig`** lists every registered key with its type (`INTEGER`), default, current value (the override, else the default),
whether it is overridden, and the bounds the API accepts. **`adminUpdateConfig`** sets a whole number inside the bounds, or clears the
override when `value` is null. An unknown key is `key` / `Unknown`, a value that is not a whole number `value` / `Format`, one outside the
bounds `value` / `Range`; nothing is stored. The change is effective on the next request, with no restart (D-036): the in-memory snapshot
is dropped after the commit.

The keys and their bounds include `explore.previewSize` (1 to 10), `report.maxPerHour` (0 to 1000), `follow.maxPerHour` (0 to 1000) and `leaderboard.pageSize` (1 to 50);
`adminConfig` is the complete, current list.

```bash
gql '{ adminConfig { key type defaultValue value overridden minimum maximum } }' '{}'
gql 'mutation($k: String!, $v: String) { adminUpdateConfig(input: {key: $k, value: $v}) { key value overridden } }' '{"k":"report.maxPerHour","v":"5"}'
gql 'mutation($k: String!, $v: String) { adminUpdateConfig(input: {key: $k, value: $v}) { key value overridden } }' '{"k":"report.maxPerHour","v":null}'
```

### Places and categories (ADM-5)

**`adminPlaces`** lists places, newest first (`search` matches the folded name and address text; `active` filters). **`adminUpdatePlace`**
changes the name, category, coordinates, address, locality, area (outside Turkey), province plate code (an empty text clears an optional
field) and `active`.

- **Only the edited fields are frozen on a provider place** (D-057). Each field the administrator changes (name, category, latitude, longitude, address, locality, area, province) is remembered, `adminEdited` becomes true, and a later provider read of that place leaves exactly those fields alone; every other field follows the provider and `lastSyncedAt` moves, so no provider content is served past the refresh window except what the administrator owns. The API never un-edits a field. Editing only `active` sets nothing and a provider refresh never touches it.
- **`active: false`** takes the place out of nearby search, text search, explore and the city lists, and no new check-in can be created at it
  (`PLACE_NOT_FOUND`). Existing check-ins, visits and `place(id)` are unchanged, so history keeps naming it.

```bash
gql 'query($s: String) { adminPlaces(search: $s, first: 20) { edges { node { id name category provider adminEdited active latitude longitude } } pageInfo { hasNextPage endCursor } } }' '{"s":"galata"}'
gql 'mutation($i: AdminUpdatePlaceInput!) { adminUpdatePlace(input: $i) { id name latitude longitude adminEdited active } }' '{"i":{
  "id":"<place id>","name":"Galata Tower","latitude":41.0256,"longitude":28.9744,"category":"HISTORIC_SITE"}}'
```

**`adminPlaceCategories`** and **`adminUpdatePlaceCategory`** (decision of P6-01): the sixteen codes are a **closed set** because the
category is an enum of the contract and of badge and challenge rules; **no category can be created or deleted**. The names (both
languages, up to 80 characters), the icon key (lower case words joined by `-`, up to 40 characters; the app falls back to a neutral icon for
a key it does not know) and `active` can change. An inactive category is left out of `placeCategories` (the pickers) and stays on its
places and in badge conditions. The check-in radius of a category is not edited here: it follows the two BR-2 settings through the category's radius class (`checkin.wideAreaRadiusMeters` for the seven wide-area categories, `checkin.defaultRadiusMeters` for the rest; change them with `adminUpdateConfig`), and `checkInRadiusMeters` shows the current value. A single place can still be given its own radius (the place override, seeded for the landmarks) and then ignores both settings.

```bash
gql '{ adminPlaceCategories { code nameTr nameEn iconKey active checkInRadiusMeters sortOrder placeCount } }' '{}'
gql 'mutation($i: AdminUpdatePlaceCategoryInput!) { adminUpdatePlaceCategory(input: $i) { code nameEn iconKey active } }' '{"i":{"code":"CAFE","nameEn":"Coffee House","iconKey":"coffee-cup"}}'
```

### Reports and moderation (ADM-6)

**`adminReports`** lists reports of a state (`OPEN` when `status` is omitted), newest first, optionally of one target type; every row has the
reporter, the owner of the content (`subjectUser...`), the reason, the reporter's note and a **target summary** (does it exist, is it
deleted, and the username, the place with a caption excerpt, or a comment excerpt). It is read through `ix_report_status_created`.

```bash
gql 'query($st: ReportStatus, $ty: ReportTargetType) { adminReports(status: $st, targetType: $ty, first: 20) { edges { cursor node {
  id reporterUsername subjectUsername targetType targetId reason note status createdAt target { exists deleted description } } }
  pageInfo { hasNextPage endCursor } } }' '{"st":"OPEN","ty":"CHECKIN"}'
```

**`adminResolveReport`** resolves an open report as `ACTIONED` or `DISMISSED` with an optional note (at most 500 characters, stored on the
report and not in the audit log). `status`, `resolved_by` and `resolved_at` are set in one statement. `resolveSameTarget: true` resolves
every open report on the same target the same way. A report that is not open is `reportId` / `AlreadyResolved`.

```bash
gql 'mutation($i: AdminResolveReportInput!) { adminResolveReport(input: $i) { id status resolvedBy resolvedAt resolutionNote } }' '{"i":{
  "reportId":"<report id>","status":"ACTIONED","note":"Removed the photo.","resolveSameTarget":true}}'
```

**`adminRemoveContent`** removes a `CHECKIN`, a `COMMENT` or a `PHOTO` (`Photo.id`, the media id) with a `reason` (a report reason, recorded in
the audit log). It runs the owner's own deletion, not a second implementation: for a check-in the visit and every counter are corrected,
the points are reversed, challenge progress is recounted, earned badges and completed challenges stay (BR-6), the photo rows go now and the
files after the commit; for a comment `comment_count` is corrected (BR-14.5); for a photo the row and the file go and the other photos keep
their order (the creation-time `photo_count` is unchanged, BR-4.8). It is idempotent (`removed: false` when the content was already
gone) and an unknown target is `NOT_FOUND`. With `resolveOpenReports: true` the open reports on the target are resolved as `ACTIONED` in
the same transaction (`resolvedReports` says how many).

```bash
gql 'mutation($i: AdminRemoveContentInput!) { adminRemoveContent(input: $i) { removed resolvedReports } }' '{"i":{
  "targetType":"CHECKIN","targetId":"<check-in id>","reason":"INAPPROPRIATE","resolveOpenReports":true}}'
```

**`adminFlaggedCheckIns`** lists the check-ins the pipeline flagged (`IMPLAUSIBLE_TRAVEL` or `MOCKED_LOCATION`, BR-3.9 and BR-3.10) that still
exist, newest first, through `ix_checkin_flagged_page`. A flagged check-in earns no landmark or city badge (D-080); use `adminRemoveContent`
to remove one.

```bash
gql '{ adminFlaggedCheckIns(first: 20) { edges { node { id userId username placeName flag scoringEligible createdAt } } pageInfo { hasNextPage endCursor } } }' '{}'
```

**`adminFeedback`** lists the feedback messages of Settings (BR-20.5), newest first.

```bash
gql '{ adminFeedback(first: 20) { edges { node { id userId username body appVersion createdAt } } pageInfo { hasNextPage endCursor } } }' '{}'
```

### The monthly archive (ADM-7)

**`adminClosedMonths`** lists the finalized months, newest first. **`adminMonthlyLeaderboard`** returns the frozen ranking of one closed month
exactly as the close wrote it: dense ranks over every ranked user (no viewer, no blocking), `first` up to 200, the cursor is the rank. After
an account deletion the row stays with the user fields null (BR-16.11). A month that is open or unknown is `NOT_FOUND`, a malformed one
`month` / `Format`.

```bash
gql '{ adminClosedMonths { month finalizedAt rankedUsers } }' '{}'
gql 'query($m: String!) { adminMonthlyLeaderboard(month: $m, first: 50) { month { month rankedUsers } edges { cursor node { rank userId username points lastChangedAt } }
  pageInfo { hasNextPage endCursor } } }' '{"m":"2026-11"}'
```

### Usage statistics (ADM-8)

**`adminUsageStats(from, to)`** computes figures on demand for the window `[from, to)` (the last 30 days up to now when omitted; at most 366
days; `to` / `Window` when it is empty or backwards): users (total, verified, suspended, created in the window), check-ins (existing in all
and created in the window) and **active users**. *Active* means an account that **started or refreshed a session** in the window (every
sign-in and every refresh inserts a `user_session` row, so it is "opened the app signed in") **or created a check-in that still exists**
in it, counted once. Every statement is a range scan over an index (`ix_user_account_created`, `ix_user_session_created`,
`ix_checkin_created`); `AdminStatsIT` checks the plans with `EXPLAIN`.

```bash
gql 'query($f: DateTime, $t: DateTime) { adminUsageStats(from: $f, to: $t) { from to users { total verified suspended newInPeriod }
  checkIns { total inPeriod } activeUsers } }' '{"f":"2026-11-01T00:00:00Z","t":"2026-12-01T00:00:00Z"}'
```

### The audit log (BR-20.4)

See section 4.

```bash
gql 'query($ty: String, $a: String, $adm: ID) { adminAuditLog(entityType: $ty, action: $a, adminId: $adm, first: 20) {
  edges { cursor node { id adminId adminUsername action entityType entityId entityKey before after createdAt } }
  pageInfo { hasNextPage endCursor } } }' '{"ty":"BADGE"}'
```

## 4. Reading the audit log

Every admin write appends one row in the transaction of the write; a write whose row cannot be written is rolled back. Reads are not
audited.

| Action | Entity type | Operation |
|---|---|---|
| `USER_SUSPEND`, `USER_UNSUSPEND` | `USER` | `adminSuspendUser`, `adminUnsuspendUser` |
| `BADGE_CREATE`, `BADGE_UPDATE` | `BADGE` | `adminCreateBadge`, `adminUpdateBadge` |
| `CHALLENGE_TEMPLATE_CREATE`, `CHALLENGE_TEMPLATE_UPDATE` | `CHALLENGE_TEMPLATE` | `adminCreateChallengeTemplate`, `adminUpdateChallengeTemplate` |
| `CHALLENGE_CREATE` | `CHALLENGE` | `adminCreateChallenge` |
| `POINT_RULE_UPDATE` | `POINT_RULE` (`entityKey` the rule code) | `adminUpdatePointRule` |
| `CONFIG_UPDATE` | `CONFIG` (`entityKey` the setting key) | `adminUpdateConfig` |
| `PLACE_UPDATE` | `PLACE` | `adminUpdatePlace` |
| `CATEGORY_UPDATE` | `PLACE_CATEGORY` (`entityKey` the category code) | `adminUpdatePlaceCategory` |
| `REPORT_RESOLVE` | `REPORT` | `adminResolveReport` |
| `CONTENT_REMOVE` | `CHECKIN`, `COMMENT` or `PHOTO` | `adminRemoveContent` |

A row has the administrator (`adminId`, and `adminUsername` for reading), the action, the entity (`entityId`, or `entityKey` for a setting, a
point rule or a category), `before` and `after` as JSON text, and `createdAt`. **`before` and `after` hold the changed fields only** (a
creation has no `before` and the whole definition in `after`), never names or emails of people; the report note and the removal
detail are not copied into the log (only `hasNote`, the reason and the counts). The newest row first; filter by `entityType`, `action`
and `adminId`, and page with `after`.

```json
{ "action": "BADGE_UPDATE", "entityType": "BADGE", "before": "{\"active\": true}", "after": "{\"active\": false}" }
```

- **Append-only.** The code has an insert and a read, and a database trigger refuses every `DELETE` and every `UPDATE` of a row except the one
  an account deletion needs: clearing `admin_id` and, for a `USER` row, `entity_id`. Rows are kept after a deletion with those references
  cleared (DATA_MODEL section 9).
- **From the database** (maintenance only): `SELECT created_at, action, entity_type, entity_id, entity_key, before_json, after_json FROM
  admin_audit_log ORDER BY created_at DESC;`

## 5. Walkthrough: a badge and a challenge without a release (ADM-9)

Everything here runs against the running backend; nothing is restarted and no cache is cleared. `USER_TOKEN` is the access token of an
ordinary user who is at the place (the app sends the position; `curl` can too).

```bash
# 1. As the administrator, create a badge for the first check-in near the Galata Bridge, and a one-check-in challenge.
gql 'mutation($i: AdminCreateBadgeInput!) { adminCreateBadge(input: $i) { id code } }' '{"i":{
  "code":"LM_GALATA_BRIDGE","group":"LANDMARK","rule":{"type":"LANDMARK_ZONE","params":{"lat":41.0206,"lng":28.9738,"radiusMeters":300}},
  "rewardPoints":60,"nameTr":"Galata Köprüsü","nameEn":"Galata Bridge","descriptionTr":"Galata Köprüsü yakınında check-in yap.",
  "descriptionEn":"Check in near the Galata Bridge."}}'
gql 'mutation($i: AdminCreateChallengeTemplateInput!) { adminCreateChallengeTemplate(input: $i) { id } }' '{"i":{
  "code":"FIRST_THIS_MONTH","rule":{"type":"TOTAL_CHECKINS","target":1},"rewardPoints":25,"nameTr":"Ayın İlk Adımı","nameEn":"First Step of the Month"}}'

# 2. As the user, check in at a place inside the zone.
TOKEN=$USER_TOKEN gql 'mutation($i: CreateCheckInInput!) { createCheckIn(input: $i) {
  newBadges { code name rewardPoints } completedChallenges { title rewardPoints } challengeProgress { title current target } points { total } } }' '{"i":{
  "clientRequestId":"5f6c7a4e-6d52-4a30-9c4f-0c8e3b9a1d11","placeId":"<place id near the bridge>",
  "position":{"latitude":41.0206,"longitude":28.9738,"accuracyMeters":10,"isMocked":false},"mediaIds":[]}}'
# newBadges contains LM_GALATA_BRIDGE (60 points), completedChallenges contains "First Step of the Month" (25 points).

# 3. Read what happened.
gql '{ adminBadges { code earnedCount } }' '{}'
gql 'query { adminAuditLog(first: 5) { edges { node { action entityType before after createdAt } } } }' '{}'
```

The new badge and the new challenge appear in the user's collection and challenge list on the next load of the app; there is no app release
(ADM-9) and the backend needed none. `AdminBadgesIT` and `AdminChallengesIT` run exactly this in one application instance.
