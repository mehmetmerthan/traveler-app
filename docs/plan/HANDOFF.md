# Handoff

> **Status: LIVING — written by the Coordinator in task P6-07 (2026-11-30).** For the owner: what was built, how to
> run it, what you must provide, what to check on a device, and what is still open.

---

## 1. Summary

Gezgin is built: a Spring Boot backend with PostgreSQL and an Expo React Native app, Turkish first and English second.

**What it does**
- Accounts with email verification by code.
- Profiles with privacy.
- Location-verified check-ins at nearby places, with photos.
- A personal visit map.
- Follows, follow requests and blocking.
- A home feed with likes and comments, and notifications with push.
- Explore and search.
- Points, 50 collectible badges and hometown badges, monthly challenges, leaderboards with a monthly close and winner badges, and travel statistics.
- An admin API with an audit log.
- A production image and operations guides.

**What was checked**
- Every roadmap task passed its gate. The reviewed tasks had no open BLOCKER or MAJOR finding at the end.
- A whole-backend security and privacy audit, with its fixes re-reviewed.
- An 87-step API journey that runs every mobile GraphQL document against the backend.

**What was not checked:** nothing was run on a phone, and no real Google, Expo, SMTP or cloud service was called. Sections 3 to 5 say what you must provide and check.

**Final state (2026-11-30).**
- Gate: `bash scripts/verify-all.sh` → `VERIFY-ALL: PASS`, with 1709 backend tests and 1698 mobile tests (120 suites).
- Journey: `bash scripts/api-smoke.sh` → `API-SMOKE: PASS`, 87 steps, with all 77 mobile documents executed.
- Commit: this handoff is part of the final commit, `[P6-07] Complete the final review and the handoff`; `git log -1` shows its id. The commit before it is 89b4e39.
- `bash scripts/status.sh` at that commit prints:

```
STATE: DONE 58/58 | SKIPPED 0 | BLOCKED 0 | IN_PROGRESS 0 | IN_REVIEW 0 | TODO 0
REMAINING: 0
IN_FLIGHT: none
BLOCKED_IDS: none
NEXT_TODO: none
```

## 2. How to run it

You need Docker Desktop, a JDK and Node.js 24 (exact versions: `docs/ops/LOCAL_DEV.md`). Use Git Bash on Windows. From the repository root:

```bash
bash scripts/dev-up.sh          # PostgreSQL on 127.0.0.1:55432 and the Mailpit mail catcher (http://127.0.0.1:58025)
bash scripts/backend-run.sh     # the backend, dev profile: http://127.0.0.1:58080/graphql (GraphiQL at /graphiql)
```

- **Local administrator:** `gezgin.admin` / `DevAdmin-Local-1`. These values are published and local-only.
- **Verification codes:** they arrive in Mailpit.
- **Admin API:** `docs/ops/ADMIN_API.md`.
- **Development clock:** `docs/ops/LOCAL_DEV.md`.

Check everything at any time:

```bash
bash scripts/verify-all.sh      # every backend and mobile test, last line VERIFY-ALL: PASS
bash scripts/api-smoke.sh       # the 87-step API journey, last line API-SMOKE: PASS (add --reset for a fresh database)
bash scripts/status.sh          # the roadmap summary
bash scripts/dev-down.sh        # stop the local services (add --reset to delete the database)
```

- **The app on a phone or emulator** is a development build, not Expo Go:
  - Android: `docs/ops/MOBILE_RUN.md` section 3;
  - iOS on a Mac: section 4;
  - an EAS cloud build: section 5.
- **Production:** `docs/ops/DEPLOYMENT.md`. It covers the image, every environment variable, and how to switch on and verify each real service. Section 10 is a first-deployment checklist.

## 3. What the owner must provide

Every open item of `docs/plan/HUMAN_TODO.md`, which has the details:

| Item | What | Why | Where it goes |
|---|---|---|---|
| H-001 | Google Places API key (server) | Real nearby and text place search | `GEZGIN_PLACES_PROVIDER=google`, `GEZGIN_PLACES_GOOGLE_API_KEY`. DEPLOYMENT §2.5 and §7.1 |
| H-002 | Google Maps SDK keys for Android and iOS | Map tiles in the app | `GOOGLE_MAPS_ANDROID_API_KEY`, `GOOGLE_MAPS_IOS_API_KEY` in `mobile/.env` or the build environment. MOBILE_RUN §7 |
| H-003 | Expo account and project | Cloud builds and the Expo push service | `EAS_PROJECT_ID`; on the backend `GEZGIN_PUSH_SENDER=expo`. MOBILE_RUN §5 and §7; DEPLOYMENT §2.6 and §7.3 |
| H-004 | Firebase project | Push on Android | `GOOGLE_SERVICES_JSON`; FCM credentials through `eas credentials`. MOBILE_RUN §7 |
| H-005 | Apple Developer account | iPhone builds, iOS push, App Store | APNs through `eas credentials`; builds on a Mac or with EAS. MOBILE_RUN §4, §5 and §7 |
| H-006 | SMTP provider | Real verification and reset emails | `SPRING_MAIL_HOST`, `GEZGIN_MAIL_FROM` and the other `SPRING_MAIL_*` values. DEPLOYMENT §2.2 and §7.2 |
| H-007 | Cloud bucket for photos | Media storage in production | `GEZGIN_MEDIA_STORAGE_TYPE=gcs`, `GEZGIN_MEDIA_STORAGE_GCS_BUCKET`, `GEZGIN_MEDIA_STORAGE_GCS_CREDENTIALS_JSON`. DEPLOYMENT §2.7 and §7.4 |
| H-008 | Device QA | Nothing was run on a device | The checklist in section 4; how to run the app for it: MOBILE_RUN §10 |
| H-009 | Legal texts | Privacy policy and terms in Turkish and English | `backend/src/main/resources/static-pages/*.txt`, then rebuild the image (DEPLOYMENT §10) |
| H-010 | Confirm the app identity | Identifiers cannot change after a store release | `mobile/app.config.ts`, `mobile/locales/*.json`. MOBILE_RUN §9 |
| H-011 | Optional: custom badge artwork | Illustrated badges instead of the generated ones | `mobile/src/ui/components/badge-art/`. DESIGN_SYSTEM §11 |
| H-012 | Optional: a git remote | Off-machine backup | git configuration |
| H-013 | Production secrets and the administrator | Deployment | `GEZGIN_TOKEN_SECRET`, `SPRING_DATASOURCE_*`, `GEZGIN_AUTH_ADMIN_*`. DEPLOYMENT §2.1, §2.3 and §8 |
| H-014 | Confirm the Google Places storage reading | The provider's terms (BR-18.3) | `docs/ops/PLACES.md`; the `places.cacheRefreshDays` setting (at most 30) |
| H-015 | Optional: place photos | A photo on the place screen (PLC-1); today the category tile stands in | Licensed landmark pictures, or a decision to enable Google place photos with attribution (D-092) |

## 4. Device QA checklist

Nothing in this project was run on a phone or emulator.

1. Install a development build (`docs/ops/MOBILE_RUN.md` sections 3 to 5) and start the backend (section 2 above).
2. Sign in with a test account. Verification codes arrive in Mailpit at http://127.0.0.1:58025.
3. Work through the flows below. Each flow names the detailed blocks underneath that hold its checks; every line there is one check: where to go, what to do, and what you should see.
4. Note what should change and report it (H-008). The development clock control (`docs/ops/LOCAL_DEV.md`) helps with month-based features such as the monthly close.

| Flow | Detailed checks (blocks below) |
|---|---|
| Install, first launch, intro, registration, email code, sign in | P0-05, P1-04, P2-03, P6-06 |
| Permissions: location, camera, photos, notifications, allow and deny | P1-04, P3-04, P4-09, P6-06 |
| Check-in: nearby list, search, compose with photos, result and celebration | P3-04, P5-08, P6-03 |
| Feed, likes, comments, photo viewer and zoom | P3-06, P4-06, P6-03, P6-07 |
| Profiles, follow, private accounts, blocking, reporting | P2-06, P4-07, P4-10 |
| Explore, search, place detail, city page | P3-05, P4-08 |
| Personal map: markers, clustering, marker details | P3-08 |
| Badges, hometown, challenges, leaderboard, statistics | P5-07, P5-09, P5-10, P5-11, P6-07 |
| Notifications and push | P4-09, P5-10, P6-03 |
| Settings, language switch, sign out, delete account | P2-06, P6-03 |
| Look and feel: theme, components, navigation, icon, splash | P1-01, P1-02, P1-03, P6-06 |
| Small and large screens, largest font size, screen readers, reduce motion | P1-02, P6-03, and the accessibility lines of each block |

### Detailed checks by task

These are the checks each mobile task reported, in build order.

**P0-05 — Mobile skeleton**
- [ ] Install a development build: the app launches to the "Gezgin" status screen with no red screen.
- [ ] With the backend running, the status screen shows "Server replied: pong" and the server version (on a phone, set `EXPO_PUBLIC_API_URL` to the computer's LAN address, not 127.0.0.1).
- [ ] Android: plain `http://` to the development backend works in the development build (release builds will need HTTPS).
- [ ] Stop the backend: the error state and "Try again" appear; start it again: retry recovers.
- [ ] Device language Turkish, English and a third language (for example German): Turkish unless the device is English.
- [ ] App icon, the name "Gezgin" and the splash screen look right on both platforms (generated from the design system in P6-06; the detailed checks are in the P6-06 block below).

**P1-01 — Design direction and theme tokens** (direction "Çini", DESIGN_SYSTEM §3–§8)
- [ ] Fonts render on both platforms: Bricolage Grotesque for titles and numbers, Figtree for body text; no flash of the system font (the splash screen holds until fonts are ready, at most 4 s).
- [ ] Turkish glyphs (ç ğ ı İ ö ş ü, capital İ and dotless ı) render correctly and are not clipped in the large display styles.
- [ ] Numbers that change (points, ranks) do not jitter: tabular figures work on Android and iOS.
- [ ] Contrast in direct sunlight and at low brightness, especially the tertiary text color `#58707A`, disabled text, locked icons, and whether white cards stand out from the pale canvas `#F2F6F6`.
- [ ] Shadows (`low`, `mid`, `high`) on Android 9+ and iOS; on Android 7–8 there are no shadows: cards, tab bar and the check-in button must still be distinguishable by tone, borders and the check-in button's ring.
- [ ] The check-in button's 3 pt `surface` ring looks right against the tab bar and content, with and without its shadow.
- [ ] Text over photos sits on a 72 % dark scrim: legible over bright photos, and not too heavy over covers.
- [ ] Phone in dark mode: the app stays light (`userInterfaceStyle: light`); keyboard, alerts and status bar (dark text) look consistent.
- [ ] Font scaling at 130–200 %: screens stay usable (text scaling is capped at 1.6×).
- [ ] The pomegranate-and-blue pairing feels professional and distinctive; gold, silver and bronze rank colors are distinguishable.
- [ ] All 16 category icons are legible at 24 pt; `star-circle-outline` for monuments and `pillar` for ancient cities are acceptable.
- [ ] Splash and adaptive-icon background `#F2F6F6` match the first screen (no color jump).
- [ ] Slow device cold start: the splash hands over at the font timeout without a visible font swap.
- [ ] The system status screen: layout, the 44 pt retry button and the overall look.

**P1-02 — Core component library** (open `/dev/gallery` in a development build through the "Component gallery (dev)" button)
- [ ] Scroll through every gallery section: overall look, balance of Çini blue and pomegranate, Bricolage Grotesque against Figtree, Turkish glyphs, spacing rhythm.
- [ ] Keyboard: TextField and TextArea near the bottom of the gallery stay above the keyboard on iOS and Android; safe-area padding top and bottom; pull-to-refresh colors on both platforms.
- [ ] Press feedback on Button, Chip, Card, ListItem and Touchable; small controls (Chip, IconButton, SegmentedControl) are easy to hit.
- [ ] Dialog: fade, tap outside to cancel, Android back, destructive styling, button wrapping at large font scale.
- [ ] BottomSheet and ActionSheet: slide and scrim, grab handle, keyboard with the field inside the sheet (Android: does the sheet resize inside the Modal?), long-content scroll limit, bottom inset on notched phones, Android back and the VoiceOver escape gesture.
- [ ] Toast: placement under the status bar or notch, readable text, auto-dismiss after about 4 s, action button, VoiceOver and TalkBack announcement; a toast shown while a sheet is open may appear under it.
- [ ] Skeleton pulse is smooth and subtle; static when the system reduce-motion setting is on (also BottomSheet fade-only and no image fade).
- [ ] Largest accessibility font size: Button labels wrap; Tabs, Chips, ListItem, CounterBadge, RankMedal (number capped at 1.2×) and Avatar initials (capped on small sizes) stay usable.
- [ ] Switch: platform control inside a 44 pt box; thumb and track colors on both platforms.
- [ ] Android 7–8 (no shadows): Card and Toast still read clearly by tone alone.
- [ ] Avatar and CoverImage with real photos once screens use them: loading, failed state and the title scrim.
- [ ] Sunlight legibility of helper text, placeholders and the soft Tag colors.

**P1-03 — Navigation shell and route map**
- [ ] Tab bar: the check-in disc rises above the bar with its `surface` ring; the whole disc is tappable on Android (including the raised part); labels are not clipped at the largest font size; the bar clears the home indicator and gesture bar.
- [ ] All MaterialCommunityIcons glyphs used for tabs, settings rows and the intro render (names are type-checked, rendering is unseen).
- [ ] Modals (`new-check-in`, `report`, `block`, `leaderboard-filters`): iOS presents them as sheets that close with a swipe down; Android shows them full screen and the back button closes them; the flow's close button dismisses the whole flow from every step.
- [ ] Android back: from a tab, to the previous tab or out of the app sensibly; from a pushed screen, back to where it came from; on Intro, exits the app.
- [ ] Cold start shows no flash of the wrong area (the splash holds until the session is known); signing in and out switches areas cleanly with no back-stack leak.
- [ ] Deep links `gezgin://place/abc`, `gezgin://settings/privacy`, `gezgin://reset-password?token=x` open the right screens when signed in; signed out they land on Intro.
- [ ] Native header: display-font title, `primary` back chevron on the canvas background; acceptable back label on Android.
- [ ] Home header: wordmark and bell layout (and later the unread badge position over the bell).
- [ ] Profile: the Overview/Check-ins tabs and the entry cards; the user-menu ActionSheet sits correctly over the native header.
- [ ] Explore: the search field's submit key opens the search results.

**P1-04 — Application infrastructure**
- [ ] Permissions: location, camera and notification system dialogs appear only after the in-app explanation; denied then blocked changes the prompt from "Try again" to "Open settings", which opens the app's settings page; returning after granting unlocks the screen without a tap; Android 13+ notification dialog; native permission texts (English until P6-06).
- [ ] Gallery picker respects the photo limit on iOS and Android (older Android may ignore it; the app truncates); HEIC photos from iOS become correctly oriented JPEGs; image quality at 1600 px / quality 0.8 looks acceptable and files are roughly 300–700 KB.
- [ ] Tokens persist across app restarts and are cleared on sign-out (secure store; real token length on older iOS).
- [ ] Airplane mode shows and hides the offline banner promptly on both platforms; no double status-bar gap and native headers sit correctly while the banner is up (main layout risk); queries refetch on reconnect.
- [ ] A toast is visible above an open Dialog, BottomSheet, ActionSheet and the celebration, and does not block taps on them.
- [ ] Celebration: confetti is smooth on a low-end Android phone, fades out by about 1.6 s, the dismiss button becomes tappable at about 1.8 s, the haptic fires at the emblem; with reduce motion (iOS) or animations off (Android) there is no confetti and content appears at once; queued celebrations play back to back; Android back dismisses.
- [ ] Error boundary: a forced render error shows the calm error screen (no technical text in a release build) and "Try again" recovers.
- [ ] Turkish dates, month names and `HH:mm` times render correctly through Hermes on both platforms.

**P2-03 — Authentication flows** (needs the backend from P2-02; codes arrive in Mailpit at http://127.0.0.1:58025 in development)
- [ ] End to end: register → read the code from the mail → verify (signed in) → sign out → sign in with email and with username; the real `VALIDATION_FAILED` field errors and a `RATE_LIMITED` countdown from the server.
- [ ] Keyboard on Register (six fields), Sign in and Reset: the focused field stays visible, tapping elsewhere dismisses, "next" and "go" keys behave.
- [ ] Password managers: saved credentials offered on Sign in; strong-password suggestion on Register and Reset.
- [ ] One-time-code autofill fills the code field on iOS and Android; pasting "123 456" becomes 123456; the number pad shows.
- [ ] Native back header on the signed-out screens (empty title, chevron, large heading); Android back from Verify email.
- [ ] Intro on small phones and at large font sizes: the three feature rows and both buttons stay reachable with 44 pt targets.
- [ ] Verify email countdown ticks once a second, is announced correctly by VoiceOver and TalkBack, re-enables at zero, and keeps the right remaining time after backgrounding the app.
- [ ] Cold start: a valid session goes straight to Home without an auth flash; in airplane mode the "Can't reach Gezgin" screen appears and "Try again" works once online; an expired access token with a valid refresh token restores silently.
- [ ] Sign out from Settings returns to Intro and stays signed out after relaunch; signing in as another account shows none of the previous account's cached data.
- [ ] A signed-in deep link opened while signed out lands on Intro.
- [ ] Turkish and English wording of every signed-out screen, including the plural wait messages.

**P2-06 — Own profile, edit profile and settings** (needs the backend from P2-05)
- [ ] Avatar and cover end to end: pick from the library, capture with the camera (and the denied and blocked permission states), upload, preview from the returned URL with the token, remove with the clear actions; media URLs load with the Authorization header on both platforms.
- [ ] Profile header: avatar overlapping the cover, the 2 × 2 stat grid, long names and bio, hometown and social chips, font scale up to 1.6.
- [ ] Edit profile: keyboard with the long form (bio and seven link fields), the bio counter at 160, the unsaved-changes dialog from the header back button, the iOS swipe and the Android back button.
- [ ] Hometown picker with the Turkish keyboard (İ/ı, ş, ğ); scrolling and searching with the keyboard open.
- [ ] Language switch: tab titles and headers update immediately; the choice survives a cold start, also before sign-in, with no flash of the device language.
- [ ] Notification, privacy and feedback switches: haptics and the optimistic rollback during a real network failure (airplane mode).
- [ ] Delete account: the password step with the keyboard, then sign-out and the return to Intro.
- [ ] Help, privacy policy and terms read well in both languages (headings and paragraph spacing).
- [ ] Reduce motion and screen readers on the new screens (labels on camera buttons, switches and tabs).

**P3-04 — Check-in flow** (needs the backend from P3-02 and P3-03; `expo-crypto` was added, so rebuild the development build first)
- [ ] Location permission: the rationale, then the system dialog on iOS and Android; the denied state with "Try again", the blocked state with "Open settings" and the return to the app (the screen re-reads on foreground); location services switched off.
- [ ] GPS: nearby ordering and distances against the real position; time to first fix and the 15 s timeout; accuracy reaching the server; on Android, whether a mock-location app produces `isMocked: true` (iOS never reports it).
- [ ] Camera and gallery: the camera permission sheet, multi-select honouring the remaining photo count, HEIC and large photos optimized under the server's byte limit, the 4:3 preview, the upload spinner and failed overlay, the replace and remove sheet.
- [ ] Layout on a 320 pt phone and at the largest font scale: nearby cards, the photo strip and its 44 pt remove buttons, notices with two wrapping buttons, the result screen.
- [ ] Compose keyboard: caption field, counter and submit button stay reachable; the Android back button.
- [ ] Navigation: after sharing, back and swipe do nothing on Result; "Done" returns to the tab underneath; "View check-in" closes the modal and opens the check-in (close-then-push order on both platforms).
- [ ] Flaky network: airplane mode during submit, then retry — the retry reuses the request id and a lost response comes back as a replay with no duplicate check-in.
- [ ] Sunlight legibility of the warning and danger notice colors.

**P3-05 — Place detail** (`react-native-maps` was added, so rebuild the development build first; map keys: H-002)
- [ ] Map preview: blank frame without keys on Android (expected); with keys, tiles and the marker on both platforms; Android lite mode shows a static preview; a keyless iOS build uses the system map and a keyed one Google.
- [ ] Scrolling the screen across the map preview: the preview never captures vertical drags.
- [ ] `Intl.DisplayNames` on Hermes: the country shows as "Türkiye" / "Turkey", not "TR".
- [ ] Provider photo loads from its https URL; the attribution stays readable and unclipped at large font scales.
- [ ] Long check-in lists: end-of-list loading, the "Show more" button and pull-to-refresh on both platforms.
- [ ] After a check-in and "Done", returning to the place updates the visit count and the list (refetch on focus).
- [ ] Screen reader order and labels (hero, visit card, map label, badge area, check-in items); largest font scale; reduce motion with the skeletons.
- [ ] The native header shows the place name and the back gesture works; real `placeCheckIns` data once P3-03 is in (only `MockLink` tests so far).

**P3-06 — Check-in card, journal, detail and editing** (needs the backend from P3-03; rebuild the development build: gesture handler)
- [ ] Photo viewer: pinch zooms about the fingers (up to 4×), double tap zooms and resets, panning stops at the photo edges, a pinch below fit springs back, paging is off while zoomed, swipe-down dismiss threshold and spring-back, diagonal swipes decided correctly, Android back and iOS swipe-back close it, reduce motion, gestures inside the full-screen modal on an Android release build.
- [ ] Carousel: paging feel and page dots (3 to 5 photos), vertical list scroll not blocked, no flash of the single-photo layout, thumbnails in lists and display versions on the detail loaded with the token.
- [ ] Card layout in Turkish and English with long names and captions, 200 % font scale, 44 pt targets on header, caption, place line and photos.
- [ ] Journal: pagination near the end of a long list, pull-to-refresh on both profile tabs without a jump, refresh after returning from an edit or delete.
- [ ] Detail: the more-menu only on other people's check-ins, the delete dialog and its error, the toast and back navigation after delete.
- [ ] Edit: keyboard with caption and photo strip, camera permission sheet, replace keeps the position, the leave guard on header back, swipe-back and hardware back, Save disabled while photos upload.
- [ ] Place screen: the new cards without the place line.

**P3-08 — Personal visit map** (map keys: H-002; no new native module beyond P3-05's `react-native-maps`)
- [ ] Map rendering with keys (Android Google tiles; iOS system map, or Google with the iOS key); without keys the tiles are blank but markers and controls still show.
- [ ] Custom marker bitmaps: pin glyph and cluster count on first draw on Android (re-capture stops after 600 ms) and iOS, readable on light and satellite tiles, the selected pin in the accent color.
- [ ] Clusters: the opening view fits every place, a tapped cluster animates closer and splits, pinch, drag and the zoom buttons do not fight; panning and zooming stay smooth with a few thousand places.
- [ ] Zoom controls: 44 pt, readable over tiles, disabled at their limits.
- [ ] Marker sheet: Android back and the scrim close it, visits scroll inside it, opening a visit, the place or a photo closes the sheet first; VoiceOver and TalkBack reach the regions sheet's Places list.
- [ ] Profile Overview preview in Android lite mode with clustered custom markers; tapping it opens the map.
- [ ] Reduce motion: cluster and zoom changes jump instead of animating; 200 % font scale on the counts card and sheet lists in both languages.
- [ ] After a new check-in, the map screen and the profile preview show the new marker without the view jumping.

**P4-06 — Home feed, likes and comments** (needs the backend from P4-02 and P4-03)
- [ ] Like pop (about 1.3×, two snappy springs) and the light haptic on iOS and Android; with reduce motion no pop but the haptic still fires and the filled heart is clear.
- [ ] Fast double taps on the heart on a slow network: the final state matches the last tap and the count settles to the server value without flicker.
- [ ] Feed scrolling with photo carousels, no repeated next-page loads near the end, stable position after pull to refresh with new check-ins and after returning from the detail.
- [ ] Card author link hit area (44 pt) and screen-reader reading of the footer controls ("Like, 3 likes", "Comments, 2 comments").
- [ ] Comment composer with the keyboard on the detail: field and Post button stay visible, the counter turns to the danger color at the limit; pending-row and failure-return visuals, the "Post in N s" countdown, the delete dialog with its toast (stacking on Android).
- [ ] Contrast of the accent heart and the secondary counts on the card surface in sunlight; larger font scales on the footer, comment rows and likers rows; empty states and the two-button discover state on small screens.

**P4-07 — Other users' profiles and follow flows** (needs the backend from P4-02)
- [ ] Follow button and the Remove icon in one row at 320 pt and large font scales: names truncate cleanly, targets stay at least 44 pt; Accept and Reject side by side in both languages (Turkish labels are longer).
- [ ] `StatTile` as a button in the profile header: press feedback and screen readers reading "Followers: 12, button" with the hint.
- [ ] Unfollow, cancel-request and remove-follower dialogs: focus order and the busy state of the follow button during a real request.
- [ ] Native header on `/user/[id]`: the `@username` title and the more-menu button on iOS and Android; the own id from a followers list or a notification redirects to the profile tab.
- [ ] Hardware back from the requests screen after answering, and the request badge on the own profile after returning.
- [ ] The private-account notice, the "not available" state and another user's Overview.

**P4-08 — Explore, search and city page** (needs the backend from P4-05)
- [ ] First launch with location never asked: Explore shows no system dialog and shows the "See what is near you" card; "Show places near me" opens the dialog and, once allowed, the Near you section appears at the top with distances.
- [ ] Deny, then "Try again"; block location in the phone settings and use "Open settings"; after enabling it and returning, Near you appears without another tap; with location services off while permitted, the warning notice and the other sections show without a hang.
- [ ] Explore visuals: section glyphs, captions, the "n recent check-ins" notes, 44 pt "See all" targets, see-all scrolling and paging, pull to refresh on Explore and see-all.
- [ ] Search: the keyboard opens at once from the Explore field and from the "Find people" link of the feed; debounce feel and the keyboard search key; Turkish folding ("sanliurfa", "ISPARTA"); results tappable with the keyboard open; group skeletons and "Show more"; follow and unfollow from a search row.
- [ ] Recent searches: shown when the input is emptied, tap to re-run, remove one, clear all, at most 8, kept after a restart, not shown after signing in with another account.
- [ ] City page from search and from the Cities tab of the visit map: hero, group chips wrapping on a narrow phone and at large font scales, switching groups, paging, the "No badge for this city yet" card, the not-found state for a stale link.
- [ ] Airplane mode on Explore, Search and City (per-group notices, the offline panel) and automatic reload when back online; screen-reader labels of rows, section headers and the selected group chip; reduce motion.

**P4-09 — Notification center and push** (needs the backend from P4-04; real push needs H-003, H-004 and H-005 and a development build)
- [ ] The permission dialog on iOS and Android 13+ appears only after "Continue" in the invitation card; the Android "Gezgin notifications" channel exists; denied then blocked: "Try again" and "Open settings" behave, and returning from settings with permission granted hides the card.
- [ ] With a real token: registration after a grant and after signing in again; tapping a push in the foreground, background and killed states opens the right screen; a foreground push shows the banner and updates the bell; a push whose actor was blocked meanwhile opens the center.
- [ ] Sign-out removes the token: a signed-out device receives no push.
- [ ] Visuals: unread rows against read rows, the actor avatar with its corner glyph, rows without an actor, the bell badge; Turkish wrapping at large font scales; 44 pt targets; the screen-reader label ("sentence. time. Unread"); reduce motion.
- [ ] Pull to refresh, "Show more" and the offline state in airplane mode.

**P4-10 — Blocking, reporting and privacy controls** (needs the backend from P4-02 and P4-05)
- [ ] The report modal from the profile menu, the check-in menu, a comment flag and the photo viewer flag: radio rows, the keyboard never hiding the note, the 500-character counter; the "Thanks" state and the "already reported" state (send the same report twice); Done closes the modal.
- [ ] Block from a profile reached from search, the feed and a notification: the modal and the profile close, the person disappears from the feed, comments, likers, followers, requests, search and notifications, and the bell badge and follower and following counts update; from a deep-linked profile with nothing behind it, the app lands on Home.
- [ ] "Report instead" on the block screen; the blocked list shows the new person at the top; unblock from Settings with its confirmation, large font scales, the screen reader reading "Unblock {name}", 44 pt buttons.
- [ ] The photo viewer flag is visible on the dark background, not under the status bar, and absent on the own check-in.
- [ ] The privacy screen and the going-public dialog in Turkish and English; reduce motion and the Android back button on the modals.

**P5-07 — Badge artwork** (rebuild the development build: `react-native-svg` was added)
- [ ] The 50 glyphs at 40 pt and 64 pt on a real phone: stroke details do not mush; the weakest still read (Pamukkale, Uzungöl, Bergama, Nemrut, İshak Paşa).
- [ ] SVG text with the app fonts: the Bricolage numerals and monograms render, including İ, Ş, Ğ, Ç, Ö and Ü as hometown monograms.
- [ ] The progress arc starts at 12 o'clock and runs clockwise on iOS and Android; the padlock disc on locked badges does not hide the glyph at 40 pt.
- [ ] Month label and rank numeral legibility on monthly medals at 64 and 96 pt; the SPECIAL sparkle visible on the place screen panels.
- [ ] Screen readers read "Galata Tower, locked" and "45 percent complete", and decorative badges in labelled rows are not read twice.
- [ ] Performance of a 50-badge grid in locked and in-progress states and at large font scales; outdoor contrast of the dashed locked outline.

**P5-08 — Check-in result and celebration** (needs the backend from P5-02 to P5-04)
- [ ] The celebration overlay presents correctly above the native-stack modal route on iOS and Android.
- [ ] Timing: the first celebration starting about 1.1 s after the result, the 0.9 s count-up and the total's pop; haptic timing, the confetti burst and the emblem spring; confetti smoothness on low-end Android; one success haptic per celebration in a sequence.
- [ ] The scrim tap after the title step is easy but not accidental; "Skip all" is readable over the dark scrim at large font scales.
- [ ] VoiceOver and TalkBack speak each celebration once, in order; focus moves to the first reward section after the sequence.
- [ ] The largest badge art fits a small phone with title, description and reward at 200 % font scale.
- [ ] System reduce motion: no confetti, no count-up, no pop, and the overlay appears quickly; on a replay (retry after a lost answer) the reward rows read clearly as new without the overlay.

**P5-09 — Badges, statistics and profile Overview** (needs the backend from P5-03 and P5-06)
- [ ] The three-across badge grid on the narrowest phone and at large font scales: names wrap to two lines, tiles stay tappable, and earned, locked and in-progress look distinct on a real display.
- [ ] The monthly medal's month banner at `md` and the hometown plate at `sm` in the profile header; the large detail art on small phones.
- [ ] The 81-cell province grid: plate codes legible at nine columns, visited versus unvisited contrast.
- [ ] A badge earned through a check-in appears when returning to the Overview or the collection (refetch on focus, pull to refresh).
- [ ] Turkish and English copy, Turkish number formatting ("12.800") and month labels ("Kas 2026"); screen-reader flow on tiles, the detail hero and the province grid.

**P5-10 — Challenges** (needs the backend from P5-04)
- [ ] The celebration when opening Challenges after a completion arrived another way: timing, haptics, confetti, a queue of several, Skip all, reduce motion.
- [ ] Tapping a `CHALLENGE_COMPLETED` notification with the app closed, in the background and in the foreground.
- [ ] The per-second countdown with a screen reader (not noisy); progress bar and "Completed" tag contrast; title and reward rows wrapping at the largest font scale; reward badge art at `sm` in locked and earned looks.
- [ ] Pull to refresh and pagination on each tab; the offline banner and retry on a real connection loss; dates near midnight in another time zone; Turkish plural strings read aloud.

**P5-11 — Leaderboard** (needs the backend from P5-05)
- [ ] The podium in light and dark: the 2-1-3 arrangement, first place higher, ink rings visible on gold, silver and bronze, names truncating cleanly; at 200 % font scale on a narrow screen nothing clips (podium columns, segmented controls, the pinned row).
- [ ] Screen readers on the segmented controls (group names, selected state) and on podium and row labels; the 44 pt target of the special badge.
- [ ] The pinned viewer row on a long board (50+ rows): above the tab bar without overlap or double safe-area padding, and the in-place highlight when the own row loads.
- [ ] "Show more", end-of-list paging, pull to refresh, refetch on tab focus and after airplane mode; the monthly medal at 40 pt in a row and its badge detail.
- [ ] The empty-state actions ("Find people", "Check in"); the saved view survives a restart and is not reused by another account.

**P6-03 — Completeness and consistency pass**
- [ ] Bottom-sheet swipe (map visits, photo options, camera permission):
  - dragging the handle is smooth;
  - a short drag springs back with the gentle spring, and with Reduce Motion on a quick fade;
  - scrolling inside the sheet and the Android back button still work.
- [ ] Unsaved-changes guards:
  - iOS: swiping down on the check-in modal with a draft shows "Taslak silinsin mi?";
  - Android: the hardware back button shows the same dialog;
  - the header close button on Edit profile and Edit check-in asks about unsaved changes;
  - saving leaves the screen without a dialog.
- [ ] A `CHECKIN_COMMENTED` notification scrolls the comment into view with its tint, both when the comment is on the first page and when it is on a later one:
  - the offset is right (measured with `measureLayout` on a real device);
  - nothing jumps.
- [ ] VoiceOver and TalkBack:
  - the reading order on Intro, the tabs, the check-in detail, the leaderboard podium and the visit map list;
  - the labels of the new dialogs.
- [ ] At the largest font scale and on a 320 pt wide phone, nothing clips in:
  - tab bar labels;
  - leaderboard rows and podium;
  - profile stat chips;
  - notification and settings rows;
  - auth forms;
  - dialog buttons;
  - challenge cards.
- [ ] Account language:
  - sign in on a device with no language choice using an account set to the other language: the app switches once;
  - after a restart, signed out, the app keeps that language;
  - a second account with the other language switches again;
  - a language chosen in Settings is never overridden.
- [ ] An unknown link (for example `gezgin://x/y`), signed in and signed out, shows "Bu sayfa bulunamadı", and "Go to the start" works.
- [ ] Read the new Turkish copy on screen ("Taslak silinsin mi?", "Taslağı sil", "Bu sayfa bulunamadı", the intro "Meydan okumaları tamamla").
- [ ] In a production build, `/dev/gallery` and `/dev/status` cannot be reached.

**P6-06 — Build configuration, app icon and the device guide**
- [ ] Icon on the home screen:
  - Android: adaptive (round and squircle masks; the white-on-blue mark stays inside the safe zone), and the Android 13 themed icon (monochrome layer);
  - iOS: light; on iOS 18 also dark (light rings on the inverse background) and tinted (grayscale).
- [ ] Splash on both platforms:
  - the `canvas` background with the blue mark and the red north point, 200 pt wide;
  - no color jump when the first screen appears;
  - the phone's dark mode does not change the app, which stays light.
- [ ] iOS permission dialogs (location "while the app is open", camera, photos):
  - in Turkish and in English (Settings → General → Language);
  - a device set to another language, for example German, shows Turkish.
- [ ] Android permissions:
  - the app asks only for location, camera and notifications;
  - the merged manifest shows no READ_MEDIA_* or other unexpected permission (`cd mobile/android && ./gradlew :app:processDebugMainManifest` after a local prebuild);
  - the photo picker works without a library permission.
- [ ] Android push: the small notification icon (the white mark) and its blue accent.
- [ ] Names and languages:
  - "Gezgin" under the icon on both platforms;
  - the Android per-app language picker lists Turkish and English.
- [ ] Development builds reach the backend over plain HTTP:
  - `http://10.0.2.2:58080` from the emulator;
  - `http://localhost:58080` from the simulator;
  - `http://<LAN address>:58080` from a phone, after the D-088 overrides;
  - release builds need HTTPS.
- [ ] Follow `docs/ops/MOBILE_RUN.md` end to end once and note every step that was wrong. In particular:
  - the Windows prebuild time (section 3);
  - the Android SDK, build tools and NDK versions;
  - the EAS commands, which were never executed in this run;
  - the preview and production profiles, which the EAS service has not validated (let EAS generate the Android keystore when asked).

**P6-07 — Final requirement fixes** (usernames and exact times, discover guidance, monthly winner celebration)
- [ ] The check-in card header in the feed, the journal and the detail screen:
  - three lines: the name, `@username`, and the relative time with the exact date and time;
  - nothing clips or overlaps at the largest font scale on a narrow phone;
  - both formats read naturally: Turkish ("20 Kas 2026, 14:05") and English ("Nov 20, 2026 at 2:05 PM");
  - the exact time matches the phone's clock and time zone.
- [ ] Comment rows in a narrow column with long names: the name, `@username` and the time wrap cleanly.
- [ ] A brand-new user who has checked in once and follows nobody:
  - the "find people" guidance card shows above the first feed card, and its spacing, icon and button look right;
  - "Find people" opens search;
  - the card disappears after the first follow and a return to Home.
- [ ] Monthly winner celebration, with a test account that receives a monthly winner badge after installing (the development clock control can close a month, `docs/ops/LOCAL_DEV.md`):
  - the celebration plays once, with the medal art, the month and the points;
  - it does not replay on relaunch, and a fresh install does not replay old badges;
  - with several badges, "Next" and "Skip all" work;
  - bringing the app to the foreground after a monthly close triggers it, also with reduce motion on.
- [ ] A screen reader reads the new labels: the check-in header, the author link and the comment author link.
- [ ] The profile cover still has square corners (the new `radii.none` token).

## 5. Unverified areas

| Area | Status | What to do |
|---|---|---|
| Rendering and layout | Never seen on a screen. Component tests, the accessibility scans and a production bundle check pass. | Run the checklist in section 4 (MOBILE_RUN §10). |
| Native modules (maps, camera, location, notifications, secure storage) | Never run on a device. Each one sits behind a small wrapper with tests. | Install a development build (MOBILE_RUN §3–§5), then section 4. |
| Google Maps and Places | Never called with a real key. The Places adapter is tested against documented response shapes. | H-002 (MOBILE_RUN §7), then H-001 (DEPLOYMENT §7.1): a nearby search near Sultanahmet must store a GOOGLE place with `province_code` 34. |
| Push delivery | Never sent to a device. The Expo adapter and the receipts poll are tested against fakes. | H-003, H-004 and H-005 (MOBILE_RUN §7, "Push notifications end to end"; DEPLOYMENT §7.3). |
| Email delivery to real inboxes | In development, mail goes to Mailpit. In P6-05 the production image delivered a registration code to a Mailpit container, which proves the variables bind. | H-006 (DEPLOYMENT §7.2): register a test account and check the inbox. |
| Cloud media storage | The Cloud Storage adapter is tested against a fake. | H-007 (DEPLOYMENT §7.4). |
| App store builds | Configuration only (`mobile/eas.json`); no `eas` command was ever run. The Android native project generation check passed. The iOS check passed only with Expo's Windows platform test bypassed, so no Xcode build was ever made. | H-003 and H-005: build with EAS or on a Mac (MOBILE_RUN §4–§5). |
| Dependency advisories | Not checked: there was no network for an advisory database. | DEPLOYMENT §9. |

## 6. Requirement trace

Every PRD requirement id, traced in P6-07 by two independent reviewers against the code, the tests and the API smoke. Five
gaps were fixed in the same task (D-092). Result: **200 IMPLEMENTED, 3 PARTIAL, 0 NOT DONE** (203 ids).

- "Device QA: Pn-nn" names the block in section 4 that confirms a behaviour only a device can show.
- Paths: `B/` is `backend/src/main/java/com/gezgin/` and `M/` is `mobile/src/features/`.
- Test names are classes under `backend/src/test/java/com/gezgin/`, files under `mobile/src/`, or smoke modules under `scripts/smoke/`.

| Requirement | Status | Implementation | Tests | Notes |
|---|---|---|---|---|
| PLAT-1 | IMPLEMENTED | `mobile/app.config.ts`, `mobile/eas.json` | `build-config.test.ts`, `app-config.test.ts` | The Android prebuild check passed. The iOS prebuild check passed only with Expo's Windows platform test bypassed, so the iOS native build is unverified (D-090). Device QA: P6-06. |
| PLAT-2 | IMPLEMENTED | `B/common/i18n/`, `B/place/` (country codes, names) | `PlaceSeedIT`, `VisitMapIT` | Places and countries abroad are supported (BR-1.3, D-062). |
| UX-1 | IMPLEMENTED | `M/shell/`, `M/checkin/` | `app-navigation.test.tsx`, `check-in-flow.test.tsx` | Device QA: P1-01, P1-03. |
| UX-2 | IMPLEMENTED | `mobile/src/ui/components/`, `mobile/eslint-rules/` | the `no-raw-style-values` lint rule, theme parity tests | Device QA: P1-02. |
| UX-3 | IMPLEMENTED | `mobile/src/ui/components/celebration.tsx`, `M/checkin/use-result-celebration.tsx`, `M/challenges/use-challenge-celebrations.ts`, `M/badges/use-monthly-badge-celebrations.tsx` | `celebration.test.tsx`, `result-screen.test.tsx`, `challenge-celebrations.test.tsx`, `monthly-badge-celebrations.test.tsx` | Celebrations for badges and challenges earned in a check-in, challenges completed elsewhere (D-079), and monthly winner badges, each once per device (P6-07, D-092). Device QA: P5-08, P5-10, P6-07. |
| UX-4 | IMPLEMENTED | `mobile/locales/`, `mobile/src/lib/i18n/`, `B/common/i18n/` | `i18n:check` in the gate, language tests | Turkish default, English second. Device QA: P2-06, P6-03. |
| UX-5 | IMPLEMENTED | `docs/architecture/DESIGN_SYSTEM.md`, `mobile/src/ui/theme/` | theme parity tests | D-007, D-040. |
| NAV-1 | IMPLEMENTED | `mobile/app/(app)/(tabs)/_layout.tsx`, `M/shell/main-tab-bar.tsx` | `app-navigation.test.tsx` | Device QA: P1-03. |
| NAV-2 | IMPLEMENTED | `M/shell/main-tab-bar.tsx` | `app-navigation.test.tsx` | The raised check-in button is a rendering check. Device QA: P1-03. |
| NAV-3 | IMPLEMENTED | `M/feed/home-screen.tsx`, `M/notifications/notification-bell.tsx` | `home-screen.test.tsx`, `notifications-screen.test.tsx` | |
| NAV-4 | IMPLEMENTED | `M/challenges/challenges-entry.tsx` (Home and Profile) | `route-map.test.tsx`, challenges tests | |
| AUTH-1 | IMPLEMENTED | `M/auth/auth-schemas.ts`, `B/identity/AuthService.java` | `RegistrationIT`, `auth-screens.test.tsx` | |
| AUTH-2 | IMPLEMENTED | `B/identity/IdentityRepository.java`, `V2__identity.sql` | `RegistrationIT` | Unique, case-insensitive, also under concurrency. |
| AUTH-3 | IMPLEMENTED | `B/identity/AuthService.java`, `IdentityMailer.java`, `M/auth/` | `VerificationIT`, `phase2-identity-profile.mjs` | Six-digit code (D-013). Real inbox delivery needs H-006. Device QA: P2-03. |
| AUTH-4 | IMPLEMENTED | `B/identity/AuthService.java`, `M/auth/session-source.ts`, `M/settings/account-screens.tsx` | `SessionIT`, `VerificationIT`, `AccountErasureIT`, `BruteForceIT` | Device QA: P2-03. |
| AUTH-5 | IMPLEMENTED | `B/identity/AuthService.java` (one transaction) | `RegistrationIT` | BR-16.5. |
| AUTH-6 | IMPLEMENTED | `B/identity/IdentityRepository.java` (zeroed `user_stats`) | `RegistrationIT` | |
| PERM-1 | IMPLEMENTED | `M/auth/intro-screen.tsx` | `intro-screen.test.tsx` | Device QA: P2-03. |
| PERM-2 | IMPLEMENTED | `mobile/src/lib/permissions/`, `M/checkin/compose-photos.tsx`, `M/notifications/push-opt-in.tsx` | `permissions.test.ts`, `use-permission.test.ts` | Asked at the point of use after an explanation. Photos use the system picker without a library permission (D-045, D-090). Device QA: P1-04, P6-06. |
| PERM-3 | IMPLEMENTED | `M/checkin/nearby-screen.tsx`, `M/explore/nearby-opt-in.tsx`, `M/map/` | `nearby-screen.test.tsx`, `explore-screen.test.tsx`, `no-location.test.ts` | Only the check-in needs location. Device QA: P3-04, P4-08. |
| PERM-4 | IMPLEMENTED | `M/checkin/location-notice.tsx`, `mobile/src/lib/permissions/` | `nearby-screen.test.tsx`, `permissions.test.ts` | Denied and blocked states with "Open settings". Device QA: P1-04, P3-04. |
| FEED-1 | IMPLEMENTED | `B/feed/FeedRepository.java`, `M/feed/use-home-feed.ts` | `HomeFeedIT`, `M/feed/home-screen.test.tsx`, `phase4-social.mjs` | Keyset on (created_at, id), filtered in SQL by the visibility policy; the viewer's own check-ins included (BR-13.1, D-069). |
| FEED-2 | IMPLEMENTED | `M/checkin/check-in-card.tsx`, `M/social/check-in-card-footer.tsx` | `M/checkin/check-in-card.test.tsx` (FEED-2 block), `home-screen.test.tsx` | Avatar, name, `@username`, place, city, the relative time and the exact date and time (device time zone), caption, photos, counts, like and comment buttons. Fixed in P6-07 (D-092). Device QA: P6-07. |
| FEED-3 | IMPLEMENTED | `check-in-card.tsx` (`onPressAuthor`), `M/social/use-open-profile.ts` | `home-screen.test.tsx`, `social-navigation.test.tsx` | Avatar and name open the profile; the own id goes to the profile tab. |
| FEED-4 | IMPLEMENTED | `check-in-card.tsx` (place line) | `home-screen.test.tsx` | |
| FEED-5 | IMPLEMENTED | `M/checkin/photo-carousel.tsx` | `check-in-card.test.tsx` | Device QA: P3-06 carousel. |
| FEED-6 | IMPLEMENTED | `M/checkin/photo-viewer.tsx`, `zoomable-image.tsx`, `zoom-math.ts` | `photo-viewer.test.tsx`, `photo-viewer-screen.test.tsx`, `zoom-math.test.ts` | Device QA: P3-06 photo viewer. |
| FEED-7 | IMPLEMENTED | `M/feed/home-screen.tsx` (refresh control, merge policy D-065) | `home-screen.test.tsx` | Device QA: P4-06 feed scrolling. |
| FEED-8 | IMPLEMENTED | `M/feed/feed-parts.tsx` (`FeedEmpty`, `FeedDiscoverCard`), `home-screen.tsx` | `home-screen.test.tsx`, `HomeFeedIT` | Guidance in the empty feed, and a compact discover card above a non-empty feed while the viewer follows nobody. Fixed in P6-07 (D-092). Device QA: P6-07. |
| CHK-1 | IMPLEMENTED | `M/checkin/use-device-position.ts` | `nearby-screen.test.tsx`, `check-in-flow.test.tsx` | Device QA: P3-04 (real GPS). |
| CHK-2 | IMPLEMENTED | `B/place/PlaceService.java`, `M/checkin/nearby-screen.tsx`, `M/places/place-row.tsx` | `PlaceQueriesIT`, `nearby-screen.test.tsx` | |
| CHK-3 | IMPLEMENTED | `B/place/PlaceService.java` | `PlaceQueriesIT`, `GeoSqlAgreementIT` | Nearest first (D-057). |
| CAT-1 | IMPLEMENTED | `V6__place.sql`, `B/place/PlaceCategoryCode.java`, category icons | `PlaceSeedIT`, category icon tests | 16 categories in Turkish and English. Device QA: P1-01. |
| CHK-4 | IMPLEMENTED | `B/place/PlaceService.java`, `M/checkin/nearby-screen.tsx` | `PlaceQueriesIT`, `TextFoldingSqlIT`, `nearby-screen.test.tsx` | Turkish-folded name search inside the nearby radius (D-058). |
| CHK-5 | IMPLEMENTED | `B/place/GooglePlacesProvider.java`, `PlaceProviderConfig.java`, `M/map/map-surface.tsx` | `GooglePlacesProviderTest`, `GooglePlacesParserTest`, `PlaceRemoteProviderIT` | The database adapter is the default (D-005, D-017). Live Google calls need H-001, H-002, H-014. Device QA: P3-05, P3-08. |
| CHK-6 | IMPLEMENTED | `B/place/PlaceStore.java`, `uq_place_provider_external` | `PlaceRemoteProviderIT`, `PlaceSeedIT` | No duplicate places (BR-18.6). |
| CHK-7 | IMPLEMENTED | `M/checkin/compose-screen.tsx`, `compose-photos.tsx` | `compose-screen.test.tsx` | Device QA: P3-04. |
| CHK-8 | IMPLEMENTED | `B/checkin/CheckInValidation.java` | `CheckInCreateIT`, `compose-screen.test.tsx` | |
| CHK-9 | IMPLEMENTED | `B/checkin/CheckInValidation.java`, setting `checkin.maxPhotos` | `CheckInCreateIT`, `no-rule-values.test.ts` | The app reads the limit from `checkInRules`. |
| CHK-10 | IMPLEMENTED | `M/checkin/compose-photos.tsx`, `use-compose-photos.ts` | `compose-screen.test.tsx`, `compose-store.test.ts` | Device QA: P3-04. |
| CHK-11 | IMPLEMENTED | `B/checkin/CheckInService.java`, the gamification listeners, `M/checkin/result-screen.tsx` | `CheckInCreateIT`, `PointsIT`, `BadgesIT`, `ChallengesIT`, `phase3-places-checkins.mjs`, `phase5-gamification.mjs` | All eleven steps in one transaction (BR-5). |
| CHK-12 | IMPLEMENTED | `M/checkin/result-parts.tsx`, `use-count-up.ts` | `result-screen.test.tsx` | |
| CHK-13 | IMPLEMENTED | `M/checkin/use-result-celebration.tsx`, `mobile/src/ui/components/celebration.tsx` | `result-screen.test.tsx`, `celebration.test.tsx` | Device QA: P5-08. |
| CHK-14 | IMPLEMENTED | `B/checkin/CheckInService.java`, `M/checkin/check-in-edit-screen.tsx` | `CheckInEditIT`, `check-in-edit-screen.test.tsx` | Device QA: P3-06. |
| CHK-15 | IMPLEMENTED | `B/checkin/CheckInService.java`, `M/checkin/use-delete-check-in.ts` | `CheckInDeleteIT`, `check-in-detail-screen.test.tsx` | |
| CHK-16 | IMPLEMENTED | `B/checkin/CheckInAccess.java` | `CheckInEditIT`, `CheckInDeleteIT` | |
| CHK-17 | IMPLEMENTED | `B/checkin/CheckInService.java`, `B/gamification/PointLedger.java`, `ChallengeEngine.java` | `CheckInDeleteIT`, `PointsIT`, `ChallengesIT`, `CheckInMonthlyCloseRaceIT` | Points reversed, challenges recounted, badges kept. |
| LIKE-1 | IMPLEMENTED | `B/feed/LikeService.java` | `LikesIT` | A hidden, deleted or unknown check-in gives NOT_FOUND. |
| LIKE-2 | IMPLEMENTED | `LikeService.java`, `B/notification/NotificationListeners.java`, `M/social/like-button.tsx` | `LikesIT`, `NotificationsIT`, `like-button.test.tsx`, `phase4-social.mjs` | Device QA: P4-06 like animation and haptic. |
| LIKE-3 | IMPLEMENTED | `LikeService.java`, `M/social/like-controller.ts` | `LikesIT`, `like-button.test.tsx` | Idempotent unlike; the unread notification is removed (BR-14.2, D-071). |
| LIKE-4 | IMPLEMENTED | `V10__likes_comments.sql` (unique key), `LikeService.java` | `LikesIT`, `FeedConcurrencyIT`, `phase4-social.mjs` | |
| LIKE-5 | IMPLEMENTED | `LikeService.java` (likers), `M/social/likers-screen.tsx` | `LikesIT`, `likers-screen.test.tsx` | Hidden and blocked users are left out of the list; the counter keeps them (D-064). |
| LIKE-6 | IMPLEMENTED | `LikeService.java`, `NotificationListeners.java` | `LikesIT`, `phase4-social.mjs` | No notification for the owner's own like. |
| CMT-1 | IMPLEMENTED | `B/feed/CommentService.java`, `M/social/comments-section.tsx`, `comment-composer.tsx` | `CommentsIT`, `comments-section.test.tsx`, `phase4-social.mjs` | |
| CMT-2 | IMPLEMENTED | `M/social/comment-row.tsx` | `comments-section.test.tsx` | Avatar, name, `@username`, text, date. Fixed in P6-07 (D-092). Device QA: P6-07. |
| CMT-3 | IMPLEMENTED | `CommentService.java`, `NotificationListeners.java` | `CommentsIT`, `NotificationsIT`, `phase4-social.mjs` | |
| CMT-4 | IMPLEMENTED | `CommentService.java` (soft delete), `comment-row.tsx` (`viewerCanDelete`) | `CommentsIT`, `comments-section.test.tsx` | |
| CMT-5 | IMPLEMENTED | `CommentService.java` (author or check-in owner) | `CommentsIT` | |
| CMT-6 | IMPLEMENTED | `CommentService.java` (trim, then `VALIDATION_FAILED`), `comment-composer.tsx` | `CommentsIT`, `comments-section.test.tsx` | |
| CMT-7 | IMPLEMENTED | `CommentService.java` (per-minute limit, duplicate rule), control-character check, reports | `CommentsIT`, `ControlCharactersIT`, `ReportIT` | Limits from BR-2 at runtime. |
| EXP-1 | IMPLEMENTED | `B/place/ExploreService.java`, `B/social/UserSearch.java`, `M/explore/`, `M/search/` | `ExploreIT`, `UserSearchIT`, `explore-screen.test.tsx`, `phase7-explore-places.mjs` | |
| EXP-2 | IMPLEMENTED | `M/search/use-unified-search.ts`, `search-groups.tsx` | `search-screen.test.tsx`, `UserSearchIT`, `CityIT` | Users, places and cities as three groups (D-068). |
| EXP-3 | IMPLEMENTED | `B/social/UserSearch.java`, `search-groups.tsx` | `UserSearchIT`, `search-screen.test.tsx`, `phase4-social.mjs` | Turkish-folded matching on names and username. |
| EXP-4 | IMPLEMENTED | `B/place/PlaceController.java`, `M/places/place-screen.tsx` | `PlaceQueriesIT`, `place-screen.test.tsx`, `phase7-explore-places.mjs` | |
| EXP-5 | IMPLEMENTED | `ExploreService.java`, `ExploreRepository.java`, `M/explore/explore-screen.tsx` | `ExploreIT`, `explore-screen.test.tsx`, `phase7-explore-places.mjs` | Device QA: P4-08. |
| EXP-6 | IMPLEMENTED | `ExploreService.java` (city and place groups), `M/city/` | `CityIT`, `city-screen.test.tsx`, `phase7-explore-places.mjs` | Groups LANDMARKS, HISTORIC_TOURIST, OTHER (D-073). Device QA: P4-08. |
| EXP-7 | IMPLEMENTED | Read paths write no visit; only `CheckInService` writes `user_place_visit` | `PlaceQueriesIT` (`readingPlacesNeverRecordsAVisitOrChangesTheStats_EXP7`), `phase7-explore-places.mjs` | Reading a place, nearby places, search and explore twice leaves the visits and statistics unchanged (P6-07). |
| PLC-1 | PARTIAL | `B/place/PlaceService.java`, `M/places/place-screen.tsx`, `place-hero.tsx` | `PlaceQueriesIT`, `place-screen.test.tsx`, `phase7-explore-places.mjs` | Every element except the photo. No place has a photo: no licensed imagery exists, and Google photos are deliberately not stored (D-057). The designed category tile stands in (D-092; section 7, H-015). Device QA: P3-05. |
| PLC-2 | IMPLEMENTED | `B/gamification/BadgeController.java`, `M/places/place-badges.tsx` | `BadgesIT`, `PlaceQueriesIT`, `place-screen.test.tsx` | |
| PRF-1 | IMPLEMENTED | `M/profile/profile-header.tsx`, `profile-screen.tsx` | `profile-screen.test.tsx`, `ProfileReadIT` | Device QA: P2-06. |
| PRF-2 | IMPLEMENTED | `M/profile/profile-screen.tsx` | `profile-screen.test.tsx` | Overview and Check-ins tabs. |
| PRF-3 | IMPLEMENTED | `M/profile/profile-overview.tsx`, `M/badges/overview-badges.tsx`, `M/map/visit-map-preview.tsx` | `profile-screen.test.tsx`, `visit-map-preview.test.tsx` | Device QA: P5-09. |
| PRF-4 | IMPLEMENTED | `M/checkin/use-user-check-ins.ts`, `journal-parts.tsx`, `B/checkin/CheckInQueries.java` | `CheckInReadIT`, `profile-screen.test.tsx` | |
| PRF-5 | IMPLEMENTED | `B/profile/`, `M/profile/edit-profile-screen.tsx`, `M/settings/preference-screens.tsx` | `ProfileEditIT`, `ProfilePrivacyIT`, `edit-profile-screen.test.tsx` | Device QA: P2-06. |
| PRF-6 | IMPLEMENTED | `B/profile/`, `M/profile/social-links.ts` | `ProfileEditIT`, `edit-profile-screen.test.tsx` | Seven platforms, https only. |
| PRF-7 | IMPLEMENTED | `B/profile/`, `B/identity/IdentityRepository.java` | `ProfileEditIT`, `edit-profile-screen.test.tsx` | |
| OPR-1 | IMPLEMENTED | `M/profile/user-profile-screen.tsx` | `user-profile-screen.test.tsx` | |
| OPR-2 | IMPLEMENTED | `B/profile/`, `B/social/VisibilityPolicy.java`, `M/profile/user-profile-screen.tsx` | `ProfileReadIT`, `VisibilityMatrixIT`, `user-profile-screen.test.tsx` | |
| OPR-3 | IMPLEMENTED | `M/social/follow-button.tsx` | `user-profile-screen.test.tsx`, `follow-cache.test.tsx`, `FollowIT` | |
| FLW-1 | IMPLEMENTED | `B/social/SocialService.java`, `SocialGraph.java` | `FollowIT`, `phase4-social.mjs` | |
| FLW-2 | IMPLEMENTED | `SocialService.java`, `M/social/follow-button.tsx`, `follow-requests-screen.tsx` | `FollowIT`, `follow-lists.test.tsx`, `phase4-social.mjs` | Follow, unfollow, lists, accept, reject, cancel. |
| FLW-3 | IMPLEMENTED | `SocialService.java`, a database check constraint | `FollowIT` | No self-follow. |
| FLW-4 | IMPLEMENTED | `V9__social.sql` (unique keys) | `FollowIT`, `SocialConcurrencyIT` | |
| FLW-5 | IMPLEMENTED | `SocialService.java` (counters in the same transaction), `M/social/follow-cache.ts` | `FollowIT`, `BlockIT`, `follow-cache.test.tsx` | Device QA: P4-07. |
| PRV-1 | IMPLEMENTED | `B/profile/ProfileService.java`, `M/settings/preference-screens.tsx` | `ProfileEditIT`, `PrivacySwitchIT`, `preference-screens.test.tsx` | |
| PRV-2 | IMPLEMENTED | `B/social/VisibilityPolicy.java` | `VisibilityMatrixIT`, `FollowIT` | |
| PRV-3 | IMPLEMENTED | `VisibilityPolicy.java`, `M/profile/user-profile-screen.tsx` | `VisibilityMatrixIT`, `PrivacySwitchIT`, `user-profile-screen.test.tsx` | Device QA: P4-07. |
| PRV-4 | IMPLEMENTED | `VisibilityPolicy.java` (Java and SQL forms) | `VisibilityMatrixIT`, `PrivacyEnumerationIT` | One policy, both forms tested to agree. |
| PRV-5 | IMPLEMENTED | `VisibilityPolicy.java`, `B/media/MediaController.java` | `PrivacyEnumerationIT`, `phase4-social.mjs` | Every root, REST path and media path probed. |
| MAP-1 | IMPLEMENTED | `B/checkin/VisitMapQueries.java`, `M/map/visit-map-screen.tsx` | `VisitMapIT`, `visit-map-screen.test.tsx` | Device QA: P3-08. |
| MAP-2 | IMPLEMENTED | `B/checkin/VisitMapQueries.java`, `M/map/regions-sheet.tsx` | `VisitMapIT`, `visit-map-screen.test.tsx` | D-062, D-063. |
| MAP-3 | IMPLEMENTED | `M/map/place-visits-sheet.tsx` | `visit-map-screen.test.tsx` | |
| MAP-4 | IMPLEMENTED | `user_place_visit`, `M/map/place-visits-sheet.tsx` | `VisitMapIT`, `CheckInCreateIT` | One marker per place. |
| MAP-5 | IMPLEMENTED | `M/map/map-zoom-controls.tsx`, `map-surface.tsx` | `map-surface.test.tsx`, `visit-map-screen.test.tsx` | Device QA: P3-08. |
| MAP-6 | IMPLEMENTED | `M/map/clustering.ts`, `use-clustered-markers.ts` | `clustering.test.ts` | D-063. Device QA: P3-08. |
| MAP-7 | IMPLEMENTED | `B/checkin/CheckInService.java`, `M/places/use-refetch-on-refocus.ts` | `VisitMapIT`, `visit-map-screen.test.tsx` | Device QA: P3-08. |
| MAP-8 | IMPLEMENTED | `M/map/` (no location import) | `no-location.test.ts` | D-063. |
| PTS-1 | IMPLEMENTED | `B/gamification/CheckInPointsListener.java`, `PointLedger.java` | `PointsIT`, `BadgesIT`, `ChallengesIT` | |
| PTS-2 | IMPLEMENTED | `V13__points.sql` (seed), `PointRules.java` | `PointsIT`, `phase5-gamification.mjs` | Amounts match SEED_CATALOG §2. |
| PTS-3 | IMPLEMENTED | `PointRules.java` (read on every use), `PointRuleAdmin.java` | `PointsIT`, `AdminConfigIT`, `phase8-admin.mjs`, `no-rule-values.test.ts` | No point amount in the app. |
| PTS-4 | IMPLEMENTED | `PointLedger.java` | `PointsIT` | Totals equal the ledger. |
| PTS-5 | IMPLEMENTED | `PointLedger.java`, `PointHistoryService.java` | `PointsIT`, `phase5-gamification.mjs` | |
| PTS-6 | IMPLEMENTED | `PointLedger.java`, a database unique key | `PointsIT`, `CheckInConcurrencyIT` | |
| BDG-1 | IMPLEMENTED | `V14__badges.sql` (seed), `B/gamification/BadgeCatalog.java` | `BadgesIT` | 25 landmark, 12 city, 13 achievement badges. |
| BDG-2 | IMPLEMENTED | `BadgeEngine.java`, `BadgeRule.java` | `BadgesIT` | |
| BDG-3 | IMPLEMENTED | `badge.graphqls`, `mobile/src/ui/components/badge-art/` | `BadgesIT`, `badge-art.test.tsx` | Generated artwork (D-011, D-075; H-011). |
| BDG-4 | IMPLEMENTED | `BadgeEngine.java`, `LandmarkZones.java` | `BadgesIT`, `LandmarkZonesTest`, `phase5-gamification.mjs` | Flagged check-ins earn no place badge (D-080). |
| BDG-5 | IMPLEMENTED | `BadgeEngine.java` (`CITY_VISIT`) | `BadgesIT` | |
| BDG-6 | IMPLEMENTED | `BadgeEngine.java`, `BadgeMetrics.java` | `BadgesIT`, `AdminBadgesIT` | Every BR-7.3 rule at its threshold. |
| BDG-7 | IMPLEMENTED | `M/badges/badge-collection-screen.tsx`, `badge-tile.tsx` | `badge-collection-screen.test.tsx`, `BadgesIT` | Device QA: P5-07, P5-09. |
| BDG-8 | IMPLEMENTED | `M/badges/badge-screen.tsx` | `badge-screen.test.tsx`, `BadgesIT` | Device QA: P5-09. |
| BDG-9 | IMPLEMENTED | `V14__badges.sql` (unique key), `BadgeEngine.java` | `BadgesIT` | Earned once, also under concurrency. |
| HMT-1 | IMPLEMENTED | `B/profile/ProfileService.java` | `BadgesIT` | The hometown is a profile attribute. |
| HMT-2 | IMPLEMENTED | `ProfileService.java`, `M/profile/hometown-screen.tsx`, `profile-header.tsx` | `ProfileEditIT`, `ProvinceSeedIT`, `hometown-screen.test.tsx`, `phase6-account-settings.mjs` | Device QA: P2-06, P5-09. |
| HMT-3 | PARTIAL | `mobile/src/ui/components/badge-art/badge-art.tsx`, `provinces.ts` | `badge-art.test.tsx`, `ProvinceSeedIT` | Each province has its own artwork key and a distinct plate (monogram and plate code), but the ornament is one of four shared patterns, not drawn from the province's own symbols. Generated artwork by D-011 and D-075; the owner can supply province art (H-011). Section 7. |
| HMT-4 | IMPLEMENTED | `ProfileService.java` | `BadgesIT`, `ProfileEditIT` | No check-in, points or notification. |
| HMT-5 | IMPLEMENTED | `user_profile.hometown_province` | `ProfileEditIT` | One hometown, replaceable. |
| HMT-6 | IMPLEMENTED | `BadgeCatalog.java` (hometown outside the 50) | `BadgesIT` | |
| HMT-7 | IMPLEMENTED | `ProfileService.java`, `M/profile/use-own-profile.ts` | `ProfileEditIT`, `phase6-account-settings.mjs` | Stored on the server, so it follows the account. |
| CHL-1 | IMPLEMENTED | `B/gamification/ChallengeDefinition.java`, `ChallengeQueries.java`, `M/challenges/challenge-card.tsx` | `ChallengesIT` | The card shows the month and the time left. |
| CHL-2 | IMPLEMENTED | `V15__challenges.sql` (seed), `ChallengeEngine.java` | `ChallengesIT` | 3 check-ins between 21:00 and 06:00. |
| CHL-3 | IMPLEMENTED | same | same | 5 check-ins between 06:00 and 18:00. |
| CHL-4 | IMPLEMENTED | same | `ChallengesIT` | |
| CHL-5 | IMPLEMENTED | `ChallengeEngine.java` (`CONSECUTIVE_DAYS`) | `ChallengesIT` | |
| CHL-6 | IMPLEMENTED | `ChallengeEngine.java` (`BADGES_EARNED`) | `ChallengesIT` | |
| CHL-7 | IMPLEMENTED | `V15__challenges.sql` (12 templates) | `ChallengesIT` | |
| CHL-8 | IMPLEMENTED | `ChallengeQueries.java`, `M/challenges/challenges-screen.tsx` | `ChallengesIT`, `challenges-screen.test.tsx` | |
| CHL-9 | IMPLEMENTED | `challenge-card.tsx` (progress bar, "x / y") | `challenges-screen.test.tsx` | Device QA: P5-10. |
| CHL-10 | IMPLEMENTED | `B/gamification/CheckInChallengeListener.java` | `ChallengesIT`, `phase5-gamification.mjs` | |
| CHL-11 | IMPLEMENTED | `ChallengeEngine.java`, `M/challenges/use-challenge-celebrations.ts` | `ChallengesIT`, `challenge-celebrations.test.tsx` | Completed once, celebrated once (D-079). Device QA: P5-08, P5-10. |
| CHL-12 | IMPLEMENTED | `ChallengeQueries.java` (read-time expiry, D-082) | `ChallengesIT` | |
| LDB-1 | IMPLEMENTED | `B/gamification/LeaderboardService.java`, `M/leaderboard/` | `LeaderboardIT`, `leaderboard-screen.test.tsx`, `phase5-gamification.mjs` | |
| LDB-2 | IMPLEMENTED | `LeaderboardService.java`, `M/leaderboard/leaderboard-view.ts` | `LeaderboardIT`, `leaderboard-screen.test.tsx` | In-screen controls (D-081). |
| LDB-3 | IMPLEMENTED | `LeaderboardRepository.java` | `LeaderboardIT`, `phase5-gamification.mjs` | |
| LDB-4 | IMPLEMENTED | `M/leaderboard/leaderboard-row.tsx` | `leaderboard-screen.test.tsx`, `LeaderboardIT` | |
| LDB-5 | IMPLEMENTED | `M/leaderboard/leaderboard-screen.tsx`, `mobile/src/ui/components/rank-medal.tsx` | `leaderboard-screen.test.tsx` | Device QA: P5-11. |
| LDB-6 | IMPLEMENTED | `LeaderboardService.java` (viewer entry), pinned row | `LeaderboardIT`, `leaderboard-screen.test.tsx` | Device QA: P5-11. |
| LDB-7 | IMPLEMENTED | `LeaderboardRepository.java` (points, earlier change, user id) | `LeaderboardIT`, `LeaderboardEdgesTest`, `phase10-time-travel.mjs` | |
| MCH-1 | IMPLEMENTED | `B/gamification/MonthlyClose.java`, `MonthlyCloseJob.java` | `MonthlyCloseIT`, `phase10-time-travel.mjs` | |
| MCH-2 | IMPLEMENTED | `MonthlyClose.java`, `BadgeEngine.grantMonthlyWinner` | `MonthlyCloseIT`, `phase10-time-travel.mjs` | |
| MCH-3 | IMPLEMENTED | `MonthlyClose.java`, `V14__badges.sql` | `MonthlyCloseIT`, `BadgesIT` | |
| MCH-4 | IMPLEMENTED | `earned_badge` unique per month, `M/badges/overview-badges.tsx` | `BadgesIT`, `profile-screen.test.tsx` | Device QA: P5-09. |
| MCH-5 | IMPLEMENTED | `user_monthly_points` keyed by month | `MonthlyCloseIT`, `PointsIT`, `phase10-time-travel.mjs` | |
| MCH-6 | IMPLEMENTED | `V16__leaderboard.sql`, `LeaderboardArchive.java`, `adminMonthlyLeaderboard` | `MonthlyCloseIT`, `AdminModerationIT`, `phase8-admin.mjs` | Admin-only archive (D-074). |
| MCH-7 | IMPLEMENTED | `MonthlyCloseJob.java`, `monthly_close` marker | `MonthlyCloseIT`, `CheckInMonthlyCloseRaceIT`, `phase10-time-travel.mjs` | |
| NTF-1 | IMPLEMENTED | `B/notification/NotificationService.java`, `M/notifications/notifications-screen.tsx` | `NotificationsIT`, `notifications-screen.test.tsx` | |
| NTF-2 | IMPLEMENTED | `NotificationListeners.java`, `NotificationDirectory.java` | `NotificationsIT`, `BadgesIT`, `ChallengesIT`, `MonthlyCloseIT`, `phase4-social.mjs` | All eight types. |
| NTF-3 | IMPLEMENTED | `M/notifications/notification-row.tsx` | `notifications-screen.test.tsx` | Device QA: P4-09. |
| NTF-4 | IMPLEMENTED | `M/notifications/notification-model.ts` | `notification-model.test.ts`, `notifications-screen.test.tsx` | Device QA: P5-10, P6-03. |
| NTF-5 | IMPLEMENTED | `M/notifications/notification-bell.tsx`, `use-unread-count.ts` | `notifications-screen.test.tsx` | |
| NTF-6 | IMPLEMENTED | `NotificationService.java`, `notifications-screen.tsx` | `NotificationsIT`, `notifications-screen.test.tsx`, `phase4-social.mjs` | |
| NTF-7 | IMPLEMENTED | `B/notification/ExpoPushSender.java`, `PushReceiptJob.java`, `M/notifications/push-registration.ts` | `PushIT`, `PushReceiptIT`, `ExpoPushSenderTest`, `push-registration.test.ts` | The live Expo service was never called. Device QA: P4-09; needs H-003, H-004, H-005. |
| STA-1 | IMPLEMENTED | `B/gamification/StatisticsService.java`, `M/statistics/statistics-screen.tsx` | `StatisticsIT`, `StatisticsIndexIT`, `statistics-screen.test.tsx`, `phase5-gamification.mjs` | |
| STA-2 | IMPLEMENTED | same | `StatisticsIT`, `phase5-gamification.mjs` | |
| STA-3 | IMPLEMENTED | `StatisticsService.java`, `M/statistics/province-grid.tsx` | `StatisticsIT`, `statistics-screen.test.tsx` | Device QA: P5-09. |
| SET-1 | PARTIAL | `M/settings/settings-home-screen.tsx`, `account-screens.tsx`, `info-screens.tsx`, `B/profile/StaticPages.java` | `account-screens.test.tsx`, `preference-screens.test.tsx`, `info-screens.test.tsx`, `phase6-account-settings.mjs` | All 13 entries exist and work, but the account information screen is read-only, so the email address cannot be changed. Names and username change in Edit profile. The email is the account's identity anchor in this version (D-092; section 7). The help, privacy and terms texts are placeholders until H-009. |
| SET-2 | IMPLEMENTED | `B/profile/`, `B/notification/` | `SettingsIT`, `NotificationsIT`, `preference-screens.test.tsx` | A disabled type creates no notification and no push. |
| SET-3 | IMPLEMENTED | `M/settings/account-screens.tsx`, `B/identity/AuthService.java` | `AccountErasureIT`, `account-screens.test.tsx` | Device QA: P2-06. |
| ABU-1 | IMPLEMENTED | `B/checkin/CheckInChecks.java`, `B/common/geo/` | `CheckInCreateIT`, `CheckInChecksTest`, `GeoDistanceTest` | |
| ABU-2 | IMPLEMENTED | `V19__category_radius_class.sql`, `B/place/EffectiveRadius.java`, `PlaceDirectory.java` | `EffectiveRadiusTest`, `PlaceDirectoryIT`, `PlaceSeedIT`, `CheckInCreateIT` (both radius settings) | Per place type: each category's radius class follows `checkin.defaultRadiusMeters` or `checkin.wideAreaRadiusMeters` at runtime; per place: an override (P6-07, D-092). |
| ABU-3 | IMPLEMENTED | `B/checkin/CheckInChecks.java`, `CheckInService.java` | `CheckInCreateIT` | Saved, earns nothing. |
| ABU-4 | IMPLEMENTED | `B/checkin/CheckInService.java` (`clientRequestId`), `PointLedger.java` | `CheckInCreateIT`, `CheckInConcurrencyIT`, `PointLedgerConcurrencyIT` | |
| ABU-5 | IMPLEMENTED | `B/checkin/CheckInChecks.java` | `CheckInCreateIT`, `CheckInChecksTest` | Best effort (D-060). |
| ABU-6 | IMPLEMENTED | `B/checkin/CheckInService.java` (injected clock) | `CheckInCreateIT` | No client timestamp (BR-1.8). |
| ABU-7 | IMPLEMENTED | `B/gamification/PointLedger.java`, `CheckInPointsListener.java` | `PointsIT`, `no-rule-values.test.ts` | |
| ABU-8 | IMPLEMENTED | `B/gamification/`, `B/admin/` | `PointsIT`, `AdminAuthorizationIT` | |
| ABU-9 | IMPLEMENTED | `B/gamification/BadgeEngine.java`, `ChallengeEngine.java` | `BadgesIT`, `ChallengesIT`, `AdminBadgesIT` | |
| ABU-10 | IMPLEMENTED | `B/checkin/CheckInChecks.java` (`isMocked`) | `CheckInCreateIT` | Accepted risk. Device QA: P3-04. |
| MOD-1 | IMPLEMENTED | `B/social/`, `B/moderation/`, `B/feed/CommentService.java`, `M/safety/` | `BlockIT`, `ReportIT`, `CommentsIT`, `FollowRateLimitIT`, `report-screen.test.tsx`, `block-screen.test.tsx` | Device QA: P4-10. |
| MOD-2 | IMPLEMENTED | `B/social/VisibilityPolicy.java` | `BlockIT`, `VisibilityMatrixIT`, `block-cache.test.ts` | Both directions. |
| MOD-3 | IMPLEMENTED | `B/social/VisibilityPolicy.java`, `B/media/` | `VisibilityMatrixIT`, `PrivacyEnumerationIT`, `MediaDownloadIT`, `phase4-social.mjs` | The count hint is an accepted residual (D-066, D-088). |
| MOD-4 | IMPLEMENTED | `B/checkin/CheckInViews.java` | `CheckInCreateIT`, `PrivacyEnumerationIT` | The device position is never exposed. |
| DATA-1 | IMPLEMENTED | `backend/`, migrations V1 onward | every `*IT` on PostgreSQL, `api-smoke.sh` | |
| DATA-2 | IMPLEMENTED | `backend/src/main/resources/db/migration/` | `SchemaMappingTest`, `AccountErasureIT` | All twenty models exist. |
| DATA-3 | IMPLEMENTED | `B/common/security/`, `B/social/VisibilityPolicy.java` | `AuthorizationIT`, `VisibilityMatrixIT`, `AdminAuthorizationIT` | Deny by default (D-034). |
| TECH-1 | IMPLEMENTED | `mobile/src/lib/storage/` | `token-store.test.ts`, `recent-searches.test.tsx` | D-031. |
| TECH-2 | IMPLEMENTED | `mobile/src/lib/storage/token-store.ts`, `B/identity/AuthService.java` | `token-store.test.ts`, `SessionIT`, `session-source.test.ts` | Device QA: P1-04, P2-03. |
| TECH-3 | IMPLEMENTED | `B/identity/AuthService.java` | `RegistrationIT` | |
| TECH-4 | IMPLEMENTED | `application*.yml`, `infra/prod.env.example`, `B/common/config/` | `SecretsNotLeakedIT`, `TokenSecretStartupTest`, `ProductionGuardTest`, `DevAdminPasswordGuardIT` | No real secret exists. The dev profile's throwaway token key and admin password are labelled local-only and refused on a LAN bind and in `prod` (D-088, D-091). |
| ADM-1 | IMPLEMENTED | `B/admin/AdminController.java`, `B/identity/AccountAdmin.java` | `AdminUsersIT`, `AdminAuthorizationIT`, `phase8-admin.mjs` | |
| ADM-2 | IMPLEMENTED | `B/gamification/BadgeAdmin.java` | `AdminBadgesIT`, `AdminAuditIT` | |
| ADM-3 | IMPLEMENTED | `ChallengeAdmin.java`, `ChallengeInstanceService.java` | `AdminChallengesIT`, `phase10-time-travel.mjs` | |
| ADM-4 | IMPLEMENTED | `PointRuleAdmin.java` | `AdminConfigIT`, `phase8-admin.mjs` | Never retroactive. |
| ADM-5 | IMPLEMENTED | `B/place/PlaceAdmin.java` | `AdminPlaceIT`, `AdminPlaceRemoteIT` | |
| ADM-6 | IMPLEMENTED | `B/moderation/ReportAdmin.java`, `adminRemoveContent` | `AdminModerationIT`, `phase8-admin.mjs` | |
| ADM-7 | IMPLEMENTED | `adminMonthlyLeaderboard` | `AdminModerationIT`, `phase8-admin.mjs`, `phase10-time-travel.mjs` | |
| ADM-8 | IMPLEMENTED | `adminUsageStats` | `AdminStatsIT`, `phase8-admin.mjs` | |
| ADM-9 | IMPLEMENTED | `BadgeAdmin.java`, `ChallengeAdmin.java`, `docs/ops/ADMIN_API.md` §5 | `AdminBadgesIT`, `AdminChallengesIT`, `phase10-time-travel.mjs` | Takes effect in the running application; the app has fallback art for new badges (D-075). |
| QLT-1 | IMPLEMENTED | `mobile/src` (placeholders removed, D-087) | the accessibility source scan, `route-map.test.tsx` | |
| QLT-2 | IMPLEMENTED | `mobile/src/lib/routes.ts`, `M/shell/` | `route-map.test.tsx`, `app-navigation.test.tsx` | |
| QLT-3 | IMPLEMENTED | server state, `token-store.ts` | `session-source.test.ts`, `phase2-identity-profile.mjs` | Device QA: P2-03. |
| QLT-4 | IMPLEMENTED | `M/system/connectivity-banner.tsx`, `mobile/src/lib/connectivity/` | `connectivity-and-boundary.test.tsx` | D-045. Device QA: P1-04. |
| QLT-5 | IMPLEMENTED | `clientRequestId`, `M/social/like-controller.ts`, `mobile/src/lib/api/` | `CheckInCreateIT`, `LikesIT`, `check-in-flow.test.tsx`, `like-button.test.tsx` | Device QA: P3-04. |
| QLT-6 | IMPLEMENTED | `mobile/src/ui/components/skeleton.tsx`, `M/system/data-state.tsx` | screen loading tests | Device QA: P1-02. |
| QLT-7 | IMPLEMENTED | `mobile/src/ui/components/empty-state.tsx` | screen empty-state tests | |
| QLT-8 | IMPLEMENTED | `mobile/src/lib/media/image-service.ts`, `B/media/ImageProcessor.java` | `image-service.test.ts`, `ImageProcessorTest`, `MediaUploadIT` | Device QA: P1-04, P3-04. |
| QLT-9 | IMPLEMENTED | connections, `M/system/use-load-more.ts` | `PageBoundsIT`, `home-screen.test.tsx`, `follow-lists.test.tsx` | |
| QLT-10 | IMPLEMENTED | `B/social/VisibilityPolicy.java`, `isContentHidden` handling | `VisibilityMatrixIT`, `PrivacySwitchIT`, `PrivacyEnumerationIT`, `user-profile-screen.test.tsx` | |
| QLT-11 | IMPLEMENTED | `mobile/src/ui/` (flexible layouts, font scale cap 1.6) | component and screen tests | Device QA: small and large screens. |
| QLT-12 | IMPLEMENTED | module layout in `backend/` and `mobile/src/features/` | the lint rules, the gate | |
| QLT-13 | IMPLEMENTED | — | `PointsIT`, `BadgesIT`, `ChallengesIT`, `FollowIT`, `VisibilityMatrixIT`, `PrivacyEnumerationIT` | TESTING §3 is covered by named tests. |
| DLV-1 | IMPLEMENTED | `docs/plan/ROADMAP.md`, `STATE.md`, the git history | the per-task gates | |
| DLV-2 | IMPLEMENTED | Phases 1 to 5 of the roadmap | `api-smoke.sh`, `phase9-mobile-documents.mjs` | |

## 7. Known issues and deferred work

No task is BLOCKED or SKIPPED. Every review finding of BLOCKER or MAJOR severity was fixed. What remains is listed below; the full list of limitations is ARCHITECTURE §10.

**Accepted findings of the security and privacy audit (P6-02, D-088)**
- **Follower counts can be higher than the visible list.** Counts include follows the viewer cannot see (blocked either way, suspended accounts), so a careful viewer can tell that a hidden follower exists (BR-12.5, D-066).
- **The admin API has no rate limit of its own.** Each request is still bounded by the GraphQL limits (10 root fields, pages of 50, depth 15, complexity 500).
- **Admin reads are not audited.** Only writes are audited (BR-20.4), although the user list shows email addresses.
- **Unverified registrations never expire.** They hold their email and username. The real owner can still recover the account with a password reset.
- **Internal-error logs can contain a database value.** An `INTERNAL_ERROR` log entry carries the full exception, and a constraint message can contain a key value such as an email. Tokens, passwords, codes and positions are never logged.
- **A push token moves when it is re-registered.** It belongs to the account that registered it last (by design; tokens cannot be guessed).
- **Password hashing has no concurrency cap.** Argon2 hashing is unbounded, so many addresses at once could load the server (D-050).
- **No dependency advisory check was possible without a network.** Run one when online (see the deployment guide).

**Requirements left PARTIAL by the final trace (section 6, D-092)**
- **PLC-1, place photos.** No place has a photo: there is no licensed imagery, and Google place photos are deliberately not requested (D-057). The designed category tile stands in. To add photos, see H-015.
- **SET-1, changing the email address.** Names and username change in Edit profile and the password in Settings, but the email address cannot be changed. It is the account's identity anchor in this version, and a safe change flow (a code to the new address, revoking other sessions) is a feature of its own.
- **HMT-3, province badge artwork.** Each of the 81 provinces has its own generated plate (its plate code and monogram), but the ornament is one of four shared patterns, not drawn from the province's own symbols. Illustrated province art can replace it (H-011).

**Declined or deferred**
- **Place badge rows always look earned.** `Place.obtainableBadges` carries no viewer state, so on the place screen the badge rows keep the earned look. Fixing it needs a contract addition (D-078, D-087).
- **Limits are per instance.** The rate limiter and its counters live in memory per backend instance (D-022). Several instances need a shared store (deployment guide, scaling).

**Limitations by design** (ARCHITECTURE §10 has the full list)
- **One time zone.** Every day and month rule uses `Europe/Istanbul` (BR-1.1), also for check-ins abroad.
- **No live updates.** There is no real-time channel; data refreshes on focus, pull-to-refresh and push.
- **Live services were never called.** The Google Places adapter and the Expo push service were never called with real credentials; they are tested against documented shapes and fakes.
- **Winners appear a few minutes late.** The monthly close runs every 10 minutes after a 5-minute grace, so a month's winners appear up to about 15 minutes after midnight (D-083).
- **The mobile gate needs the network for one check.** The `expo-doctor` config-schema check calls the Expo API, so a network timeout fails `VERIFY-MOBILE` until it is rerun. This happened twice in this run, and both reruns passed.

## 8. Decisions worth reviewing

The entries the owner is most likely to have an opinion about (all in `docs/plan/DECISIONS.md`):

| Topic | Decision | Why it matters |
|---|---|---|
| App identity | D-008 | Display name, package and bundle identifiers cannot change after a store release (H-010). |
| Visual direction | D-040, D-041 | The "Çini" direction, light theme only, typography and icon set. |
| Business-rule defaults | D-012, BR-2 (Min and Max added in D-086) | Radii, cooldowns, rate limits, page sizes. All are editable at runtime through the admin API. |
| Points and badges | SEED_CATALOG §2–§5, D-011, D-075, D-080 | Point amounts, the 50 badges, generated artwork. Flagged check-ins earn no place badges. |
| Landmark positions | D-057 | Some catalog coordinates were corrected against public sources. |
| Leaderboards | D-074, D-083 | Dense ranks over the rows the viewer can see. Late awards for a closed month reach only the total. |
| Statistics | D-084 | Statistics count every check-in, including non-scoring ones, like the profile counters. |
| Admin rules | D-086 | Badge counters cover the active collection. Edited Google places freeze only the edited fields. An admin cannot be suspended. |
| Abuse limits | D-050, D-088 | Login, code and follow limits (60 follows an hour). Accepted residual risks. |
| Places provider | D-017, D-057, H-014 | Google place data is kept within the provider's 30-day rule. Please confirm the reading (H-014). |
| Stack choices | D-019, D-020, D-027, D-029 | Java 25, PostgreSQL 18, Apollo Client 4, FlashList. |
| Development clock | D-089 | A dev-only clock control used by the end-to-end smoke. Never activate `dev` in production. |

## 9. Suggested next steps

1. **Device QA.** Run the app on a phone with the guide in `docs/ops/MOBILE_RUN.md` and work through the checklist in section 4. Report what feels wrong; that list is the next task list.
2. **Credentials.** Supply the items in section 3, in order of value:
   - the Maps keys (the map screens cannot be seen without them);
   - SMTP (real verification emails);
   - the Places key;
   - push credentials;
   - the photo bucket;
   - the production secrets.
3. **Production adapters.** Switch on each one as `docs/ops/DEPLOYMENT.md` describes, and run its verification check.
4. **Legal texts and app identity.** Provide the final privacy and terms texts (H-009) and confirm the identifiers (H-010) before any store build.
5. **A dependency advisory audit** once a network is available.
6. **Later product work:**
   - an admin web panel over the existing admin API (D-009);
   - an email change flow (SET-1);
   - place photos (PLC-1, H-015) and illustrated province badges (HMT-3, H-011);
   - viewer state for place badges (section 7);
   - a shared rate-limit store before running more than one backend instance;
   - store preparation (H-003, H-005, D-016).
