# Handoff

> **Status: LIVING — written by the Coordinator in task P6-07** (or earlier, if the run has to
> stop before the roadmap is finished). Until then this is a template. Write for the owner:
> plain language, exact commands, no assumptions about what they remember.

---

## 1. Summary

*(What was built, in one paragraph. Final status line from `bash scripts/status.sh`.
Date and the last commit id.)*

## 2. How to run it

*(Short, exact steps with commands: start local services, start the backend, start the
mobile app as a development build. Link to `docs/ops/LOCAL_DEV.md`, `docs/ops/MOBILE_RUN.md`
and `docs/ops/DEPLOYMENT.md` for detail.)*

## 3. What the owner must provide

*(Summary table of every OPEN item in `HUMAN_TODO.md`: what, why, where it goes.)*

## 4. Device QA checklist

Nothing in this project was run on a phone or emulator. Check each item on a device and
note what should change. *(Assemble from every DEVICE_QA_ITEMS list reported by mobile-dev,
grouped by flow. One line per check: where to go, what to do, what you should see.)*

- [ ] First launch, intro, registration, email code, sign in
- [ ] Permissions: location, camera, photos, notifications — allow and deny paths
- [ ] Check-in: nearby list, search, compose with photos, result and celebration
- [ ] Feed, likes, comments, photo viewer and zoom
- [ ] Profiles, follow, private account behavior, blocking, reporting
- [ ] Explore, search, place detail, city page
- [ ] Personal map: markers, clustering, marker details
- [ ] Badges, hometown, challenges, leaderboard, statistics
- [ ] Notifications and push
- [ ] Settings, language switch, sign out, delete account
- [ ] Small and large screens, larger system font size, reduce motion
- *(replace with the detailed list)*

### Collected during the run

*(Raw DEVICE_QA_ITEMS as each mobile task reports them; P6-07 regroups them by flow into
the list above.)*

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

## 5. Unverified areas

*(Everything from TESTING §5 with its current status: maps, places provider, push, real
email, cloud storage, native modules, store builds.)*

## 6. Requirement trace

*(Table produced in P6-07: one row per PRD requirement id — IMPLEMENTED / PARTIAL / NOT
DONE — where it is implemented, where it is tested, notes.)*

| Requirement | Status | Implementation | Tests | Notes |
|---|---|---|---|---|
| | | | | |

## 7. Known issues and deferred work

*(Open MINOR findings, BLOCKED or SKIPPED tasks with reasons, limitations from
ARCHITECTURE §10.)*

## 8. Decisions worth reviewing

*(The DECISIONS entries the owner is most likely to have an opinion about: design
direction, business-rule defaults, library choices with trade-offs.)*

## 9. Suggested next steps

*(For example: device QA round and fixes, credentials and production adapters, admin web
panel, store preparation.)*
