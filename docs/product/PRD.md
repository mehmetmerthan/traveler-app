# Gezgin (Traveler) — Product Requirements (PRD)

> **Status: FROZEN.** This is the owner's specification, translated from Turkish and normalized.
> Agents must not edit this file. If a requirement is impossible, ambiguous or contradictory,
> record the interpretation in `docs/plan/DECISIONS.md` and continue.
>
> Requirement IDs (`AUTH-1`, `CHK-11`, ...) are stable. Reference them in task briefs, tests and commits.
> Exact numbers, formulas and edge cases live in `BUSINESS_RULES.md`; seed content lives in `SEED_CATALOG.md`.

---

## 0. Owner overrides and scope notes

These override anything else in this document.

- **OVR-1 Visual identity is not prescribed.** The original spec contained a color palette and
  styling notes. The owner withdrew them. The team designs the whole visual identity
  (see `docs/architecture/DESIGN_SYSTEM.md`). What remains binding: the app must look
  professional, be modular, be visually consistent, and have one coherent theme.
- **OVR-2 Screens and content are at the team's discretion.** Screen layouts and the exact
  content of each screen may be designed freely as long as every functional requirement
  below is reachable and usable.
- **OVR-3 No AWS.** No AWS service or AWS SDK may be used.
- **OVR-4 Technology choices are delegated** to the team inside the fixed constraints in
  `docs/architecture/CONSTRAINTS.md`.
- **OVR-5 Admin web panel is out of scope for this run.** The admin *API* is in scope (§30).
- **OVR-6 Everything marked "(extension)" is in scope.**
- **OVR-7 No device access.** The team cannot run the app on a phone or emulator during
  this run. The owner performs visual QA at the end.

---

## 1. Purpose and concept

Gezgin is a social travel app. Users record the places they visit (check-ins), share them
with friends, discover new places, and earn points and badges for their visits. It combines
Swarm-style check-ins, social media features and gamification.

Goals:

- **G-1** Users record the places they visit.
- **G-2** Users build their own travel history.
- **G-3** Users discover new cities and tourist places.
- **G-4** Visiting historical and cultural sites is encouraged.
- **G-5** Users interact with friends.
- **G-6** Points, badges, challenges and leaderboards create friendly competition.
- **G-7** Users see the places they visited on a personal map.

Platform and market:

- **PLAT-1** The app runs on both iOS and Android.
- **PLAT-2** The first market is Turkey; the foundation must be suitable for international use.

## 2. Experience principles

- **UX-1** Modern, minimal, uncluttered, travel-themed. Core actions take as few steps as possible.
- **UX-2** Check-in cards, profile screens, badges and leaderboard screens share one design language.
- **UX-3** Celebration animation with confetti when a badge is earned, a challenge is completed
  or a major achievement is reached.
- **UX-4** Default language is Turkish. The app is built for multiple languages; Turkish and
  English ship in this run.
- **UX-5** See OVR-1: palette, typography and component styling are the team's decision.

## 3. Navigation

- **NAV-1** Bottom navigation with five sections: Home, Explore, Check-in, Leaderboard, Profile.
- **NAV-2** The Check-in action sits in the center and is more prominent than the other items.
- **NAV-3** Notifications are reachable from the top-right of Home.
- **NAV-4** The Challenges screen is reachable from Home or Profile.

## 4. Registration and sign-in

- **AUTH-1** Registration collects: first and last name, username, email, password, password confirmation.
- **AUTH-2** Username is unique. Email is unique. Duplicate accounts are impossible.
- **AUTH-3** Email verification happens after registration.
- **AUTH-4** Supported operations: register, sign in, verify email, forgot password, reset
  password, stay signed in, sign out, delete account.
- **AUTH-5** A user profile is created automatically, exactly once, for every new user.
- **AUTH-6** Initial values are zero: points, follower count, following count, check-in count, earned badge count.

## 5. First use and permissions

- **PERM-1** New users may see a short intro explaining the main features.
- **PERM-2** Permissions requested when needed: location, camera, photo library, notifications.
- **PERM-3** Location permission is required to check in. Without it, every other feature still works.
- **PERM-4** When a permission is denied, the user sees an explanatory message.

## 6. Home — social feed

- **FEED-1** Home shows the check-ins of people the user follows, newest first.
- **FEED-2** Each check-in card shows: author avatar, author name, username, place, city of the
  place, date and time, caption, photos, like count, comment count, like button, comment button.
- **FEED-3** Tapping the author's name or avatar opens their profile.
- **FEED-4** Tapping the place name opens the place detail screen.
- **FEED-5** Multiple photos are browsed by swiping left and right.
- **FEED-6** Tapping a photo opens it full screen with zoom.
- **FEED-7** Pull down to refresh.
- **FEED-8** Users who follow nobody see guidance to discover people.

## 7. Check-in

The check-in is the core feature. A user who is physically at a place records the visit.

### 7.1 Location

- **CHK-1** Opening the check-in screen reads the device GPS position.
- **CHK-2** Nearby places are listed with: name, category, distance from the user, address or city.
- **CHK-3** Default order is nearest first.

### 7.2 Place categories

- **CAT-1** Categories: historical buildings; museums; ancient cities; monuments; mosques and
  places of worship; natural beauty spots; parks; restaurants; cafes; shopping malls;
  universities; hotels; airports; train stations; tourist areas; other.

### 7.3 Place search

- **CHK-4** The user can search nearby places by name.
- **CHK-5** Place search is integrated with a map and place provider (Google, see CONSTRAINTS).
- **CHK-6** Every place has a unique identity. The same place must not be created repeatedly under different names.

### 7.4 Creating a check-in

- **CHK-7** After selecting a place the compose screen shows: place name, location info,
  caption field, photo area, open-camera button, pick-from-gallery button, share button.
- **CHK-8** Caption and photos are optional.
- **CHK-9** At most 5 photos per check-in.
- **CHK-10** Before sharing, photos can be previewed, replaced or removed.

### 7.5 What happens on check-in

- **CHK-11** The system automatically:
  1. saves the check-in;
  2. uploads photos, if any;
  3. updates the user's check-in count;
  4. increases the unique-places count if the place is visited for the first time;
  5. updates the user's total points;
  6. updates the user's monthly points;
  7. checks whether any badge is earned;
  8. updates progress of active challenges;
  9. adds the place to the user's personal map;
  10. shows the check-in in the Home feed of authorized users;
  11. shows a success notice to the user.
- **CHK-12** The points earned are shown on success.
- **CHK-13** If a badge was earned or a challenge completed, a special animation is shown.

### 7.6 Editing and deleting

- **CHK-14** Users can edit the caption and photos of their own check-ins.
- **CHK-15** Users can delete their own check-ins.
- **CHK-16** Users cannot edit or delete other users' check-ins.
- **CHK-17** When a check-in is deleted, related points, challenge progress and badge records
  are updated consistently (rules: BUSINESS_RULES BR-6).

## 8. Likes

- **LIKE-1** Users can like check-ins they are allowed to see.
- **LIKE-2** Liking creates a like record, increases the count, notifies the check-in owner, and changes the button state.
- **LIKE-3** Pressing again removes the like.
- **LIKE-4** A user cannot like the same check-in more than once.
- **LIKE-5** The list of users who liked a check-in is viewable.
- **LIKE-6** Liking one's own check-in sends no notification.

## 9. Comments

- **CMT-1** Users can comment on check-ins.
- **CMT-2** Each comment shows: author avatar, username, text, date.
- **CMT-3** The check-in owner is notified of a new comment.
- **CMT-4** Users can delete their own comments.
- **CMT-5** The check-in owner can remove inappropriate comments on their own check-in.
- **CMT-6** Empty comments cannot be sent.
- **CMT-7** The comment system resists spam and abuse.

## 10. Explore and search

- **EXP-1** Explore helps users find new places and new people.
- **EXP-2** Search results are grouped: Users, Places, Cities.
- **EXP-3** Users are searchable by first name, last name or username. Results show avatar, name, username and follow status.
- **EXP-4** Users can inspect places before visiting them.
- **EXP-5** Nearby places, popular places and badge-granting places appear as separate sections.
- **EXP-6** (extension) Selecting a city shows its historical buildings, tourist spots and badge-granting places.
- **EXP-7** Viewing a place in Explore never counts as a visit. Check-in requires separate location verification.

## 11. Place detail

- **PLC-1** Every place has a detail screen showing: name, photo, address, city and country,
  category, position on a map, whether the user has visited before, the user's total visits,
  any badge obtainable there, check-ins the viewer is allowed to see, and a check-in button.
- **PLC-2** If a place grants a badge, this is shown prominently.

## 12. Own profile

- **PRF-1** Profile shows: cover photo, avatar, first and last name, username, bio, hometown
  badge, follower count, following count, unique places visited, total points, edit-profile button.
- **PRF-2** The profile has two tabs: Overview and Check-ins.
- **PRF-3** Overview shows: earned badges, overall badge progress, hometown badge, map of
  visited places, core travel statistics, special achievements.
- **PRF-4** Check-ins shows all the user's check-ins in date order — a personal travel journal.
- **PRF-5** Editable: avatar, cover photo, first and last name, username, bio, hometown, privacy setting.
- **PRF-6** Social media links can be added to the profile.
- **PRF-7** Changing the username checks uniqueness.

## 13. Other users' profiles

- **OPR-1** Own profile and another user's profile have different capabilities.
- **OPR-2** Another user's profile shows, subject to privacy: avatar, cover photo, username,
  bio, hometown badge, follower and following counts, places visited, total points, earned
  badges, check-in history, visit map.
- **OPR-3** Instead of the edit button, one of these is shown by follow state: Follow, Following, Request Sent.

## 14. Follow system

- **FLW-1** One-directional follow, like Instagram. Following is not mutual by default.
- **FLW-2** Users can: follow, unfollow, view their followers, view who they follow, accept or
  reject incoming follow requests, cancel their own pending requests.
- **FLW-3** A user cannot follow themselves.
- **FLW-4** No duplicate follow records between the same two users.
- **FLW-5** Follower and following counts update dynamically.

## 15. Private and public accounts

- **PRV-1** Each user chooses whether the profile is public or private.
- **PRV-2** Public: can be followed directly; profile info, check-in history, badges and visit map are viewable.
- **PRV-3** Private: following requires a request; private content is hidden until approval;
  limited basic profile info may be shown; check-in history, badges and personal map are visible only to approved followers.
- **PRV-4** Privacy is enforced in the backend, not only in the mobile UI.
- **PRV-5** Unauthorized users cannot reach private content by calling the API directly.

## 16. Personal visit map

- **MAP-1** The user's check-ins are marked on a map.
- **MAP-2** The map can show: visited places, visited cities, visited countries, place markers, place name, visit date.
- **MAP-3** Tapping a marker shows the place and check-in details.
- **MAP-4** A place visited several times shows one marker; its detail lists all visits.
- **MAP-5** The map zooms in and out.
- **MAP-6** Nearby markers are clustered when needed.
- **MAP-7** The map grows automatically as the user checks in.
- **MAP-8** The app does not track location continuously. The map is based on completed check-ins only.

## 17. Points

- **PTS-1** Points are earned for: checking in, visiting a new place, a check-in with photo,
  visiting a new city, earning a badge, completing a challenge.
- **PTS-2** Suggested starting values:

  | Action | Points |
  |---|---:|
  | Regular check-in | 10 |
  | First visit to a place | +15 |
  | Check-in with photo | +5 |
  | First visit to a city | +50 |
  | First visit to a country | +100 |
  | Standard badge earned | +50 |
  | Special badge earned | +100 |
  | Challenge completed | varies by challenge |

- **PTS-3** Point values are changeable from the backend; they are never hard-coded in the app.
- **PTS-4** Total points and monthly points are tracked separately.
- **PTS-5** Every award creates a point-history record.
- **PTS-6** Repeated API requests for the same action must not award points more than once.

## 18. Badges

- **BDG-1** Badges are a central gamification feature. The main collection starts with 50 badges.
- **BDG-2** Badges are earned by visiting specific places or reaching specific achievements.
- **BDG-3** Each badge has: unique id, name, image, description, category, earning condition,
  points granted, related place id if any.
- **BDG-4** Historical and tourist place badges are earned by a valid check-in at that place,
  automatically. Examples: Topkapı Palace, Göbeklitepe, Ephesus, Anıtkabir, Hagia Sophia, Galata
  Tower, Cappadocia, Pamukkale, Sümela Monastery, Mount Nemrut, Troy.
- **BDG-5** City badges are earned by visiting specific cities (first valid check-in in the
  city). Examples: Ankara, İstanbul, İzmir, Antalya, Bursa, Konya, Trabzon.
- **BDG-6** (extension) Achievement badges for counts and in-app achievements. Examples: First
  Step (first check-in); New Traveler (10 different places); Experienced Traveler (50); Master
  Traveler (100); City Explorer (5 different cities); Turkey Explorer (all 81 provinces); World
  Traveler (a number of countries); Night Traveler (a number of night check-ins); Photographer
  (a number of check-ins with photo).
- **BDG-7** The collection screen shows earned and unearned badges. Earned are in color;
  unearned are grey or locked. The top shows collection progress, e.g. "12 / 50 badges earned".
- **BDG-8** Tapping a badge shows: name, description, earning condition, date earned, progress, related place if any.
- **BDG-9** A badge can be earned only once. Re-earning for unlimited points is impossible.

## 19. Hometown badge

- **HMT-1** The hometown badge is a separate system from visit badges.
- **HMT-2** The user selects one of Turkey's 81 provinces as hometown; that province's badge shows on the profile.
- **HMT-3** Each province has its own badge artwork, inspired by its symbols, history or culture.
- **HMT-4** No check-in is required to hold a hometown badge.
- **HMT-5** A user holds exactly one hometown badge at a time.
- **HMT-6** Hometown badges are not part of the 50-badge collection.
- **HMT-7** The hometown choice is stored on the server and survives sign-in from other devices.

## 20. Challenges

- **CHL-1** Each challenge has: name, description, completion condition, start date, end date,
  points granted, reward badge if any, progress.
- **CHL-2** Night Traveler: check in during night hours. Suggested: 3 valid check-ins between 21:00 and 06:00.
- **CHL-3** Day Traveler: check in during day hours. Suggested: 5 valid check-ins between 06:00 and 18:00.
- **CHL-4** Photo Check-in: suggested 5 check-ins with photo.
- **CHL-5** 3-Day Marathon: at least one valid check-in on 3 consecutive calendar days. Three check-ins on one day do not complete it.
- **CHL-6** Badge Completion: suggested 3 new badges earned within the challenge period.
- **CHL-7** (extension) More challenges: Weekend Traveler, Museum Explorer, Historic Site
  Hunter, 7-Day Marathon, New Cities, Nature Explorer, 20 Check-ins in a Month.
- **CHL-8** The Challenges screen has three sections: Active, Completed, Past.
- **CHL-9** Each challenge card has a progress bar, e.g. "Night Traveler — 2/3 check-ins".
- **CHL-10** Progress updates automatically on check-in.
- **CHL-11** On completion, confetti is shown and the reward is granted exactly once.
- **CHL-12** When a challenge expires uncompleted, it moves to Past.

## 21. Leaderboard

- **LDB-1** A leaderboard ranks users by points.
- **LDB-2** Two filters: audience (Global, Friends) and period (This Month, All Time). They
  combine into four views.
- **LDB-3** "Friends" initially means the people the user follows, plus the user.
- **LDB-4** Each row shows: rank, avatar, username, points, special achievement badge if any.
- **LDB-5** The top three may be styled gold, silver, bronze.
- **LDB-6** Users always see their own rank even when not near the top.
- **LDB-7** Ties are resolved by one consistent rule.

## 22. Monthly championship

- **MCH-1** At the end of each calendar month the global monthly leaderboard is finalized.
- **MCH-2** The top user receives a special monthly champion badge.
- **MCH-3** (extension) The top three receive separate badges, e.g. "November 2026 Champion / Runner-up / Third".
- **MCH-4** These badges stay on the profile permanently.
- **MCH-5** A new month starts the monthly leaderboard from zero. Total points are never reset.
- **MCH-6** Past monthly results are stored.
- **MCH-7** Monthly rewards are distributed automatically by the backend, never more than once per month.

## 23. Notifications

- **NTF-1** A notification center exists.
- **NTF-2** Notifications are created for: new follower, new follow request, follow request
  accepted, check-in liked, check-in commented, badge earned, challenge completed, monthly championship won.
- **NTF-3** Each notification shows: actor avatar or type icon, description, date, read/unread state.
- **NTF-4** Tapping a notification opens the related profile, check-in, challenge or badge.
- **NTF-5** The unread count is shown on the notification icon.
- **NTF-6** "Mark all as read" exists.
- **NTF-7** In addition to in-app notifications, push notification infrastructure is set up.

## 24. Travel statistics (extension)

- **STA-1** A statistics section summarizes: total check-ins, unique places, cities visited,
  countries visited, total points, monthly points, badges earned, challenges completed, most
  visited place, most visited city, longest check-in streak, distribution of visited place categories.
- **STA-2** Total check-ins and unique places are different numbers (10 visits to one cafe = 10 check-ins, 1 unique place).
- **STA-3** Progress toward visiting all 81 provinces of Turkey may be shown.

## 25. Settings

- **SET-1** Settings contains: edit profile, update account info, change password, privacy
  settings, notification preferences, language, blocked users, help and support, send
  feedback, privacy policy, terms of use, sign out, delete account.
- **SET-2** Notification types can be turned on and off individually.
- **SET-3** Account deletion asks for confirmation first.

## 26. Preventing fake check-ins and point manipulation

- **ABU-1** The user must be within a set distance of the place to check in.
- **ABU-2** The check-in distance is configurable per place type.
- **ABU-3** Repeated check-ins at the same place within a short time earn no points.
- **ABU-4** The same API request never creates more than one award of points or badges.
- **ABU-5** Unrealistic location changes are detected on a best-effort basis.
- **ABU-6** Check-in time is determined by the server.
- **ABU-7** Points are computed in the backend, never on the device.
- **ABU-8** A user cannot change their own points through a direct API call.
- **ABU-9** Badge and challenge conditions are checked on the server.
- **ABU-10** GPS alone cannot fully prevent spoofed locations; this is accepted.

## 27. User safety and moderation

- **MOD-1** Available actions: block a user, report a user, report a check-in, report a comment, report a photo, spam control.
- **MOD-2** Blocked users cannot see each other's content and cannot send follow requests to each other.
- **MOD-3** Private account content, personal data and location history are protected from unauthorized access.
- **MOD-4** The live GPS position is never published to other users. Only check-ins the user chose to share are shown.

## 28. Backend and data

- **DATA-1** The app runs on a real backend and database. Static sample data is for development and tests only.
- **DATA-2** Required data models (names are indicative): User, Place, CheckIn, CheckInPhoto,
  Like, Comment, Badge, EarnedBadge, HometownBadge, Challenge, UserChallenge, UserFollow,
  FollowRequest, Notification, SocialLink, PointTransaction, MonthlyLeaderboard,
  MonthlyWinnerBadge, BlockedUser, Report. All needed relations exist.
- **DATA-3** Users can read, create, update and delete only what they are authorized for.

## 29. Technical notes from the original spec

The earlier version used React Native, Expo, AWS Amplify, Cognito, DynamoDB, AppSync, Lambda
and Google Maps. The owner replaced that stack (see CONSTRAINTS). These rules still apply:

- **TECH-1** On-device key-value storage is only for non-sensitive local preferences. Points,
  badges, check-ins and all durable data live in the backend.
- **TECH-2** Authentication data is stored with secure session handling.
- **TECH-3** Each user gets a profile record automatically and only once.
- **TECH-4** API keys, secrets and passwords never appear in source code.

## 30. Administration (extension)

Admin capabilities (delivered as an admin API in this run; a web panel comes later):

- **ADM-1** List users; suspend user accounts.
- **ADM-2** Create badges; change badge conditions.
- **ADM-3** Create challenges; set challenge periods.
- **ADM-4** Change point rules.
- **ADM-5** Edit place information.
- **ADM-6** Review reports; remove inappropriate content.
- **ADM-7** Inspect monthly leaderboards.
- **ADM-8** View usage statistics.
- **ADM-9** Adding a badge or challenge must not require a new mobile app release.

## 31. Performance and quality

The app must be fit for real use, not a visual prototype.

- **QLT-1** Every button performs a real action.
- **QLT-2** Screens are connected to each other.
- **QLT-3** Data survives closing the app.
- **QLT-4** A clear warning is shown when the internet connection is lost.
- **QLT-5** Failed operations can be retried safely.
- **QLT-6** Loading or skeleton states are shown while data loads.
- **QLT-7** Empty screens have explanatory empty states.
- **QLT-8** Photos are optimized before upload.
- **QLT-9** Long lists of users and check-ins are paginated.
- **QLT-10** Privacy preferences are honored on every screen.
- **QLT-11** The app works across different screen sizes.
- **QLT-12** Code is modular, readable and extensible.
- **QLT-13** Critical business rules are verified by automated tests — especially points,
  badge earning, challenge completion, follow requests and privacy checks.

## 32. Delivery approach

- **DLV-1** Do not build disconnected screens in one pass. Build connected modules step by step.
- **DLV-2** Original phase outline (the detailed plan is `docs/plan/ROADMAP.md`):
  1. Foundation: project setup, design system, navigation, backend setup, database models, registration and sign-in.
  2. Profile and check-in: profile, edit profile, location services, place search, creating check-ins, photo upload, check-in history, visit map.
  3. Social: home feed, likes, comments, follow system, follow requests, private accounts, user search, notifications.
  4. Gamification: points, badges, hometown badges, challenges, global leaderboard, friends leaderboard, monthly leaderboard, monthly championship.
