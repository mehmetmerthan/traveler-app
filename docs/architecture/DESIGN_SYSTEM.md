# Design System

> **Status: LIVING.** Sections 1–2 are the brief and are binding. Sections 3–11 are authored
> by the mobile developer in task **P1-01** (and extended by later tasks) using the
> `frontend-design` and Expo design skills. Once written, they are the single reference for
> every screen; any later change to a token or pattern is made here first, then in code.

---

## 1. Brief

**Product character.** Gezgin is a personal travel journal that is also a game played with
friends: check in where you are, collect badges for the places you reach, climb the board.
It should feel like something made by people who love travelling in Turkey — not like a
template.

**What the owner asked for.** Professional. Modular. Consistent. One coherent theme. The
owner explicitly leaves colors, typography, layout and component styling to the team and
will judge the result visually at the end.

**Binding requirements.**

- One theme expressed as design tokens. Every screen is built only from tokens and shared
  components (PRD UX-2).
- The five-tab navigation with a visually dominant central check-in action (NAV-1, NAV-2).
- Celebration moments with motion and confetti for badge earned, challenge completed and
  monthly win (UX-3, CHK-13, CHL-11).
- Check-in cards, profile, badges and leaderboard clearly belong to one family (UX-2).
- Minimal and uncluttered; the main actions need few steps (UX-1).
- Works on small and large phones (QLT-11); respects safe areas and system font scaling.
- Text contrast meets WCAG AA; touch targets are at least 44×44 pt; every interactive
  element has an accessibility label.
- Turkish text fits: allow for longer words and for the characters ç ğ ı İ ö ş ü in the chosen fonts.
- Motion respects the system "reduce motion" setting.

**Not allowed.** Hard-coded colors, font sizes or spacing in feature code; one-off
components that duplicate a shared one; copying another product's branding.

## 2. How to author this document

1. Load the `frontend-design` skill and the Expo design-system and UI skills before deciding anything.
2. Explore at least two distinct directions in a few sentences each; choose one; record the
   choice and the reason as a DECISIONS entry.
3. Fill sections 3–11 completely. No "TBD" may remain when P1-01 is done.
4. Implement the tokens in `mobile/src/ui/theme` so that this document and the code say the same thing.
5. Because nothing can be viewed on a device in this run, prefer robust, conventional layout
   techniques, and write down every visual assumption that the owner should check in
   `docs/plan/HANDOFF.md` (device QA checklist).

## 3. Concept and visual direction

*(P1-01: name of the direction, three to five guiding principles, what makes it recognizably Gezgin.)*

## 4. Color

*(P1-01: palette with roles — background layers, surface, primary, accent, text levels,
border, success, warning, danger, info, overlay; gold/silver/bronze for ranks; locked/disabled.
Semantic token names. Contrast table for each text/background pair. Light theme is
required. Decide whether a dark theme ships now; if not, tokens must still be semantic so it
can be added without touching feature code.)*

## 5. Typography

*(P1-01: font families and how they are loaded, type scale with sizes and line heights,
weights, usage rules, numerals for points and ranks, Turkish character coverage.)*

## 6. Spacing, shape and elevation

*(P1-01: spacing scale, radii, borders, shadows/elevation levels, layout grid, screen padding.)*

## 7. Motion

*(P1-01: durations, easings, standard transitions, press feedback, list item entrance,
celebration choreography, reduce-motion behavior.)*

## 8. Iconography and imagery

*(P1-01: icon set, sizes, stroke rules, category icons for the 16 place categories, empty
state illustrations approach, photo treatment and aspect ratios, avatar and cover rules.)*

## 9. Components

Required inventory. Each component gets: purpose, anatomy, variants, states, accessibility
notes. Implemented in P1-02 unless marked with a later task.

- **Primitives:** Text, Icon, Pressable/Touchable, Surface, Divider, Spacer, Screen (safe area, scroll, keyboard handling).
- **Inputs:** Button (primary, secondary, ghost, destructive; sizes; loading), IconButton,
  TextField (label, helper, error, secure entry), TextArea with counter, SearchField, Switch,
  SegmentedControl, Chip/Filter, Checkbox/Radio as needed.
- **Display:** Avatar (sizes, fallback initials), Cover image, Card, ListItem, StatTile,
  Tag/Pill, ProgressBar, Counter badge, Rank medal, Tabs.
- **Feedback:** Skeleton, EmptyState, ErrorState with retry, OfflineBanner, Toast, Dialog
  (confirm, destructive), BottomSheet, ActionSheet, pull-to-refresh indicator.
- **Domain:** CheckInCard, PhotoCarousel, PhotoViewer (zoom), PlaceRow, UserRow with follow
  button, CommentRow, NotificationRow, BadgeArt, BadgeTile (earned/locked/progress),
  ChallengeCard, LeaderboardRow, MapMarker and cluster marker, PointsBreakdown,
  Celebration (confetti overlay), PermissionPrompt, PrivateAccountNotice.

## 10. Screen inventory

Every screen below must exist, be reachable and implement loading, empty, error and offline
states where it shows data. The mobile developer may merge or split screens if every
requirement stays reachable; record such changes here.

| Area | Screens | PRD |
|---|---|---|
| Signed out | Intro, Sign in, Register, Verify email, Forgot password, Reset password | §4, §5 |
| Tabs | Home feed, Explore, Check-in (action), Leaderboard, Profile | §3 |
| Check-in | Nearby places and search, Compose, Result and celebration, Check-in detail with comments, Edit check-in, Likers, Photo viewer | §7–9 |
| Places | Place detail, City page, Search results (users, places, cities) | §10–11 |
| Profile | Own profile (Overview, Check-ins), Other user's profile, Edit profile, Hometown picker, Followers, Following, Follow requests, Visit map, Statistics | §12–16, §19, §24 |
| Gamification | Badge collection, Badge detail, Challenges (Active, Completed, Past), Leaderboard filters | §18–22 |
| Notifications | Notification center | §23 |
| Settings | Settings home, Account info, Change password, Privacy, Notification preferences, Language, Blocked users, Help and support, Send feedback, Privacy policy, Terms of use, Delete account | §25 |
| Safety | Report dialog, Block confirmation | §27 |

*(P1-03: add the actual route path for every screen.)*

## 11. Badge artwork system

There are 50 collection badges, 81 hometown badges and monthly winner badges, and admins
can add more without an app release (ADM-9). Artwork is therefore **generated from data**,
not drawn one by one:

- A badge is rendered from its `artworkKey`, group and tier by a single `BadgeArt`
  component (SVG): a frame shape per group, a ring or finish per tier, a central glyph, and
  colors from the theme.
- Known artwork keys map to specific glyphs (for example a landmark silhouette or symbol).
  Unknown keys fall back to a tasteful default for the badge's group, so new badges always render.
- Locked state: desaturated with a lock treatment. In-progress state can show a progress ring.
- Hometown badges: a shared frame with the province plate code and a simple emblem. The
  owner may replace them with illustrated artwork later (tracked in HUMAN_TODO).
- Monthly winner badges: rank styling (gold, silver, bronze) with the month label.

*(P5-07: document the final system, the list of supported artwork keys, and how to add one.)*
