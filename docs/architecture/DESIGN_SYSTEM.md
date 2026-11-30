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

### 3.1 Directions explored

- **A. Cini (tile and compass).** Inspired by Iznik tile work: a deep tile blue that leans
  turquoise, a pomegranate-red accent, cool white-teal paper instead of cream, ink-teal text.
  Rounded but disciplined shapes; a passport-stamp motif for check-ins and badges. Bright and
  outdoors-friendly; reads as "Turkey" through color and craft rather than clip-art.
- **B. Kervan (night caravan).** Dark-first: midnight navy surfaces with a saffron glow as the
  accent and star-map line art. Dramatic and photo-friendly, but it needs a full dark palette,
  is harder to read in sunlight (the main place a travel app is used) and doubles the contrast
  work before anything can be seen on a device.
- **C. Pasaport (passport and kraft paper).** Warm kraft paper, ink-stamp blue and red,
  serif display type. Charming and on theme, but it sits right in the common "warm cream plus
  serif plus clay accent" look, and large areas of low-contrast paper texture are fragile.

**Chosen: A, Cini**, borrowing C's stamp idea as a single recurring motif. Reasons: it is the
most legible in daylight (high-contrast ink text on cool light surfaces), it is distinctive
without any imagery (color and type alone carry it, which matters because nothing can be
checked on a device), it is cheap to keep AA-compliant, and it avoids the cream and terracotta
look. The choice is proposed as a decision in the P1-01 report (D-P1-01).

### 3.2 Principles

1. **Quiet canvas, one loud action.** Screens are calm cool-white; the only saturated, filled
   element competing for attention is the pomegranate check-in button (NAV-2). Everything else
   uses blue or neutrals.
2. **Color means something.** Blue is navigation and information, pomegranate is "do the
   thing / you earned it", green/amber/red are status only, and gold/silver/bronze appear only
   for ranks.
3. **Numbers are the souvenirs.** Points, ranks and counts use the display face with tabular
   figures and are set larger than surrounding text; the game layer reads at a glance.
4. **Soft geometry, firm hierarchy.** Generous radii and whitespace, but only three text
   levels per screen section and one elevation per surface type. Group with space and
   background tone before borders and shadows.
5. **Built to be checked.** Every pair of colors, every size and every motion value is a token
   verified by tests; nothing relies on being eyeballed.

### 3.3 What makes it recognizably Gezgin

- **Cini blue plus Nar red.** A turquoise-leaning deep blue as the brand color and a
  pomegranate red used sparingly as the single accent; no gradients as decoration.
- **The stamp.** Check-in dates, badges and rank medals share a stamp language: a circular or
  scalloped outline, a double ring, a date or place code inside. It is the one decorative
  device; it appears in badge art (BadgeArt, P5-07), check-in cards and the celebration emblem.
- **Bricolage Grotesque numerals.** A characterful grotesque used for titles and every number,
  over the calm Figtree for reading text.
- **Turkish-first voice.** Type and layouts are designed for long Turkish words; copy uses
  place names and short, direct verbs.

## 4. Color

Light theme only ships now. The tokens are semantic (roles, not hues), live in one object
(`mobile/src/ui/theme/colors.ts`), and feature code only refers to them by role through
`useTheme().colors`. A dark palette can be added later by supplying a second object with the
same keys; no feature code changes. Because there is no dark theme, `userInterfaceStyle` is
`light` in `app.config.ts` so system chrome (keyboard, alerts, status bar default) matches.
The splash background equals `canvas` (`inverse` for the dark splash variant) and the Android adaptive-icon
background equals `primary`; see 8.6.

A test parses the table below and compares it with `colors.ts`; another computes every row of
the contrast table from the code values.

### 4.1 Tokens

| Token | Hex | Role |
|---|---|---|
| `canvas` | `#F2F6F6` | Screen background (layer 0) |
| `surface` | `#FFFFFF` | Cards, sheets, inputs (layer 1) |
| `sunken` | `#E4ECED` | Wells, search fields, skeleton base (layer below surface) |
| `inverse` | `#0F2A33` | Dark chips, toasts, tooltips |
| `primary` | `#0A5C7A` | Brand color: buttons, links, active tab, selected states |
| `primaryPressed` | `#084A63` | Pressed state of primary |
| `primarySoft` | `#D6E9EF` | Tinted background for selected chips and soft tags |
| `onPrimarySoft` | `#084A63` | Text and icons on `primarySoft` |
| `accent` | `#C23B4E` | Check-in action, earned-state highlights, counter badge |
| `accentPressed` | `#A32F40` | Pressed state of accent |
| `accentSoft` | `#FAE2E5` | Tinted background for accent tags |
| `onAccentSoft` | `#8A2433` | Text and icons on `accentSoft` |
| `textPrimary` | `#10252C` | Titles and body text |
| `textSecondary` | `#41575F` | Supporting text, metadata |
| `textTertiary` | `#58707A` | Timestamps, hints, placeholders (never on `sunken`) |
| `textInverse` | `#FFFFFF` | Text and icons on filled colors |
| `borderSubtle` | `#D3DFE1` | Decorative dividers and card outlines (not for controls) |
| `borderStrong` | `#6B8790` | Outlines of inputs and controls (3:1 non-text contrast) |
| `success` | `#1B7F4B` | Success status, positive deltas |
| `successSoft` | `#DAF0E3` | Success tag background |
| `onSuccessSoft` | `#14603A` | Text on `successSoft` |
| `warning` | `#8F5400` | Warning status |
| `warningSoft` | `#FBEBCB` | Warning tag background |
| `onWarningSoft` | `#6E4100` | Text on `warningSoft` |
| `danger` | `#B3261E` | Errors, destructive actions |
| `dangerSoft` | `#FBE0DE` | Error well and tag background |
| `onDangerSoft` | `#8C1D17` | Text on `dangerSoft` |
| `info` | `#1F5FA8` | Informational status |
| `infoSoft` | `#DCE9F7` | Info tag background |
| `onInfoSoft` | `#174A85` | Text on `infoSoft` |
| `overlay` | `#0F2A33B8` | Scrim behind sheets and dialogs and under text over photos (RGBA, alpha 0xB8, about 72%) |
| `gold` | `#D9A21B` | First place rank, gold badges |
| `silver` | `#B4C0C5` | Second place rank |
| `bronze` | `#C98250` | Third place rank |
| `onRank` | `#10252C` | Numbers and glyphs on rank colors |
| `disabledBg` | `#E4ECED` | Disabled control background |
| `disabledText` | `#6E838B` | Disabled control text and icon |
| `lockedBg` | `#DCE5E7` | Locked badge and locked content background |
| `lockedIcon` | `#5F7780` | Lock glyph on locked content |

Usage rules: text and icons use only the foregrounds listed in the contrast table for the
background they sit on; any combination not listed is not allowed (add it to the table and
the code list first, and the test then verifies it). Status colors are never the only signal;
pair them with an icon or label. Rank colors only decorate rank medals and monthly-winner
badges.

### 4.2 Contrast table (WCAG 2.2 AA)

Ratios are computed from the code tokens by `colors.test.ts` and must be at least the stated
minimum: 4.5 for normal text, 3 for large text and non-text UI. The disabled pair is exempt
from AA by the standard but is still held at 3:1.

| Foreground | Background | Ratio | Minimum | Use |
|---|---|---|---|---|
| `textPrimary` | `canvas` | 14.58 | 4.5 | Body and titles on the screen background |
| `textPrimary` | `surface` | 15.87 | 4.5 | Body and titles on cards |
| `textPrimary` | `sunken` | 13.24 | 4.5 | Text in inputs and wells |
| `textSecondary` | `canvas` | 7.01 | 4.5 | Supporting text on the screen background |
| `textSecondary` | `surface` | 7.63 | 4.5 | Supporting text on cards |
| `textSecondary` | `sunken` | 6.36 | 4.5 | Supporting text in wells |
| `textTertiary` | `canvas` | 4.81 | 4.5 | Timestamps and hints on the screen background |
| `textTertiary` | `surface` | 5.23 | 4.5 | Timestamps and hints on cards |
| `primary` | `canvas` | 6.83 | 4.5 | Links and text buttons |
| `primary` | `surface` | 7.43 | 4.5 | Links, text buttons, active tab on cards |
| `accent` | `surface` | 5.21 | 4.5 | Accent text and icons on cards |
| `accent` | `canvas` | 4.79 | 4.5 | Accent text and icons on the background |
| `textInverse` | `primary` | 7.43 | 4.5 | Primary button label |
| `textInverse` | `primaryPressed` | 9.68 | 4.5 | Primary button label, pressed |
| `textInverse` | `accent` | 5.21 | 4.5 | Check-in button label and icon |
| `textInverse` | `accentPressed` | 6.91 | 4.5 | Check-in button, pressed |
| `textInverse` | `danger` | 6.54 | 4.5 | Destructive button label |
| `textInverse` | `success` | 5.02 | 4.5 | Success banner and toast |
| `textInverse` | `warning` | 6.11 | 4.5 | Warning banner and toast |
| `textInverse` | `info` | 6.44 | 4.5 | Info banner and toast |
| `textInverse` | `inverse` | 15.01 | 4.5 | Toast and tooltip text |
| `success` | `surface` | 5.02 | 4.5 | Success text on cards |
| `warning` | `surface` | 6.11 | 4.5 | Warning text on cards |
| `danger` | `surface` | 6.54 | 4.5 | Error text on cards |
| `info` | `surface` | 6.44 | 4.5 | Info text on cards |
| `success` | `canvas` | 4.61 | 4.5 | Success text on the screen background |
| `warning` | `canvas` | 5.61 | 4.5 | Warning text on the screen background |
| `danger` | `canvas` | 6.00 | 4.5 | Error text, form error messages on the screen background |
| `danger` | `sunken` | 5.45 | 4.5 | Error text beside inputs and in wells |
| `info` | `canvas` | 5.92 | 4.5 | Info text on the screen background |
| `primary` | `sunken` | 6.20 | 4.5 | Links and text buttons inside wells and search fields |
| `primary` | `primarySoft` | 5.93 | 4.5 | Links and icons on selected rows |
| `textPrimary` | `primarySoft` | 12.67 | 4.5 | Body text on selected rows |
| `textSecondary` | `primarySoft` | 6.09 | 4.5 | Supporting text on selected rows |
| `textPrimary` | `lockedBg` | 12.40 | 4.5 | Titles on locked badges |
| `textSecondary` | `lockedBg` | 5.96 | 4.5 | Supporting text on locked badges |
| `onPrimarySoft` | `primarySoft` | 7.72 | 4.5 | Selected chip, soft tag |
| `onAccentSoft` | `accentSoft` | 7.17 | 4.5 | Accent tag, counter badge |
| `onSuccessSoft` | `successSoft` | 6.35 | 4.5 | Success tag |
| `onWarningSoft` | `warningSoft` | 7.38 | 4.5 | Warning tag |
| `onDangerSoft` | `dangerSoft` | 7.30 | 4.5 | Error tag and inline error well |
| `onInfoSoft` | `infoSoft` | 7.24 | 4.5 | Info tag |
| `onRank` | `gold` | 6.90 | 4.5 | Rank number on gold |
| `onRank` | `silver` | 8.53 | 4.5 | Rank number on silver |
| `onRank` | `bronze` | 5.13 | 4.5 | Rank number on bronze |
| `disabledText` | `disabledBg` | 3.32 | 3 | Disabled control (exempt from AA, held at 3:1) |
| `lockedIcon` | `lockedBg` | 3.70 | 3 | Lock glyph on a locked badge |
| `borderStrong` | `surface` | 3.82 | 3 | Input and control outlines on cards |
| `borderStrong` | `canvas` | 3.51 | 3 | Input and control outlines on the background |
| `onRank` | `surface` | 15.87 | 3 | Ink ring of medals, rank discs and badges on cards |
| `onRank` | `canvas` | 14.58 | 3 | Ink ring of medals, rank discs and badges on the background |
| `lockedIcon` | `surface` | 4.73 | 3 | Dashed outline and padlock of a locked badge on cards |
| `lockedIcon` | `canvas` | 4.35 | 3 | Dashed outline and padlock of a locked badge on the background |
| `accent` | `primarySoft` | 4.16 | 3 | Accent parts of badge artwork on the standard face |
| `accent` | `accentSoft` | 4.24 | 3 | Accent parts of badge artwork on the special face |
| `primary` | `accentSoft` | 6.04 | 3 | Ink parts of badge artwork on the special face |

Notes: `textTertiary` fails 4.5:1 on `sunken` (4.37) and is therefore not allowed there. The
`accent` fill carries white text at 5.21:1, which is why the check-in button can use it.
Status colors (`success`, `warning`, `danger`, `info`) are allowed as text on `surface` and on
`canvas`; `danger` is also allowed on `sunken` for form errors beside inputs. Link text is
`primary` on `canvas`, `surface`, `sunken` and `primarySoft`. Outdoor legibility (sunlight)
cannot be verified here and is on the device QA list.

### 4.3 Text over photos

Text and icons never sit directly on a photo. They sit on the `overlay` scrim (a 72% ink
layer), laid over the photo area behind the text. The worst case is a pure white photo region:
the scrim composited over white is `#52656C`, and the row below is computed by alpha
compositing in `colors.test.ts` and must reach 4.5:1. Because the scrim is the same layer for
modal backdrops, dialogs and photo captions, one value is verified for all of them.

| Foreground | Background | Ratio | Minimum | Use |
|---|---|---|---|---|
| `textInverse` | `overlay` | 6.11 | 4.5 | Text and icons over a photo on the scrim (worst case: white photo) |

### 4.4 Dark theme decision

Not shipped in this phase. Reasons: the app is used outdoors by day, the PRD has no dark mode
requirement, and every dark pair would need its own verified contrast table. The system is
ready for it: tokens are role-named, `ThemeProvider` accepts a theme object, and only
`colors.ts` plus `app.config.ts` (`userInterfaceStyle`) would change.

## 5. Typography

### 5.1 Families and loading

Bricolage Grotesque is the display and numeral face (titles, points, ranks, counts); Figtree
is the reading and UI face (body, labels, buttons, captions). Every family token below is one
bundled font file; the loaded name is the exact `fontFamily` string.

| Token | Family | Weight | Loaded name |
|---|---|---|---|
| `displaySemiBold` | Bricolage Grotesque | 600 | `BricolageGrotesque_600SemiBold` |
| `displayBold` | Bricolage Grotesque | 700 | `BricolageGrotesque_700Bold` |
| `bodyRegular` | Figtree | 400 | `Figtree_400Regular` |
| `bodyMedium` | Figtree | 500 | `Figtree_500Medium` |
| `bodySemiBold` | Figtree | 600 | `Figtree_600SemiBold` |
| `bodyBold` | Figtree | 700 | `Figtree_700Bold` |

- Both families are SIL OFL 1.1 (the npm packages are MIT AND OFL-1.1), which allows
  embedding in an app.
- Installed with `npx expo install @expo-google-fonts/bricolage-grotesque @expo-google-fonts/figtree`.
  The TTF files ship inside the app bundle; nothing is fetched at runtime.
- Loaded at startup in `app/_layout.tsx` through `useAppFonts()` (`expo-font` `useFonts`).
  The native splash screen stays visible (`expo-splash-screen`) until loading finishes. If
  loading fails, or takes longer than `fontLoadTimeoutMs` (section 5.4), the app opens anyway
  and falls back to the system font, so the splash screen can never hang.
- The two font packages are pinned to exact versions in `package.json` (non-Expo-managed
  packages are exact, D-037).
- One font file per weight, so weight is chosen by family name (`fontFamilies` tokens) and
  `fontWeight` is never set.
- Turkish coverage: the letters `ç Ç ğ Ğ ı İ ö Ö ş Ş ü Ü â î û` were checked against the glyph
  tables of every shipped font file (Figtree 400/500/600/700, Bricolage Grotesque 600/700)
  with opentype.js; none is missing. Every file also has the `tnum` (tabular figures) feature.
  Never call `toUpperCase()` on Turkish text (dotted and dotless i); use
  `toLocaleUpperCase('tr')` or avoid uppercase.
- Tests do not load font files: only `app/_layout.tsx` and `useAppFonts` touch `expo-font`;
  components just name a family, and without a loaded family React Native falls back to the
  system font.

### 5.2 Type scale

Sizes and line heights are in points and scale with the system font size. Layouts are
designed up to `maxFontSizeMultiplier` (section 5.4); every `Text` passes it, so large accessibility
sizes grow without breaking fixed chrome. Body line heights are at least 1.4 times the size so
Turkish diacritics above and below the line never clip.

| Variant | Family and weight | Size | Line height | Letter spacing | Use |
|---|---|---|---|---|---|
| `display` | Bricolage Grotesque Bold | 32 | 38 | -0.4 | Screen hero titles, celebration headline |
| `title1` | Bricolage Grotesque Bold | 26 | 32 | -0.3 | Screen titles |
| `title2` | Bricolage Grotesque SemiBold | 21 | 27 | -0.2 | Section titles |
| `title3` | Bricolage Grotesque SemiBold | 18 | 24 | 0 | Card titles, place names |
| `bodyLarge` | Figtree Regular | 17 | 25 | 0 | Lead text, captions under photos |
| `body` | Figtree Regular | 15 | 22 | 0 | Default reading text |
| `bodyStrong` | Figtree SemiBold | 15 | 22 | 0 | Emphasis inside body, usernames |
| `label` | Figtree SemiBold | 14 | 20 | 0.1 | Buttons, tabs, chips, form labels |
| `caption` | Figtree Medium | 12 | 17 | 0.2 | Timestamps, metadata (smallest size in the app) |
| `numeralHero` | Bricolage Grotesque Bold | 44 | 48 | -0.5 | Total points, leaderboard header |
| `numeral` | Bricolage Grotesque Bold | 22 | 28 | -0.2 | Stat tiles, points on a card |
| `numeralSmall` | Figtree Bold | 14 | 20 | 0 | Counts in rows, rank numbers in lists |

### 5.3 Rules

- Only these variants exist; feature code never sets `fontSize`, `lineHeight`,
  `letterSpacing`, `fontFamily` or `fontWeight`. The lint rule `gezgin/no-raw-style-values`
  reports raw numbers for the first three and any literal value for the last two. It looks
  through TypeScript wrappers (`as const`, `as T`, `satisfies`, `!`), conditional and logical
  expressions (`on ? 12 : spacing.sm`), no-expression template
  literals and literal arithmetic (`8 * 2`); values computed from tokens (`spacing.md * 2`),
  `0` and `'transparent'` stay allowed.
- All three `numeral*` variants use tabular figures (`fontVariant: ['tabular-nums']`) so
  changing numbers do not jitter and ranks align in columns.
- Sentence case everywhere. No all-caps labels.
- At most three text levels (primary, secondary, tertiary) per screen section; hierarchy
  comes from variant and color token together.
- Line length stays under about 70 characters; screens use `sizes.contentMaxWidth`.
- Text wraps instead of truncating; truncation (`numberOfLines`) is limited to one-line list
  titles and always has the full text in the accessibility label.
- Numbers go through the locale formatter (`Intl.NumberFormat`) so Turkish uses `.` for
  thousands.

### 5.4 Scaling and loading limits

| Token | Value | Use |
|---|---|---|
| `maxFontSizeMultiplier` | 1.6 | Largest system font scale the layouts are designed for |
| `fontLoadTimeoutMs` | 4000 | Milliseconds to wait for fonts before opening with system fonts |

## 6. Spacing, shape and elevation

### 6.1 Spacing scale

4-point grid with a 2 point half step. Used for padding, margins, gaps and insets.

| Token | Points | Use |
|---|---|---|
| `xxs` | 2 | Nudges between tightly coupled text lines |
| `xs` | 4 | Icon to label, stacked metadata |
| `sm` | 8 | Gap between related controls, chip gaps |
| `md` | 12 | Default gap inside a card, list row padding |
| `lg` | 16 | Card padding, gap between parts of a card |
| `xl` | 24 | Gap between cards and sections |
| `xxl` | 32 | Large separations, empty-state spacing |
| `xxxl` | 48 | Hero spacing, space around celebration content |

### 6.2 Radii

| Token | Points | Use |
|---|---|---|
| `none` | 0 | Full-bleed images (the profile cover) |
| `xs` | 6 | Small tags, progress bars |
| `sm` | 10 | Inputs, chips, small buttons |
| `md` | 14 | Buttons, cards, photos |
| `lg` | 20 | Large cards |
| `xl` | 28 | Bottom sheets, dialogs |
| `pill` | 999 | Capsules, avatars, the check-in button |

Rounded corners other than `pill` use `borderCurve: 'continuous'` on iOS. Nested radii shrink
by the padding between them (a photo inside a `md` card uses `sm`).

### 6.3 Borders

| Token | Points | Use |
|---|---|---|
| `hairline` | 1 | Dividers, input outlines, card outlines where shadows are missing |
| `medium` | 2 | Focus and selected outlines, stacked-avatar rings |
| `ring` | 3 | Ring around the check-in button |

Cards separate by background tone and elevation `low`; borders are used for inputs
(`borderStrong`) and dividers (`borderSubtle`).

### 6.4 Elevation

One cross-platform `boxShadow` string per level (the React Native New Architecture draws these
on iOS and Android; this replaces separate iOS shadow props and Android `elevation`). Shadow
color is the `inverse` ink at low alpha, never pure black.

| Token | Value | Use |
|---|---|---|
| `none` | no shadow | Flat content, list rows |
| `low` | `0 1px 2px rgba(15, 42, 51, 0.08)` | Cards on `canvas` |
| `mid` | `0 4px 12px rgba(15, 42, 51, 0.12)` | Raised controls, floating buttons, tab bar |
| `high` | `0 10px 28px rgba(15, 42, 51, 0.20)` | Sheets, dialogs, the check-in button |

**Android floor.** React Native draws outset `boxShadow` only from Android API 28
(`OutsetBoxShadowDrawable`, `MIN_OUTSET_BOX_SHADOW_SDK_VERSION = 28`) while the app's
`minSdk` is 24, so on Android 7.x shadows are simply absent. This is graceful degradation: the
hierarchy never depends on a shadow. It is carried by tone (`canvas`, `surface`, `sunken`
layers) and, where a surface needs an edge, a `borderWidths.hairline` outline in
`borderSubtle` (cards also carry that outline wherever a screen's QA shows missing contrast).
Shadows are an enhancement only.

**Check-in button.** The dominant action never relies on its shadow: it is a filled `accent`
disc of `sizes.checkInButton` with a `borderWidths.ring` ring in `surface` color, which
separates it from the tab bar and the content on every platform. The `high` shadow is added on
top where supported.

### 6.5 Sizes and layout

| Token | Points | Use |
|---|---|---|
| `touchTarget` | 44 | Minimum height and width of every interactive element |
| `screenPadding` | 16 | Horizontal padding of every screen |
| `contentMaxWidth` | 640 | Content column on tablets and web |
| `tabBarHeight` | 56 | Tab bar content height above the bottom inset |
| `checkInButton` | 64 | Diameter of the central check-in button |
| `inputHeight` | 48 | Text field height |
| `buttonHeightSm` | 36 | Small button (hit area extended to `touchTarget` with `hitSlop`) |
| `buttonHeightMd` | 48 | Default button |
| `buttonHeightLg` | 56 | Primary full-width action |
| `iconXs` | 14 | Inline glyphs in tags |
| `iconSm` | 18 | Icons next to body text |
| `iconMd` | 24 | Default icon, tab icons |
| `iconLg` | 32 | Empty-state and header icons |
| `iconXl` | 48 | Feature icons |
| `avatarXs` | 24 | Avatar stacks |
| `avatarSm` | 32 | Comments |
| `avatarMd` | 40 | List rows |
| `avatarLg` | 64 | Cards, search results |
| `avatarXl` | 96 | Profile header |

- **Grid and structure.** One column. Screen content is inset by `screenPadding` and centered
  with `contentMaxWidth`; vertical rhythm uses `xl` between sections and `md` between items.
- **Safe areas.** Screens apply top and bottom insets through the shared Screen component and
  `react-native-safe-area-context`; scrolling lists use `contentInsetAdjustmentBehavior`.
- **Small and large phones.** Layouts are flex-based, never fixed to a screen width; the
  narrowest target is 320 pt wide.
- **What the lint guard covers.** Outside `src/ui/theme`, `gezgin/no-raw-style-values`
  reports raw non-zero numbers for `margin*`, `padding*`, `gap`, `rowGap`, `columnGap`,
  `border*Width`, `*Radius`, `fontSize`, `lineHeight` and `letterSpacing` (as style properties
  and as JSX props of the same name), and a numeric `size={24}` JSX prop (icons, avatars,
  spinners must pass `sizes.*` tokens; string sizes such as `size="md"` are component variants
  and are allowed). `width`, `height`, `flex` and similar dimensions are not covered.
- **Touch targets.** `touchTarget` is a minimum, enforced in component tests. Visually
  smaller controls extend their hit area (`hitSlop`) rather than grow.

## 7. Motion

Motion explains a change; it is never decoration. Tokens are plain data in
`mobile/src/ui/theme/motion.ts`. The P1-02 components animate with React Native `Animated`;
the celebration and its confetti (P1-04) use Reanimated (`react-native-reanimated` 4.7.1 with
`react-native-worklets` 0.13.0) and consume the same tokens.

### 7.1 Durations

| Token | Milliseconds | Use |
|---|---|---|
| `instant` | 80 | Press feedback in |
| `fast` | 150 | Toggles, chips, press release |
| `base` | 250 | Element enter and exit, tab content |
| `slow` | 400 | Sheets, screen-level transitions |
| `celebration` | 1600 | Confetti lifetime |

### 7.2 Easing and springs

#### 7.2a Easings

Cubic-bezier control points (x1, y1, x2, y2).

| Token | Control points | Use |
|---|---|---|
| `standard` | 0.2, 0, 0, 1 | Movement within the screen |
| `decelerate` | 0, 0, 0, 1 | Things entering |
| `accelerate` | 0.3, 0, 1, 1 | Things leaving |

#### 7.2b Springs

| Token | Damping | Stiffness | Mass | Use |
|---|---|---|---|---|
| `gentle` | 20 | 180 | 1 | Sheets and layout changes |
| `snappy` | 18 | 320 | 1 | Press and toggles |
| `bouncy` | 11 | 240 | 1 | Rewards only (badge emblem, points counter) |

### 7.3 Standard behaviors

#### 7.3a Press feedback values

| Token | Value | Use |
|---|---|---|
| `scale` | 0.97 | Scale of a pressed filled button or card (`snappy` spring) |
| `opacity` | 0.7 | Opacity of a pressed text or icon button |

- **Press feedback.** Filled buttons and cards scale to `press.scale`; text and icon buttons
  dim to `press.opacity`. The check-in button switches to `accentPressed` in addition to
  scaling.
- **Disabled controls** use the disabled color tokens only (`disabledBg`, `disabledText`,
  `lockedBg`, `lockedIcon`), never an additional opacity, so the verified 3:1 contrast of the
  disabled pair is what the user sees.
- **Screen transitions.** Native stack defaults (platform conventions); no custom
  transitions. Sheets use `slow` with the `gentle` spring.
- **List entrance.** On first load only, rows fade in and rise, staggered for the first rows
  (values below); later rows and refreshes appear without animation. Skeletons cross-fade to
  content in `fast`.

#### 7.3b List entrance values

| Token | Value | Use |
|---|---|---|
| `translateY` | 12 | Vertical travel in points |
| `stagger` | 40 | Milliseconds between consecutive rows |
| `maxStaggered` | 8 | Only this many rows stagger; later rows appear at once |

- **Value changes.** Points and counters tick up over `base`; ranks swap with a cross-fade,
  never a slide.
- **Like feedback (P4-06).** Liking changes the heart and the count at once, before the server
  answers. The heart pops: it scales to 1.3 and back with two `snappy` springs (native driver),
  only when it becomes liked (not on unliking, not on a rollback, not when another screen liked
  the check-in), and one `lightHaptic` (light impact) fires with it. Under reduce motion there is
  no pop; the haptic still fires. The state is never carried by motion: the heart is filled
  `accent` when liked and an outline `textSecondary` when not, the control announces "Like" or
  "Unlike" with a selected state, and the count is text. The 1.3 scale is a presentation value in
  `like-button.tsx`, not a token.

#### 7.3c Sheet drag values

Dragging a `BottomSheet` by its grab handle (P6-03). Tokens: `sheetDrag` in `ui/theme/motion.ts`,
available as `motion.sheetDrag`.

| Token | Value | Meaning |
|---|---|---|
| `distanceFraction` | 0.25 | A drag past this fraction of the window height closes the sheet... |
| `maxDistance` | 120 pt | ...but never needs more than this |
| `flickVelocity` | 0.8 pt/ms | A faster flick closes the sheet... |
| `flickMinDistance` | 20 pt | ...once it has moved at least this far |

A shorter drag springs back with the `gentle` spring; under reduce motion it returns with a
`fast` timing. The grab handle works under reduce motion too (a drag is the user's own gesture).

### 7.4 Celebration choreography

Used for badge earned, challenge completed and monthly win (UX-3). Implemented in P1-04
(`celebration.tsx`, `confetti.tsx`; D-030); this is its contract. Times are milliseconds from
the start.

| Step | Delay | Duration | What happens |
|---|---|---|---|
| `dim` | 0 | 250 | `overlay` scrim fades in |
| `emblem` | 150 | 600 | Stamp emblem scales from 0.6 to 1 with the `bouncy` spring; one success haptic |
| `confetti` | 350 | 1600 | 60 pieces burst from above the emblem in `primary`, `accent`, `gold`, `surface` |
| `title` | 700 | 400 | Headline (`display`) and points (`numeralHero`) fade in and rise |
| `settle` | 1800 | 400 | Confetti is gone, the dismiss action fades in |

#### 7.4a Celebration parameters

| Token | Value | Use |
|---|---|---|
| `confettiCount` | 60 | Pieces in the burst |
| `confettiGravity` | 900 | Gravity in points per second squared |
| `haptic` | success | One success haptic at the `emblem` step |

#### 7.4b Implementation

- **API.** `CelebrationProvider` (mounted in the root layout inside `ToastProvider`) and
  `useCelebration()` returning
  `show({ title, subtitle?, detail?, step?, skipAllLabel?, value?, art?, dismissLabel?, onDismiss? })`,
  `dismiss()` and `dismissAll()` (closes the one on screen and every one waiting, running each
  `onDismiss` in order). `art` is the slot for badge art, `value` a hero number ("+120") in
  `numeralHero` over the scrim. Calls queue: celebrations play one after another in call order
  and `onDismiss` runs when each one closes.
- **Surface.** A transparent `Modal` over the whole app (so it also covers sheets and dialogs);
  `OverlayToast` inside it keeps toasts visible. Android back and the VoiceOver escape gesture
  dismiss at any time; the dismiss button becomes tappable at the `settle` step (immediately
  under reduce motion).
- **Choreography.** The scrim, emblem, title and dismiss values are Reanimated shared values
  started with the `celebration.steps` delays and durations; the emblem uses the `bouncy`
  spring and the title rises by `listEntrance.translateY`. One success haptic fires at the
  `emblem` step through `src/lib/haptics.ts`.
- **Confetti.** `Confetti` renders `confettiCount` pieces (plain `View`s, no extra native
  module). A seeded generator (`generateConfetti`, mulberry32) gives each piece a launch
  velocity in an upward fan, a spin and a color from `primary`, `accent`, `gold`, `surface`;
  one shared progress value (0 to 1 over `durations.celebration`, linear) drives every piece
  with `position = velocity * t + gravity * t^2 / 2` using `confettiGravity`, and the pieces
  fade out over the last 30 % of their life. Piece sizes are `spacing.xs` to `spacing.md`. The
  layer never takes touches and is hidden from assistive technology. The burst origin is the
  horizontal center, 35 % down the window, above the emblem.
- **Sequences and skipping (P5-08).** `step` ("2 of 3", `label`, above the art) and `detail` (a
  `body` sentence under the subtitle, for example what a badge celebrates) are optional.
  `skipAllLabel` adds a 44 pt text control under the dismiss button that calls `dismissAll()`; it
  is usable at once. A tap on the scrim (`celebration-scrim`) dismisses the current celebration,
  but only from the `title` step on, so a stray tap in the first instant never throws the reward
  away. The screen reader announcement is the title, subtitle, detail and value joined in one
  sentence, so each celebration is announced once, in queue order.
- **Unverified.** Smoothness of 60 pieces on low-end Android, and how the burst looks, can only
  be judged on a device (see the P1-04 device QA items).

### 7.5 Reduce motion

When the system "reduce motion" setting is on (`AccessibilityInfo.isReduceMotionEnabled`, and
Reanimated's `ReduceMotion.System`): scale, translate, spring and stagger effects are replaced
by a `fast` cross-fade; confetti is not drawn; the celebration shows the scrim, the emblem at
full size and the text at once, and the haptic still fires. Information is never conveyed by
motion alone. In code the setting is `useReduceMotion()` (and `useReduceMotionState()`, which is
`null` until the platform answered, so the celebration never flashes motion first).

## 8. Iconography and imagery

### 8.1 Icon set

**`MaterialCommunityIcons` from `@expo/vector-icons`** (bundled with Expo, no extra native
module). It was chosen over Ionicons because it contains the places the app needs (mosque,
castle, pillar, train, airplane). Rules:

- Use the **outline** glyph for resting state and navigation, and the filled glyph for the
  active tab and "on" states (liked, selected). One stroke weight: the set's own.
- One size scale: `iconXs` 14, `iconSm` 18, `iconMd` 24 (default), `iconLg` 32, `iconXl` 48.
  Interactive icons sit centered in a 44 pt touch target.
- Color comes from tokens: `textSecondary` by default, `primary` for active, `textInverse`
  on fills, `accent` on the check-in action. Never emoji as icons.
- Icon-only controls always carry an accessibility label; decorative icons are hidden from
  assistive technology.
- Glyph names are typed (`IconName`), and a test verifies that every mapped name exists in the
  installed font's glyph map.

### 8.2 Place category icons

One icon per category code of SEED_CATALOG section 1 (`categoryIcons`). Unknown codes from
the server fall back to the `OTHER` icon (`categoryIcon()`).

| Code | Icon |
|---|---|
| `HISTORIC_SITE` | `castle` |
| `MUSEUM` | `bank-outline` |
| `ANCIENT_CITY` | `pillar` |
| `MONUMENT` | `star-circle-outline` |
| `PLACE_OF_WORSHIP` | `mosque` |
| `NATURAL_SITE` | `image-filter-hdr` |
| `PARK` | `tree-outline` |
| `RESTAURANT` | `silverware-fork-knife` |
| `CAFE` | `coffee-outline` |
| `SHOPPING_MALL` | `shopping-outline` |
| `UNIVERSITY` | `school-outline` |
| `HOTEL` | `bed-outline` |
| `AIRPORT` | `airplane` |
| `TRAIN_STATION` | `train` |
| `TOURIST_AREA` | `map-marker-star-outline` |
| `OTHER` | `map-marker-outline` |

Navigation and action icons live in `uiIcons`:

### 8.2a Navigation and action icons

| Key | Icon |
|---|---|
| `home` | `home-outline` |
| `map` | `map-outline` |
| `checkIn` | `plus` |
| `rewards` | `trophy-outline` |
| `profile` | `account-outline` |
| `search` | `magnify` |
| `notifications` | `bell-outline` |
| `back` | `chevron-left` |
| `forward` | `chevron-right` |
| `close` | `close` |
| `done` | `check` |
| `more` | `dots-horizontal` |
| `like` | `heart-outline` |
| `comment` | `comment-outline` |
| `share` | `share-variant-outline` |
| `settings` | `cog-outline` |
| `camera` | `camera-outline` |
| `photo` | `image-outline` |
| `locked` | `lock-outline` |
| `offline` | `wifi-off` |
| `error` | `alert-circle-outline` |
| `success` | `check-circle-outline` |
| `friends` | `account-group-outline` |
| `badge` | `medal-outline` |
| `compass` | `compass-outline` |

### 8.3 Empty-state and error illustration

No bitmap illustrations. An empty or error state is composed from tokens: an `iconXl` glyph
in `primary` inside a circle of `primarySoft` (`accentSoft` for reward empties, `dangerSoft`
for errors, `sunken` for offline), a `title3` heading, a `body` line in `textSecondary` that
says what to do next, and one action button. This stays crisp at every scale, needs no assets
and is fully themeable. The stamp motif (double ring) may frame the circle for reward-related
empties.

### 8.4 Photos, covers and avatars

- **Check-in photos** use aspect ratio 4:3 (`aspectRatios.photo`), radius `md`, cropped to
  cover. A carousel keeps one ratio. Full-screen viewing uses `contain` on `inverse`.
- **Loading and failure.** `sunken` background while loading (a blurhash when the API provides
  one); a failed image shows the category icon in `lockedIcon` on `sunken`.
- **Text over photos** always sits on the `overlay` scrim (72% ink), never directly on the
  image, and uses `textInverse`; the worst case over a white photo is verified at 6.11:1
  (section 4.3).
- **Cover images** (profile, place, challenge) use 16:9 (`aspectRatios.cover`), center
  cropped, with the title on a scrim at the bottom edge.
- **Avatars** are circles (`pill`) in the `avatar*` sizes; the fallback shows the initials of
  up to two name parts in `label` on `primarySoft` with `onPrimarySoft`. A 2 pt `surface` ring
  separates stacked avatars.
- **Badge art** is square (`aspectRatios.badge`); its rendering rules arrive with BadgeArt in P5-07.
- Images use `expo-image` with a fixed size or aspect ratio so lists do not jump while loading,
  and carry an accessibility label or are marked decorative.

### 8.5 Aspect ratios

Width to height. `aspectRatios` holds the numeric value.

| Token | Ratio | Use |
|---|---|---|
| `photo` | 4:3 | Check-in photos |
| `cover` | 16:9 | Profile, place and challenge covers |
| `square` | 1:1 | Square thumbnails |
| `badge` | 1:1 | Badge art |

### 8.6 App icon, splash and favicon (P6-06)

One mark, drawn from the direction in section 3: the **stamp** (a double ring) holding a four-point
**compass star** whose north point is the `accent` (Nar red). The artwork is flat, uses only theme
tokens and carries no text, so it stays legible at 29 pt and in a themed (single color) icon.

| File (`mobile/assets/images/`) | Size | Used for | Colors |
|---|---|---|---|
| `icon.png` | 1024 | App icon (iOS light, top-level `icon`) | `primary` tile; `surface` outer ring and star, `primarySoft` inner ring, `accent` north point |
| `icon-dark.png` | 1024 | iOS 18 dark appearance | `inverse` tile; `primarySoft` outer ring, `primary` inner ring, `surface` star, `accent` north point |
| `icon-tinted.png` | 1024 | iOS 18 tinted appearance | grayscale on black (the system recolors it) |
| `android-icon-foreground.png` | 1024 | Adaptive icon foreground | same as `icon.png`, transparent, scaled to 80 % so it stays inside the 66 % safe zone |
| `android-icon-background.png` | 1024 | Adaptive icon background | solid `primary` (`adaptiveIcon.backgroundColor` is `primary` too) |
| `android-icon-monochrome.png` | 1024 | Android 13 themed icon | one color, alpha only |
| `splash-icon.png` | 1024 (shown 200 pt wide) | Splash, light, on `canvas` | `primary` mark, `accent` north point |
| `splash-icon-dark.png` | 1024 | Splash, dark, on `inverse` (generated and kept, **not wired** into the config yet, see below) | `primarySoft` ring, `surface` star, `accent` north point |
| `notification-icon.png` | 96 | Android status-bar icon of push notifications (color `primary`) | white, alpha only |
| `favicon.png` | 96 | Web favicon | as `icon.png` |

- **Source and reproducibility.** `mobile/scripts/brand-assets.cjs` holds the geometry once and writes both the PNG
  files and the SVG sources in `mobile/assets/brand/` (`npm run brand:assets`; a small built-in rasterizer, no extra
  dependency). `src/lib/build-config.test.ts` fails when a color drifts from the theme tokens, when a referenced file is
  missing, and when a small asset differs from the script's output. Change the artwork in the script, never edit a PNG.
- **Dark variants.** The app is light-only (4.4). The dark and tinted *home-screen icons* work today on iOS 18+ whatever the
  app's own theme is. Android has no dark icon variant: the monochrome layer serves its themed icons. The dark splash is
  generated but not wired: configuring a `dark` splash makes `expo-splash-screen` set the iOS interface style to automatic
  (prebuild warns that `userInterfaceStyle` conflicts), which would break the light-only rule. Wire `dark` (image
  `splash-icon-dark.png`, background `inverse`) in the same task that adds a dark theme.
- **Native permission texts** (not artwork, kept beside it): `mobile/locales/tr.json` and `en.json` hold the iOS
  Info.plist strings (display name, location while in use, camera, photos). Expo writes them as `InfoPlist.strings` per
  language; the Info.plist default is Turkish and `CFBundleDevelopmentRegion` is `tr`, so any other device language sees
  Turkish, like the app. Voice: one sentence, "Gezgin ..." plus the reason, second person, no jargon. Android has no manifest
  usage text; the in-app `PermissionPrompt` rationale (PERM-2, 9.6a) comes first. Notifications have no iOS usage string; the same rationale
  screen covers them.

## 9. Components

All components live in `mobile/src/ui/components/` and are exported, together with the theme,
from one index: `import { Button, Text, useTheme } from '@/ui'`. Feature code is assembled
only from these components and the tokens; the lint guard (`gezgin/no-raw-style-values`) runs
over the library without any disables.

### 9.1 Conventions (all components)

- **Typed props**, `style` merged last (layout only; callers never recolor a component), and
  an optional `testID`.
- **Tokens only.** Colors are token names (`color="textSecondary"`), spacing/radii/sizes come
  from `useTheme()`. Foregrounds on tinted backgrounds use the verified pairs of section 4.2.
- **Press feedback** (section 7.3): `Touchable` scales filled things to `press.scale` and dims
  plain ones to `press.opacity`. Pressed color changes (primary to `primaryPressed`) are
  state-driven, never opacity. **Disabled** uses `disabledBg` and `disabledText` only.
- **Touch targets.** Anything interactive is at least 44 pt: by size, or because `Touchable`
  measures itself on layout and adds the missing points as `hitSlop`.
- **Accessibility.** Every interactive element has `accessibilityRole`, a label (icon-only
  controls require one as a prop) and `accessibilityState` for `disabled`, `selected`,
  `checked` and `busy`. Decorative icons, dividers, spacers and skeleton shapes are hidden from
  assistive technology.
- **Font scaling.** `Text` is the only text component and always passes
  `maxFontSizeMultiplier` 1.6. Containers use `minHeight`, not fixed heights; labels wrap.
  Avatar initials on `xs`/`sm` cap their own scale at 1 because the circle is fixed.
- **Motion.** Animated components (Skeleton, Toast, BottomSheet, image fade) use React Native
  `Animated` with the durations and easings of section 7 and honor reduce motion through
  `useReduceMotion()` (static pulse, no slide, fade only, no image transition).
- **i18n.** Default strings (retry, cancel, loading, counters) come from the `ui.*` keys in
  both locale files; callers pass already localized text for everything else.
- **Overlays** (`Dialog`, `BottomSheet`, `ActionSheet`) use React Native `Modal`, the `overlay`
  scrim, and `accessibilityViewIsModal` plus `onAccessibilityEscape`.

### 9.2 Primitives

| Component | Purpose and anatomy | Variants and states | Tokens |
|---|---|---|---|
| `Text` | Every piece of text. Props: `variant` (the 12 type-scale steps), `color` (any color token, default `textPrimary`), `align`, `maxScale`. | One per type variant; numerals are tabular. | `textStyles`, `colors`, `maxFontSizeMultiplier` |
| `Icon` | MaterialCommunityIcons glyph. Props: `name` (typed `IconName`), `size` (`xs` to `xl` = `iconXs` to `iconXl`), `color`. | Decorative (hidden) unless `accessibilityLabel` is given, then role `image`. | `sizes.icon*`, `colors` |
| `Touchable` | Pressable base for everything tappable. Props: `feedback` (`scale`, `opacity`, `none`), `style` as object or `({pressed}) =>` function. | Pressed, disabled; adds `hitSlop` when smaller than 44 pt. | `motion.press`, `sizes.touchTarget` |
| `Surface` | Container. Props: `tone` (`surface`, `canvas`, `sunken`, `inverse`, `primarySoft`, `accentSoft`, status softs, `lockedBg`), `elevation` (`none`, `low`, `mid`, `high`), `radius`, `padding`, `bordered`. | Static. `bordered` draws a hairline `borderSubtle` outline where shadows are missing. | `colors`, `elevation`, `radii`, `spacing`, `borderWidths.hairline` |
| `Divider` | Hairline separator with optional left `inset`. | Static, hidden from assistive technology. | `borderSubtle`, `borderWidths.hairline` |
| `Spacer` | Empty space of a `spacing` step (vertical or horizontal) or flexible. | Static. | `spacing` |
| `Screen` | Screen root: background (`canvas` or `surface`), safe-area padding for chosen `edges` (default top and bottom, read from `SafeAreaInsetsContext`, zero without a provider), `scroll` (default on, `keyboardShouldPersistTaps="handled"`), centered `contentMaxWidth` column with `screenPadding`, `keyboardAvoiding` (padding behavior on iOS), `refreshControl`. | Scrolling or fixed (list screens pass `scroll={false}` and own the scroll container). | `colors.canvas`, `sizes.screenPadding`, `sizes.contentMaxWidth` |

### 9.3 Inputs

| Component | Purpose and anatomy | Variants and states | Accessibility | Tokens |
|---|---|---|---|---|
| `Button` | Main action: optional leading icon, `label` text, spinner while loading. | Variants `primary` (`primary`, pressed `primaryPressed`), `secondary` (`primarySoft`), `ghost` (transparent, `primary` text), `destructive` (`danger`). Sizes `sm`, `md`, `lg` = `buttonHeightSm/Md/Lg`; `fullWidth`. States: pressed, `loading` (presses ignored, label stays, spinner), `disabled`. | Role button, label = `label` (or `accessibilityLabel` when the visible word is not enough in a list, such as "Unblock" naming its person; it starts with the label), `busy` and `disabled` state. | `colors`, `sizes.buttonHeight*`, `radii.sm/md`, `spacing` |
| `IconButton` | Icon-only button in a 44 pt circle. | `plain`, `tonal`, `filled`; `selected` (icon in `primary`), `disabled`. | `label` is required. | `sizes.touchTarget`, `colors` |
| `TextField` | Label above, bordered input, helper or error line below. Props: `label`, `helper`, `error`, `secure`, `disabled`, plus normal `TextInput` props. | Default (`borderStrong` hairline), focused (`primary` 2 pt), error (`danger` 2 pt, icon and message), disabled (`disabledBg`). `secure` adds a show/hide toggle. Placeholder is `textTertiary` on `surface`. | Input label = field label; hint = error or helper; error is a polite live region; toggle has a localized label. | `sizes.inputHeight`, `radii.sm`, `borderWidths`, `colors` |
| `FormField` | `TextField` bound to a React Hook Form field (`control`, `name`, optional `sanitize` and `onChangeValue`). | As `TextField`. Error messages in form state are i18n keys; `FormField` translates them, so server-mapped errors (for example `errors.USERNAME_TAKEN`) and Zod messages render the same way. | As `TextField`. | as TextField |
| `TextArea` | `TextField` multiline with `minLines` (default 4) and an optional `limit`. | With a `limit`: caps input, shows `count / limit` (turns `danger` at the limit). Never a hard-coded limit: the caller passes it from the API. | Counter has a spoken label ("n of m characters"). | as TextField |
| `SearchField` | Pill input on `sunken` with a magnifier and a clear button. | Empty, filled (clear visible), focused (`primary` ring). Placeholder is `textSecondary` because `textTertiary` fails on `sunken`. | Role search; clear button labelled. | `sunken`, `radii.pill`, `sizes.inputHeight` |
| `Switch` | Platform switch with token colors in a 44 pt tall box. | On, off, disabled. | `label` is required, role switch, `checked` state. | `primary`, `borderStrong`, `disabled*` |
| `SegmentedControl` | Two to four exclusive options on a `sunken` track; the selected segment is a raised `surface` pill. Same look on both platforms. | Selected, unselected, disabled. | Radio group; options are radios with `checked`. | `sunken`, `surface`, `elevation.low` |
| `Chip` | Filter pill. | Unselected (`surface`, `borderStrong` outline), selected (`primarySoft`, `primary` 2 pt outline, check glyph), icon, disabled. | Button with `selected` state. | `sizes.buttonHeightSm`, `radii.pill` |
| `Checkbox`, `Radio` | Box or circle plus label; the whole row is the touch target. Included because settings and report reasons need them. | Off, on (`primary` fill and check, or inner dot), disabled. | Roles checkbox and radio, `checked` state. | `sizes.iconMd`, `radii.xs/pill`, `borderWidths.medium` |

### 9.4 Display

| Component | Purpose and anatomy | Variants and states | Tokens and notes |
|---|---|---|---|
| `Avatar` | Circular profile photo (`expo-image`) with initials fallback. | Sizes `xs` to `xl` = `avatarXs` to `avatarXl`; photo, initials (Turkish-aware: `ismail ışık` gives `İI`; first letters of the first and last name part), person glyph without a name, `ring` for stacks, `decorative`. A failing photo falls back to initials. Optional `headers` are sent with the image request (the bearer token for media served by the API; see `useMediaSource`). | Labelled "name, profile photo". `primarySoft` with `onPrimarySoft`. |
| `CoverImage` | Fixed-ratio image: `cover` 16:9, `photo` 4:3, `square`. | Loading (`sunken`), loaded (fade, none under reduce motion), failed or missing (`image-off-outline` in `lockedIcon`), optional title and subtitle on the `overlay` scrim, `children` overlay, optional request `headers` as on `Avatar`. | `aspectRatios`, `overlay`, `textInverse`. Failed state is announced. |
| `Card` | Family base: `surface`, `md` radius, `low` elevation, `lg` padding. | Static or pressable (scale feedback, role button, needs a label). | `elevation.low`, `radii.md` |
| `ListItem` | Row: leading (icon in a soft circle, or any node), title, subtitle, trailing (or a chevron when pressable). | Static, pressable, `selected` (`primarySoft`), `disabled`, `singleLine` truncation (full text in the label). | Pressable rows are buttons labelled "title, subtitle". Dividers are placed by the caller. |
| `StatTile` | Label and a `numeral` value on a `low` card, optional icon. With `onPress` the whole tile is one button (scale feedback) that keeps the same label and takes an `accessibilityHint` (followers and following open their lists). | Number values are formatted for the current language. | Label reads "label: value". |
| `Tag` | Non-interactive pill. | Tones `neutral`, `primary`, `accent`, `success`, `warning`, `danger`, `info`, optional icon. | Soft background with its `on*Soft` text. Status tones always carry text. |
| `IconList` | Plain-words consequences: one `body` sentence per row, each with the same `md` icon (`primary` by default, `danger` for destructive effects), rows `sm` apart. Built (P4-10) from the privacy screen's private list; the Block confirmation uses it for the effects of a block. | Any number of lines; text wraps. | Static text: the icon is decorative and the sentences carry the meaning. `spacing.sm`, `md`, `iconMd`. |
| `ProgressBar` | `sunken` track and a fill. | `value` over `max` (both from the API), clamped; tones `primary`, `accent`, `success`. | Role progressbar with min, max, now and "n percent" text. `radii.xs`, 8 pt high. |
| `CounterBadge` | Count bubble: `accentSoft`, `onAccentSoft` text, `accent` hairline. | Caps at `max` (default 99, display only) as `99+`; hidden at zero unless `showZero`. | Announces "n new". Kept soft so the check-in button stays the one loud accent. |
| `RankMedal` | Leaderboard rank. | Ranks 1 to 3: `gold`, `silver`, `bronze` disc with a 2 pt `onRank` ring, an inner hairline ring (the stamp motif) and the number in `onRank`. Other ranks: number on `sunken`. Sizes `sm`, `md`, `lg`. | Rank colors fail 3:1 against `surface`, so the ink ring and visible number carry the meaning. Labelled "Rank n". |
| `Tabs` | In-screen tabs with an underline. The caller renders the panel. | Selected (`primary` text, 2 pt underline), unselected (`textSecondary`), optional count. | Tablist and tab roles with `selected`; 44 pt tall. |
| `TabBar` | Bottom navigation bar of the signed-in app: up to five equal items (icon over caption) on `surface` with a `hairline` top border and `mid` elevation. One item may be `emphasis`: the check-in action, a `checkInButton` accent disc with the `ring` border in `surface` and the `high` shadow, raised above the bar. | Item focused (`primary` filled glyph and caption) or not (`textSecondary` outline glyph); optional `badgeCount`; the emphasized item has no caption and is never focused. | Bar is a tablist; items are tabs with `selected`; the action is a button with its localized label. The disc stays inside the bar's own bounds (the bar is taller than its content by the part of the disc that rises) so Android delivers its touches. Bottom safe-area inset added. `tabBarHeight`, `checkInButton`, `borderWidths.ring`. |
| `ScreenHeader` | Title row of tab screens, which have no native header: title (`title1`, or `display` for the Home wordmark) left, actions right (icon buttons). | Static. | Title is a header; the row is at least `touchTarget` high. |

### 9.5 Feedback

| Component | Purpose and anatomy | Variants and states | Notes |
|---|---|---|---|
| `Skeleton`, `SkeletonGroup` | Placeholder shapes on `sunken`; the group announces one busy "Loading". | Shapes `line`, `circle`, `block`; `width` and `height` override. Pulses between opacity 1 and 0.5 over two `slow` steps; static under reduce motion. | Shapes are hidden from assistive technology. |
| `EmptyState` | Section 8.3: soft circle with an `iconXl` glyph, `title3`, `body` line, one action. | Tones `primary`, `accent`, `danger`, `neutral`; optional action button. | Title is a header. |
| `ErrorState` | `EmptyState` for failures with a retry button. | Error (danger tone), `offline`, `retrying` (button busy); localized defaults. | Every data screen uses it with a safe retry. |
| `Notice` | Inline message that keeps the form around it on screen (`ErrorState` replaces a whole screen, `Notice` does not): icon, `bodyStrong` title, `body` line and up to two `sm` buttons, on a soft tone panel with `radii.md`. | Tones `info`, `warning`, `danger`, `success`, each drawn with its verified `*Soft` background and `on*Soft` foreground (icon and text); actions are `primary` (first) and `secondary` (second), each with `loading` and `disabled`. | The whole panel is one announced element ("title. body") in a polite live region, role alert for `danger`. Used by the check-in flow for location and submit problems. |
| `OfflineBanner` | Warning strip (`warningSoft`) with the offline glyph, a title and a line. | `visible` is passed in. The app shows it globally through `ConnectivityBanner` (`src/features/system/`, wraps the navigator in the root layout): while the connectivity source reports offline the banner sits above the app, occupies the status-bar area (content below gets a zero top inset) and disappears when the connection returns. | Role alert, polite live region. |
| `Toast`, `ToastProvider`, `useToast()`, `OverlayToast` | One toast at the top under the safe-area inset, so the keyboard and tab bar never cover it. `show({ message, tone, durationMs, actionLabel, onAction })` and `dismiss()`. | Tones `neutral` (`inverse`), `success`, `error` (`danger`), `info`, each with `textInverse`. Auto-dismiss after 4000 ms by default, replaced by the next toast, dismiss button or one action. Fades in (instant under reduce motion). | Announced through `announceForAccessibility`; role alert. The provider is mounted in the root layout. **Above overlays:** a `Modal` draws in its own native window, so `Dialog`, `BottomSheet` (and `ActionSheet`) and the celebration each mount an `OverlayToast` inside their `Modal`; the most recently opened overlay shows the toast and the root one stays hidden, so exactly one toast is on screen. Any new Modal-based overlay must include `<OverlayToast />`. |
| `PermissionPrompt` | Explains a permission before asking (PERM-2) and what to do after a refusal (PERM-4): `EmptyState` with a kind icon (location, camera, photos, notifications), title and body per `kind` and `state`, one action and an optional "Not now" ghost button. | `state` `undetermined` (rationale, "Continue" asks), `denied` (what is missing, "Try again" asks), `blocked` (how to turn it on, "Open settings"). `busy` shows the button's busy state; `onNotNow` only when the feature works without it. | Strings are `permissions.<kind>.*` in both languages. Pair with `usePermission()` and `openAppSettings()` from `src/lib/permissions`. |
| `Celebration` (`CelebrationProvider`, `useCelebration()`), `Confetti` | Full-screen reward overlay: scrim, art slot, headline, optional hero value, subtitle, detail, sequence step, a dismiss button and an optional skip-all control, with custom Reanimated confetti. See section 7.4. | Queue of several celebrations, reduce motion (static, no confetti), dismiss by button, back or escape gesture. | Title announced; modal view; the toast stays visible above it. |
| `ErrorFallback`, `AppErrorBoundary` | The calm screen for a render crash (`src/features/system/error-boundary.tsx`): `Screen` with a danger `EmptyState` and a "Try again" action that re-mounts the app. | The root layout wraps the app in `AppErrorBoundary` and exports Expo Router's `ErrorBoundary`, which brings its own theme and language. Never shows a stack trace; development builds add the error message in `caption` text. | Strings `boundary.*`. |
| `ApiErrorState` | `ErrorState` fed with a failed request (`src/features/system/api-error-state.tsx`): the localized message for the error code, the offline presentation when the device is offline or the request never reached the server, and a retry. | Takes `error`, `onRetry`, `retrying`, optional `title`. | Raw server text is never shown. |
| `Dialog` | Centered modal on the scrim: title, message, optional children, cancel and confirm buttons (wrap on large fonts). | `destructive` (danger confirm), `loading` (blocks both buttons and back), `hideCancel`. Android back and tap outside cancel. | Header title, modal view, escape gesture. Closing is the caller's job. |
| `BottomSheet` | Modal sheet with a grab handle, optional title, scrolling content, `xl` top radii, `high` elevation. Slides over `slow` (exit `base`) with the section 7.2 easings; fade only under reduce motion. | Scrim tap, back, and a swipe down on the grab handle close it (thresholds in section 7.3c; a shorter drag springs back; built on `PanResponder` so it works inside a `Modal` on both platforms; `shouldDismissSheet` is the tested rule, P6-03). Keyboard-aware. | Scrim is a labelled button; modal view with escape gesture. |
| `ActionSheet` | `BottomSheet` with an action list and a cancel button. | Actions with optional icon, `destructive` (danger), `disabled`. Choosing an action closes the sheet first, then runs it. | Rows are 52 pt buttons. |
| `ThemedRefreshControl` | Pull-to-refresh indicator in `primary` on `surface`; pass as `refreshControl` to `Screen` or a list. | Refreshing or idle. | `refreshColors()` exposes the token mapping. |

Design decisions made while building the library are recorded in the P1-02 report as proposed
decisions (animation library, overlay approach, toast placement, Checkbox and Radio).

### 9.6 Domain components (later tasks)

Inventory for later tasks; each is composed from the components above.

- **Built (P3-06):** `CheckInCard` and `CheckInCardsSkeleton` (`src/features/checkin/check-in-card.tsx`), the one card for a check-in in the journal, the place list, the detail and later the feed and other profiles. It reads the `CheckInFields` fragment (`src/features/checkin/checkin-operations.ts`: id, caption, `createdAt`, `editedAt`, `viewerCanEdit`, `viewerCanDelete`, the author with avatar, the place card fields and the photos), so every list and the detail share one complete cache entry per check-in. A `Card` (`md` padding, `md` gap) holds, top to bottom: the **header** (author `Avatar` `md`, name in `bodyStrong`, then `@username` in `caption` `textSecondary` (FEED-2), then one wrapping row in `caption` `textSecondary`: the relative time ("3 hours ago", drawn only while the item is younger than four weeks, `check-in-<id>-when`), the exact date and time in the device's time zone ("Nov 20, 2026 at 2:05 PM" / "20 Kas 2026, 14:05", always drawn, `format.dateTime`, `check-in-<id>-datetime`) and the "Edited" marker; the marker is a `pencil-outline` glyph plus the word and appears only when `editedAt` is set), the **photos** (`PhotoCarousel`), the **caption** (`body`, clamped to three lines in the `list` variant, whole and selectable in the `detail` variant), the **place line** (`map-marker-outline` glyph in `primary`, the place name in `label` `primary`, district and province in `caption`) and a `footer` slot under them. Variants: `list` (header and caption each open the check-in, thumbnails) and `detail` (display photos, the header becomes an author link when `onPressAuthor` is given); `showPlace={false}` drops the place line where the place is the screen. No photo, one photo and many photos share this layout; the photo area simply is not there without photos. Nothing in the card is a permission: edit and delete live on the detail screen and follow the server's flags. Each part is its own control (header, caption, place, every photo) with its own role and label ("Open check-in by Ada Lovelace, @ada, 2 days ago, Nov 20, 2026 at 2:05 PM"; the author link reads "Ada Lovelace, @ada, 2 days ago, Nov 20, 2026 at 2:05 PM. Open profile", "Galata Tower, Beyoğlu, Istanbul. Open place", "Photo 2 of 3. Open full screen"), so assistive technology reaches all of them. The `footer` slot carries `CheckInCardFooter` in the feed (see below). `onPressAuthor` now works in both variants: in the `list` variant it turns the header into a link to the author’s profile instead of "open the check-in" (the feed: the caption and the comments entry open the check-in). Defaults navigate by route (`routes.checkIn`, `routes.place`, `routes.checkInPhotos(id, index)`); callers may pass `onPress`, `onPressPlace`, `onOpenPhoto`.
- **Built (P3-06):** `PhotoCarousel` (`src/features/checkin/photo-carousel.tsx`), FEED-5. A single photo fills the width as one pressable `CoverImage` at the 4:3 photo ratio (`aspectRatios.photo`, `md` radius). Several photos are a horizontal `FlatList` with paging: each page is exactly the measured width, so the card never changes height while paging. Under the photos a **page indicator**: one small dot per photo (`spacing.sm` square, `borderStrong`), the current one a longer `primary` pill (`spacing.lg` wide); it is decorative for assistive technology (every photo carries "Photo i of n"). The carousel measures its own width (`onLayout`) and shows the first photo until it knows it. Pressing a photo calls `onOpen(index)`. Photos use the thumbnail in lists and the display version on the detail; both with the access token for the API host (`useMediaSource`).
- **Built (P3-06):** `PhotoViewer` and `ZoomableImage` (`src/features/checkin/photo-viewer.tsx`, `zoomable-image.tsx`, `zoom-math.ts`), FEED-6. A full-screen page on `inverse`: a top bar with a 44 pt `tonal` close `IconButton` and the position ("2 / 3", `numeralSmall`, `textInverse`) in its own row (never over a photo), then a paging `FlatList` of photos shown with `contain`, never cropped. **Gestures** (Gesture Handler 3 with its legacy `Gesture` builder, Reanimated shared values; all per-frame work is on the UI thread and React is told only when the zoomed state flips): pinch zooms about the point between the fingers from 1x up to `zoomLimits.maxScale` (4x), double tap jumps to `zoomLimits.doubleTapScale` (2.5x) about the tapped point and a second double tap returns to fit; a pinch that ends at or below fit size springs back to fit; while zoomed a drag pans the photo and can never show an edge (`zoom-math.ts`), paging is off and the dismiss swipe is off. At fit size a drag down or up past 18% of the height, or a flick faster than 900 points per second, dismisses the viewer; a shorter drag springs back (`dampingRatio` 0.8, 300 ms) and the backdrop fades with the drag. Zoom and settle animations are `base` (250 ms) with the strong ease-out; under reduce motion they take no time and the drag does not translate the page. The viewer has its own `GestureHandlerRootView`, because a screen presented as a full-screen modal does not always sit under the app's. Zoom limits are presentation values, not product rules.
- **Built (P3-05, extended P3-08):** `MapSurface` (`src/features/map/map-surface.tsx`, with `mapProvider()`), the one wrapper around the native map: a rounded `sunken` frame (`radii.md`, 16:9 by default; `fill` makes it square-cornered and fills its parent) holding a `react-native-maps` view. `interactive={false}` (default) is a **static preview**: no pan, zoom, rotate or tilt, touches pass through to the screen behind it, Android lite mode, and the frame is one labelled image for assistive technology. `interactive` is for the visit map. Two ways to draw markers: `points` (plain system pins in `primary`, the place preview) and `markers` (designed `MapMarker` and cluster markers, below), pressed through `onMarkerPress`. `initialRegion` sets where the map starts; `onRegionChange` reports where a gesture or animation ended; a `ref` exposes `animateToRegion(region, durationMs)`. A designed marker is a custom view that the native map captures as a bitmap: `MarkerView` keeps it re-captured for `markerSettleMs` after it mounts and then stops (`tracksViewChanges`), which keeps hundreds of markers smooth, and a selected pin is rebuilt through its key. The location dot is never shown (`showsUserLocation={false}`, MAP-8). Provider: Google on Android always, on iOS only when the build carries an iOS key (`extra.googleMapsIos`), otherwise the system map. Screens never import `react-native-maps` directly; tests get a plain view from the global mock in `jest.setup.js` (`native-map`, and `native-map-marker`, which renders its content and passes `onPress`; `__mapApi` exposes the last props and `animateToRegion`).
- **Built (P3-08):** `MapMarker` and `ClusterMarker` (`src/features/map/map-marker.tsx`). **Place pin:** a 44 pt frame (the touch target) around an `avatarMd` disc filled `primary` with a `borderWidths.medium` `surface` ring and the category glyph (`categoryIcon`, `iconSm`, `textInverse`), so it reads on light, dark and satellite tiles; the **selected** place (its sheet is open) turns the disc `accent`. **Cluster marker:** a `surface` disc with a `borderWidths.ring` `primary` ring and the count in `numeralSmall` `primary`, so it cannot be mistaken for a pin; three sizes by count: under 10 `touchTarget`, under 100 `touchTarget + spacing.sm`, more `avatarLg` (`clusterTier`). Counts use the language's number format. Markers carry no shadow (a bitmap would clip it); the `surface` ring does the separating. Native map markers are not reachable by screen readers, so every place is also reachable from the place list of the regions sheet (section 10.6).
- **Built (P3-08, clustering):** `createClusterIndex` (`src/features/map/clustering.ts`) and the region helpers of `geo.ts`. Clustering is computed in JavaScript, on the device, for the current region (MAP-6): a **grid in the Web Mercator plane** with square cells of `clusterRadiusPoints` (56) screen points at the zoom level (`regionZoom` from the longitude span and the view width); the places of one cell become one cluster placed at their mean, one place stays a pin. It is one linear pass (no dependency, no tree to build; a few thousand places cost well under a millisecond per pass), the cells are fixed to the world so panning never regroups markers and only zooming does, and from zoom `clusterMaxZoom` (17, about 40 m) markers are never grouped. Only places inside the view plus a margin of `viewportMargin` view widths are clustered, so thousands of places never become thousands of native markers. Longitudes are measured on the circle (`fitRegion`, `regionBounds`, `inBounds`), so places either side of the antimeridian make a small region; they stay separate markers exactly at the seam. `zoomRegion` halves or doubles the span within `minRegionDelta` (about 220 m) and `maxLatitudeDelta`; `expandRegion` is where a tapped cluster goes: its places fitted, always closer than the current view. These are presentation values in `maps-settings.ts`, not rules.
- **Built (P3-08, parts):** `MapZoomControls` (two stacked 44 pt `tonal` `IconButton`s, "Zoom in" and "Zoom out", `mid` elevation, bottom right of the map; a control is disabled at its limit), `PlaceVisitsSheet` (the marker sheet), `RegionsSheet` (places, cities and countries lists), `VisitMapPreview` (the profile Overview map) and the hooks `useVisitMap`, `usePlaceVisits` and `useClusteredMarkers`, all in `src/features/map/`.
- **Built (P3-06, journal parts):** `useUserCheckIns(userId, skip)` (cursor-paged `userCheckIns`, newest first), `JournalEmpty` (skeleton while the first page loads, danger `Notice` with "Try again", or the designed empty state, with "Discover places" on the viewer's own journal) and `JournalFooter` (next-page skeleton, retry `Notice`, "Show more" button) in `src/features/checkin/`. They carry no owner logic: another profile (P4-07) passes its own `userId`; content hidden from the viewer arrives as an empty connection and the profile's `isContentHidden` tells the screen to say why. `useLoadMore` (`src/features/system/use-load-more.ts`) is the shared one-request-at-a-time next-page state of the journal and the place list.
- **Built (P3-04, P3-05):** `PlaceRow` and `PlaceRowsSkeleton` (`src/features/places/place-row.tsx`, P3-04): a pressable `Card` with the category icon in a `primarySoft` circle, the place name (`title3`), the category label and the address (or district and province) in `caption`, and the distance in `numeralSmall`; the card's label reads "name, category, where, distance away". `placeWhere()` picks the one line that says where a place is. Later place lists reuse it. Place-screen parts that are not shared: `PlaceHero`, `PlaceVisitCard`, `PlaceBadges` (`src/features/places/`); `PlaceCheckInItem` was replaced by `CheckInCard` in P3-06.
- **Built (P4-06):** `LikeButton`, `CheckInCardFooter`, `CheckInSocialSlot`, `UserRow`, `CommentRow`, `LoadMoreFooter` and the comment composer; their specs are in section 10.7.
- **Built (P4-10):** the safety screens (report, block, blocked users) in `src/features/safety/`; their specs are in section 10.11. `UserRow` takes any person with a name, username and avatar and an optional `onPress` (without it the row is plain content, as for a blocked user). `CommentRow` takes an `onReport`, and `PhotoViewer` an `onReport`.
- **Built (P4-07):** `FollowButton`, `RequestActions`, the `footer` slot of `UserRow` and the people and request screens; their specs are in section 10.8.
- **Built (P4-08):** `PlaceRow` gained `note`, `CityRow` (`src/features/city/city-row.tsx`), `NearbyOptIn` and the explore parts; their specs are in section 10.9.
- **Built (P4-09):** `NotificationRow`, `NotificationRowsSkeleton`, `NotificationBell` and `PushOptIn`; their specs are in section 10.10.
- **Built (P5-07):** `BadgeArt` (`src/ui/components/badge-art/`): any badge drawn as vector art from its artwork key, group, tier, state (`earned`, `locked`, `inProgress` with a 0 to 1 progress) and size (`sm`, `md`, `lg`, `xl`); props `name`, `monthLabel`, `decorative`; also exports `describeBadgeArt` and `resolveBadgeArt` (what is drawn, without drawing it) and `hometownArtworkKey`. Full specification in section 11. Uses `react-native-svg`.
- **Built (P5-08):** `Points`, `NotEligible` and `Rewards` (`src/features/checkin/result-parts.tsx`), `useResultCelebration` (queues the badge and challenge celebrations) and `useCountUp` (`src/features/checkin/`); specs in sections 10.3 and 10.3a. `Celebration` gained `detail`, `step`, `skipAllLabel`, `dismissAll()` and scrim-tap skipping (section 7.4).
- **Built (P5-10):** `ChallengeCard`, `RemainingTime` and `ChallengeCardsSkeleton` (`src/features/challenges/challenge-card.tsx`), `ChallengeEmblem` and the device record of celebrated completions; specs in section 10.13.
- **Built (P5-11):** `LeaderboardRow`, `Podium`, `ViewerRow`, `SpecialBadge` and `LeaderboardSkeleton` (`src/features/leaderboard/leaderboard-row.tsx`); specs in section 10.14.
- **Domain (later):** PointsBreakdown. (`Celebration` and `PermissionPrompt` exist since P1-04, section 9.5.)

### 9.6a Application infrastructure (P1-04)

Not components, but what every feature screen builds on (all in `mobile/src/lib/`):

| Module | What it gives screens |
|---|---|
| `api` | `normalizeError(error)` returns an `AppError { code, details, retryable }`; `useErrorMessage()` returns the localized message for any failure (every API_CONTRACT section 5 code plus `NETWORK_ERROR`, `UNKNOWN` and a fallback; details such as `retryAfterSeconds`, `distanceMeters` and `allowedMeters`, `maxAccuracyMeters` and `maxBytes` enrich the text). `createApiRuntime` builds the Apollo client with the auth link (bearer token, one shared refresh on `UNAUTHENTICATED`, one replay, sign-out when the refresh is rejected) and an authenticated `fetch` for REST. |
| `connectivity` | `ConnectivityProvider`, `useIsOffline()` and `useOnReconnect(callback)` (screens refetch what failed offline). The root layout also refetches every active query when the connection returns. |
| `push` | `PushService` (mockable) and its Expo adapter `createExpoPushService`: foreground handler, Android channel, Expo push token (empty without an EAS project id), received, tap and launch-tap events. Provided to screens by `PushProvider` in `features/notifications` (section 10.10). |
| `permissions` | One mockable helper per capability (`permissions.location`, `.camera`, `.photos`, `.notifications`) with the states `granted`, `denied`, `blocked`, `undetermined`; `usePermission(helper)`; `openAppSettings()`. |
| `location` | `useLocationService()` gives `{ permission, getPosition() }` behind the mockable `LocationService` interface (the Expo adapter is the only code that touches `expo-location`; tests provide a fake through `LocationServiceProvider`). `getPosition()` reads one fresh foreground fix (`Accuracy.High`, a technical timeout in `location-settings.ts`) with its accuracy (`null` when the device reports none) and the platform's mocked flag (`false` where the platform does not report it), and rejects with a `LocationError` whose `reason` is `permission`, `services-disabled`, `timeout` or `unavailable`. Never background tracking. Also in `lib`: `newUuid()` (`expo-crypto`, for `clientRequestId`), `withTimeout`, `useCountdown(seconds)` and `useDebouncedValue(value, ms)`. |
| `media` | `createAppImageService(cameraPermission)`: `pickFromLibrary({ maxCount, maxBytes? })`, `capture({ maxBytes? })`, `prepare(images)`; always JPEG, long edge bounded, values in `image-settings.ts`. |
| `format` | `useFormat()`: `points`, `number`, `distance`, `count(key, n)`, `date`, `time`, `dateTime`, `relative`. |
| `storage` | `TokenStore` (secure store in the app, memory in tests). `PreferenceStore` (AsyncStorage in the app, memory in tests): non-sensitive preferences that must be readable before sign-in, such as the chosen language. |
| `api` (REST and media) | `RestAccessProvider` (mounted by the root layout) gives screens `useRestAccess()`: the authenticated `fetch`, the REST base URL and the access token. `useMediaSource(url)` returns the image source for a server media URL: the URL exactly as returned (a relative one is resolved against the API base), plus the bearer token only for requests to the API host, never to another host. `ProfileAvatar` and `ProfileCover` (`features/profile/profile-images.tsx`) wrap `Avatar` and `CoverImage` with it. |
| `media` (upload) | `uploadMedia(authFetch, baseUrl, image)` posts one prepared image as the multipart part `file` to `POST /api/media` and rejects with the section 5 error (`MEDIA_INVALID`, `MEDIA_TOO_LARGE` with `maxBytes`, `RATE_LIMITED`, `NETWORK_ERROR`). `useImageService()` gives the app's image service; tests provide a mock through `ImageServiceProvider`. |
| `i18n` (language) | `useStoredLanguage()` applies the language chosen in Settings before the first render (the root layout waits for it); `saveLanguagePreference`, `loadLanguagePreference`. Every GraphQL request carries `Accept-Language` with the current app language, so server texts (`staticPage`) come back in it. |
| `text` | `foldForSearch` and `matchesSearch`: Turkish-aware matching (`İ`, `I`, `ı` and `i` are one letter; `ç ğ ö ş ü` and accents match their plain forms). Search only, never display. |
| Screen helpers (`features/system`) | `DataState` renders the four data states (skeleton, offline or error with retry, content kept while a refresh fails) and refetches by itself when the connection returns; `useRefresh` drives pull to refresh; `useSingleFlight` ignores a second tap while a request runs; `useLeaveGuard(dirty)` holds back navigation with unsaved edits and exposes the discard dialog state; it is built on Expo Router's `usePreventRemove` (SDK 58 has no `beforeRemove` event; the first version listened for that event and never fired, found and fixed in P6-03). Used by Edit profile, Edit check-in and the check-in flow (compose draft). |

### 9.7 Development gallery

`app/dev/gallery.tsx` (route `/dev/gallery`, screen in `src/features/dev/gallery-screen.tsx`)
renders every component in every state for visual review. It exists only in development: with
`__DEV__` false the route redirects to `/`, and the only link to it (the "Component gallery
(dev)" button on the sample status screen at `/dev/status`) renders nothing. Its copy is English because it is
not part of the product.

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
| Gamification | Badge collection, Badge detail, Challenges (Active, Completed, Past), Leaderboard | §18–22 |
| Notifications | Notification center | §23 |
| Settings | Settings home, Account info, Change password, Privacy, Notification preferences, Language, Blocked users, Help and support, Send feedback, Privacy policy, Terms of use, Delete account | §25 |
| Safety | Report dialog, Block confirmation | §27 |

### 10.1 Route map (P1-03)

Route files in `mobile/app/` are thin: each re-exports (or wraps) a screen from
`mobile/src/features/<feature>/`. Folder names in parentheses are route groups and never appear
in a URL. `mobile/src/lib/routes.ts` holds every path as a typed builder; the route-map test
(`src/features/shell/route-map.test.tsx`) opens every path below. Deep links use the scheme
`gezgin://` plus the path (`gezgin://place/<placeId>`). A signed-out user opening a signed-in
link lands on Intro; a signed-in user opening an auth link lands on Home.

**Signed out** (`app/(auth)/`, Stack, header hidden on Intro):

| Screen | Path | File | Feature screen |
|---|---|---|---|
| Intro | `/intro` | `(auth)/intro.tsx` | `auth/intro-screen` |
| Sign in | `/sign-in` | `(auth)/sign-in.tsx` | `auth/auth-screens` |
| Register | `/register` | `(auth)/register.tsx` | `auth/auth-screens` |
| Verify email | `/verify-email` | `(auth)/verify-email.tsx` | `auth/auth-screens` |
| Forgot password | `/forgot-password` | `(auth)/forgot-password.tsx` | `auth/auth-screens` |
| Reset password | `/reset-password?email=` (the code is typed, not linked) | `(auth)/reset-password.tsx` | `auth/auth-screens` |

**Signed-out screens (P2-03).** Intro shows the wordmark glyph, the display headline, three
feature rows (icon in a `surface` tile, `bodyStrong` title, `textSecondary` line) and the two
buttons. Every form uses `AuthFormScreen` (`features/auth/auth-form-parts`): native back header
with an empty title, a `title1` heading, optional `bodyLarge` subtitle, `FormField`s, a
`FormBanner` for failures that belong to no field, the primary `lg` submit button (loading
state, no double submit) and a ghost footer link. Verify email and Reset password show
`ResendCode`: a secondary button that reads "Send a new code in N s" while the server's wait
runs (from `resendCooldownSeconds` or `retryAfterSeconds`, held in `cooldown-store`), and turns
primary after `CODE_EXPIRED` or `TOO_MANY_ATTEMPTS`. Verify and Reset ask for the email only when
it was not passed in the route (sign-in with a username cannot know it). Code fields use the
number pad, `oneTimeCode` autofill and keep digits only, so pasted codes work. Client
validation (`auth-schemas.ts`) mirrors BR-16 for feedback on blur; field messages in form state
are i18n keys translated by `FormField`.

**Tabs** (`app/(app)/(tabs)/`, JavaScript `Tabs` with the `TabBar` component):

| Screen | Path | File | Feature screen |
|---|---|---|---|
| Home feed | `/` | `(tabs)/index.tsx` | `feed/home-screen` (wordmark, notification bell, Challenges entry, the feed of check-in cards; section 10.7) |
| Explore | `/explore` | `(tabs)/explore.tsx` | `explore/explore-screen` (section 10.9) |
| Check-in (action) | `/check-in` redirects to `/new-check-in`; the bar opens the flow directly | `(tabs)/check-in.tsx` | none (action) |
| Leaderboard (audience and period controls in the screen) | `/leaderboard` | `(tabs)/leaderboard.tsx` | `leaderboard/leaderboard-screen` (built in P5-11, section 10.14) |
| Profile (own: Overview, Check-ins) | `/profile` | `(tabs)/profile.tsx` | `profile/profile-screen` |

**Check-in** (modal stack `app/(app)/new-check-in/`, layout `checkin/check-in-flow-layout`; the
close button dismisses the whole modal):

| Screen | Path | File |
|---|---|---|
| Nearby places and search | `/new-check-in` | `new-check-in/index.tsx` |
| Compose | `/new-check-in/compose?placeId=` | `new-check-in/compose.tsx` |
| Result (the celebration arrives with P5-08) | `/new-check-in/result?checkInId=` | `new-check-in/result.tsx` |
| Check-in detail with comments | `/check-in/[checkInId]` | `check-in/[checkInId]/index.tsx` |
| Edit check-in | `/check-in/[checkInId]/edit` | `check-in/[checkInId]/edit.tsx` |
| Likers | `/check-in/[checkInId]/likers` | `check-in/[checkInId]/likers.tsx` |
| Photo viewer | `/check-in/[checkInId]/photos` | `check-in/[checkInId]/photos.tsx` |

**Places**

| Screen | Path | File |
|---|---|---|
| Place detail | `/place/[placeId]` | `place/[placeId].tsx` |
| Explore section ("see all") | `/explore/[kind]` (`nearby`, `popular`, `badge-places`) | `explore/[kind].tsx` |
| City page | `/city/[cityCode]` | `city/[cityCode].tsx` |
| Search results (users, places, cities) | `/search?q=` | `search.tsx` |

**Profile**

| Screen | Path | File |
|---|---|---|
| Profile of another user | `/user/[userId]` | `user/[userId]/index.tsx` |
| Edit profile | `/profile/edit` | `profile/edit.tsx` |
| Hometown picker | `/profile/hometown` | `profile/hometown.tsx` |
| Followers | `/user/[userId]/followers` | `user/[userId]/followers.tsx` |
| Following | `/user/[userId]/following` | `user/[userId]/following.tsx` |
| Follow requests | `/follow-requests` | `follow-requests.tsx` |
| Visit map | `/user/[userId]/map` | `user/[userId]/map.tsx` |
| Statistics | `/user/[userId]/statistics` | `user/[userId]/statistics.tsx` |

**Gamification and notifications**

| Screen | Path | File |
|---|---|---|
| Badge collection | `/badges` | `badges.tsx` |
| Badge detail | `/badge/[badgeId]` | `badge/[badgeId].tsx` |
| Challenges (Active, Completed, Past in-screen tabs) | `/challenges` | `challenges.tsx` (built in P5-10, section 10.13) |
| Notification center | `/notifications` | `notifications.tsx` |

**Settings** (files under `app/(app)/settings/`)

| Screen | Path |
|---|---|
| Settings home | `/settings` (`index.tsx`) |
| Account info | `/settings/account` |
| Change password | `/settings/password` |
| Privacy | `/settings/privacy` |
| Notification preferences | `/settings/notifications` |
| Language | `/settings/language` |
| Blocked users | `/settings/blocked-users` |
| Help and support | `/settings/help` |
| Send feedback | `/settings/feedback` |
| Privacy policy | `/settings/privacy-policy` |
| Terms of use | `/settings/terms` |
| Delete account | `/settings/delete-account` |

**Safety** (modal routes in `app/(app)/`, closed with the header close button)

| Screen | Path | File |
|---|---|---|
| Report dialog | `/report?targetType=&targetId=` | `report.tsx` |
| Block confirmation | `/block/[userId]` | `block/[userId].tsx` |

Decisions recorded here:

- **Tabs.** JavaScript `Tabs` with a custom `tabBar`, not native tabs: native tab bars cannot
  render a raised center action with the accent disc and `surface` ring on both platforms. The
  center slot is an action: it pushes `/new-check-in` and is never a selected tab.
- **Report and Block** are modal routes (deep-linkable, testable, one close behavior), opened
  from the more menu (`ActionSheet`) of another user's profile and of a check-in, from a comment's
  flag button and from the photo viewer. Their bodies are built (P4-10, section 10.11).
- **Merged or split.** Profile Overview and Check-ins are in-screen `Tabs` of one route; the
  Challenges Active, Completed and Past views are in-screen `Tabs` of one route. Visit map,
  Statistics, Followers and Following are user-scoped (`/user/[userId]/...`) so they can show
  any visible profile; the own-profile entries pass the session user id.
- **Entry points.** Every route has an in-app entry (the checklist in section 10.15 names it);
  deep links are an addition, never the only way in. The only paths without a link are
  `/dev/gallery` and `/dev/status`, which exist in development builds only.
- **Auth gate.** `Stack.Protected` in the root layout: `(auth)` exists only while the session is
  `signedOut`, `(app)` only while `signedIn`; `loading` renders nothing and the splash screen
  stays. The session store is `features/auth/session-store` (`useSession()` with `signIn`,
  `signOut` and `markUnreachable`); its source is `createRestoredSession` (stored tokens plus the
  `me` query, P2-03). `unreachable` means tokens exist but the server could not be asked at
  startup: both guards stay closed and the root layout shows `SessionUnreachable` (offline
  `ErrorState` with "Try again"); the tokens are never wiped by a network failure. There is no
  development sign-in shortcut any more.
- **Headers.** Pushed screens use the native stack header styled from tokens (canvas background,
  `title3` display title, `primary` back chevron); tab screens draw `ScreenHeader` themselves.
- **Placeholder bodies.** None remain (P6-03). `PlaceholderScreen` and its "coming soon" copy were
  deleted; `screens.<id>.title` in the locale files is the header title of a screen and nothing
  else (a test pins that every `screens` entry holds only a title, in both languages).
- **Unknown links.** `app/+not-found.tsx` replaces the router's development page: a localized
  "This page does not exist" state with one action that goes to the start (Home when signed in,
  the Intro when signed out; the auth gate decides).

### 10.2 Profile and settings (P2-06)

The placeholders of these screens are replaced; the route files are unchanged. Each screen has
a skeleton, an offline or error state with a safe retry, and keeps its `screen-<id>` test id in
every state. Data comes from the `OwnProfile` query (`me` with `profile`); every profile
mutation answers with `{ user, account }`, so the cache stays consistent without refetching.

| Screen | Contents and behavior |
|---|---|
| Own profile (`profile/profile-screen`) | Header (`ProfileHeader`): cover, avatar overlapping the cover's lower edge (`avatarXl`, `ring`), name (`title1`), `@username`, bio, hometown as an `accent` `Tag` with the province name and the province plate `BadgeArt` beside it (P5-09), social links as `Chip`s that open the link, a 2 by 2 grid of `StatTile`s (followers, following, places, points; the first two open their lists, P4-07) and the Edit profile button (the header takes its actions as a slot, `actions`). In-screen `Tabs`: **Overview** has a card per section (badges and progress, hometown, visit map, statistics, special achievements); the server's counts are shown, every section is real since P5-09 (see 10.12) and holds a quiet `sunken` empty line when there is nothing yet. **Check-ins** is the paginated travel journal of section 10.5 (PRF-4). Pull to refresh (also the journal on its tab); the settings button and the Challenges entry work in every state. The screen is one `FlatList`: the header and the Overview are its header, the journal cards are its rows. **Overview map (P3-08):** the "Visit map" section shows `VisitMapPreview`: a static `MapSurface` (16:9) fitted around every visited place with clustered markers and the line "12 places, 4 cities, 2 countries"; the whole preview and the section's "Open" action open the visit map. States: a block skeleton while loading, a danger `Notice` with "Try again", the section's designed empty line when there are no visits, a quiet "private" line when the content is hidden. It reloads when the profile is seen again. |
| Edit profile (`profile/edit-profile-screen`) | `ProfilePhotoEditor` (camera button on the cover and on the avatar opens an `ActionSheet`: library, camera, remove; the photo is optimized by the image service, uploaded to `POST /api/media` and kept as a pending change; a busy overlay and "Uploading photo" label show progress, errors are mapped from the code with a Retry button for repeatable ones; the camera permission prompt appears in a `BottomSheet`). Fields: first and last name, username (`USERNAME_TAKEN` on the field), bio with a counter (UX mirror of the 160 limit), hometown row, one https link per platform. Save sends only what changed (`updateProfile`, then `setSocialLinks`), so a retry after a partial failure never repeats a step. Leaving with unsaved edits asks "Discard your changes?". |
| Hometown picker (`profile/hometown-screen`) | `SearchField` with Turkish-aware matching over the 81 provinces from the `provinces` query, a "Remove my hometown" action when one is set, the current choice checked. Choosing saves at once (`setHometown`) and goes back; failures stay on the screen with a toast. |
| Settings home | Groups (account, app, about, danger zone), Edit profile first, Sign out below. |
| Account info | Name, username, email (with a "Verified" tag) and member-since date, read-only, with a link to Edit profile. |
| Change password | Current, new and confirmation fields (BR-16.4 rules for immediate feedback); `INVALID_CREDENTIALS` appears on the current-password field; success toast and back. |
| Privacy | A switch for the private account with the effect of each state in plain words (BR-12.7); going public asks first because it accepts waiting follow requests (BR-12.6). While private, the list of effects ends with that same rule ("If you make your account public, follow requests that are waiting are accepted automatically"), so it is known before the question comes. The switch shows the new value at once and returns to the old one with a toast if saving fails. |
| Notification preferences | One `Switch` row per type from the server (all eight, localized name and description; they control push only, BR-15.5, see section 10.10). Optimistic: the switch flips at once and rolls back with a toast on failure. |
| Language | Türkçe and English as radio-style rows. The app switches at once, the choice is stored on the device and saved with `setLanguage`; cached `staticPage` text is dropped. |
| Blocked users | Built in P4-10, see section 10.11. |
| Help and support, Privacy policy, Terms of use | `staticPage` text in the app language: a paragraph that starts with "# " is a heading (`title3`, header role), the rest is body text; "last updated" line; Help links to Send feedback. |
| Send feedback | `TextArea` with a counter (UX mirror of 2000), the app version from `expo-constants`, a thank-you state, `RATE_LIMITED` with the wait shown and the draft kept. |
| Delete account | Consequences card, then a confirmation `Dialog`, then the password step; `INVALID_CREDENTIALS` on the password field; only after the server confirmed are tokens and cache cleared and the app signed out. |

Decisions recorded here: a photo upload is one request with a busy state (the fetch API reports
no progress); the language chosen in Settings wins over the account language on this device;
the hometown picker saves on tap rather than through an extra Save button.

**Development-only routes** (`Stack.Protected guard={__DEV__}`; the route files also redirect to
`/` when `__DEV__` is false):

| Route | File | Purpose |
|---|---|---|
| `/dev/gallery` | `app/dev/gallery.tsx` | Component gallery of section 9.7 |
| `/dev/status` | `app/dev/status.tsx` | Sample server status screen (`ping` query) |

### 10.3 Check-in flow (P3-04)

The three screens of the modal stack replace their placeholders; the route files are unchanged
(`features/checkin/{nearby,compose,result}-screen.tsx`). Each keeps its `screen-nearby`,
`screen-compose` or `screen-result` test id in every state. Every limit on these screens
(photo count, caption length, upload size, radius, accuracy, points) comes from the server:
`checkInRules` and the error details. A guard test fails when the check-in code binds a number
to a rule-like name.

**Flow.** Central action, then Nearby (foreground location permission, position, list and
search), then Compose (caption, photos, share), then Result. Compose is replaced by Result, which
has no back button and no swipe-back, so a saved check-in cannot be submitted again from the
form. The header close button dismisses the whole modal at any step and drops the compose
session; the next check-in starts with a new `clientRequestId`.

| Screen | Contents | States |
|---|---|---|
| Nearby (`/new-check-in`) | `SearchField` over a list of `PlaceRow` cards in the order the server returns (nearest first), with a `title3` heading. Pressing a place opens Compose for it. Pull to refresh reads the position again and refetches. The search sends `nearbyPlaces(query)` after a pause in typing (`searchDebounceMs`, a technical value). | **Permission:** `PermissionPrompt` for location: rationale before the system dialog, "Try again" after a refusal, "Open settings" when blocked. **Locating:** skeleton. **Location problem:** `Notice` (warning) per reason: switched off, timed out, unavailable, with "Try again" and "Open settings". **Loading:** skeleton rows. **Empty:** "No places nearby" with "Look again". **No match** for a search: names the query, "Clear search". **Short query:** the server answers `VALIDATION_FAILED` while the text is too short; the screen shows "Keep typing" instead of an error. **Error and offline:** `ApiErrorState` with a safe retry; refetches by itself when the connection returns. |
| Compose (`/new-check-in/compose?placeId=`) | Place summary `Card` (category icon in a `primarySoft` circle, name in `title2`, category, where, "Change place" ghost button that goes back). `TextArea` for the caption with the live `count / limit` counter (limit from `checkInRules`). Photos: a horizontal strip of 4:3 previews (`CoverImage`, 128 wide) in the order they were added, each with a corner remove button and an options `ActionSheet` (retry a failed upload, replace from library, replace with a new photo, remove); "Camera" and "Library" buttons while there is room, and a note when the maximum is reached; the camera permission appears in a `BottomSheet`. Primary `lg` "Share check-in" button. | **Waiting:** skeleton until both the place and `checkInRules` are known (no number is assumed). **Place gone:** `PLACE_NOT_FOUND` shows "This place is not available" with "Choose another place". **Error and offline:** `ApiErrorState` with retry. **Photo tile:** uploading (spinner on the scrim), failed (alert glyph and "Upload failed" on the scrim), uploaded. A failed upload never touches the caption or the other photos; the submit button stays disabled with the reason until the photo is retried or removed. **Picker notice:** a rejected image (too large, not an image) is explained under the strip. **Submitting:** the button is busy and further presses are ignored. |
| Compose problems (`Notice` above the button; the form stays) | Each failure of a share attempt is a designed notice with its own icon, title and actions: **too far** (`TOO_FAR_FROM_PLACE`: distance and allowed distance from the error details; "Check again", "Choose another place"), **inaccurate location** (`LOCATION_INACCURATE`: the accuracy needed, from `maxAccuracyMeters`; "Check again"), **location required** (`LOCATION_REQUIRED`), **place gone** (`PLACE_NOT_FOUND`), **rate limited** (`RATE_LIMITED`: the wait from `retryAfterSeconds`, and the button counts down "Try again in 3 s" before it enables), **no connection** or timeout (`NETWORK_ERROR`: "Your caption and photos are kept", "Try again"), **validation** (`VALIDATION_FAILED`, cleared as soon as the caption or photos change), a generic notice for anything else (retry only when the error is retryable), and the four **location** failures (permission, switched off, timeout, unavailable) which stop before any request is sent. | The position is read again for every attempt. Every attempt of one compose session sends the same `clientRequestId` (a UUID from `expo-crypto`, made when the session starts), so a retry after a lost answer returns the original result (`isReplay`) instead of a second check-in. A request with no answer after `submitTimeoutMs` (technical) is treated as lost and offers the same retry. |
| Result (`/new-check-in/result?checkInId=`) | Hero: place category glyph in an `accentSoft` circle, "Check-in shared" in `display`, "You checked in at {place}", the caption. Scoring: a success `Tag` "Counts toward points and badges", or a `Card` "No points for this check-in" (`NotEligible`) with a friendly reason that says the check-in is saved but earns no points, never a number or an accusation (`SAME_PLACE_COOLDOWN`, `IMPLAUSIBLE_TRAVEL`, `MOCKED_LOCATION`, a neutral line for a reason this version does not know); a check-in without points never celebrates. **Points earned** (`Points`): one row per server line (localized name for `CHECKIN_BASE`, `CHECKIN_WITH_PHOTO`, `FIRST_VISIT_PLACE`, `FIRST_VISIT_CITY`, `FIRST_VISIT_COUNTRY`, and the badge, challenge and adjustment reasons, with a neutral fallback) and the total in `numeral` `accent`; the total counts up from 0 to the number the server returned over `countUpMs` (900) in whole numbers with a `bouncy` scale pop, and its spoken label is always the final total. **Reward sections** (`Rewards`), each left out while empty and shown after the celebrations: **New badges** (`ListItem` with `BadgeArt` `sm`, name, description, a `+points` `Tag`; pressing opens the badge), **Challenges completed** (trophy glyph, title, description, `+points` `Tag`; opens the challenges), **Challenge progress** (`ProgressBar` and "1 of 3"), and an "Open challenges" ghost button when any challenge is shown. "Done" closes the flow; "View check-in" closes it and opens the check-in; a badge or the challenges also close the flow first. | **Celebrations:** see 10.3a. **Result gone** (deep link, app restarted): "This result is no longer available" with "View check-in". |

#### 10.3a Result celebration (P5-08)

The result is on screen first (hero, the count-up of the points). After `celebrationLeadMs` (1100, about the count-up plus a beat) the screen queues one celebration per achievement through `useCelebration()`: **new badges first (in the order the server returned them), then completed challenges**. A badge celebration shows `BadgeArt` `xl`, "New badge", the badge name, its description and `+reward`; a challenge celebration shows a trophy emblem in an `accentSoft` circle, "Challenge completed", the title, the condition text and `+reward`. They play one at a time with the section 7.4 choreography and confetti. With more than one, each shows "1 of 3", a "Next" button and "Skip all"; the last shows "Continue". Ways to skip: the dismiss button after `settle`, a tap on the scrim after the `title` step, "Skip all" at once, Android back and the escape gesture. The reward sections and the challenge progress are not on the screen while celebrations play; they appear, in that order, when the last one closes, so the progress is always the last thing shown. Screen readers hear each celebration announced in order; when the sequence ends, focus moves to the first reward section.

- **Reduce motion (7.5).** The same content in the same order, with no confetti, no count-up and no pop: the total is final at once, the first celebration follows as soon as the setting is known, cross-faded, and its buttons work immediately.
- **Replay (`isReplay`).** The breakdown and every list are shown exactly as returned, but nothing celebrates again and nothing counts up: the reward sections are on the screen from the start. A replay can mean the first answer was lost, so the badges and challenges stay visible and tappable instead of vanishing.
- **Once per result.** The id of the celebrated check-in is kept in the compose store (`celebratedId`), so a remount never plays the same celebration twice.
- **Presentation timings** (`result-settings.ts`: `countUpMs`, `countUpTickMs`, `celebrationLeadMs`) are not rules. Every amount shown is the server's; the count-up only interpolates the displayed number.

Decisions recorded here: the compose session lives in a store (`compose-store`) for exactly
as long as the flow is open, so a failed upload, a retry or going back to the list keeps the
draft; photos upload as soon as they are chosen and the media ids are sent in display order;
there is no reordering beyond replace and remove; the result is read from that store (the
`CheckInResult` is only returned once); `place(id)` is answered from the cache when the nearby
list already loaded the place; the name search uses `nearbyPlaces(query)` (`searchPlaces`
belongs to Explore).

### 10.4 Place detail (P3-05)

`/place/[placeId]`, opened from place rows, search and (later) markers. One `FlatList` under a
native header titled with the place name; the header block is the list's header, the check-ins
are its rows. Everything viewer-relative (`viewerVisitCount`, first and last visit, `grantsBadge`,
`obtainableBadges`, which check-ins appear) comes from the server and is never inferred.

| Block | Contents | States |
|---|---|---|
| Hero | `CoverImage` 16:9 with the provider **attribution** in `caption` under it, or the designed **fallback** (category glyph, `xl`, on `primarySoft`; every Google place has no photo). Name in `title1` (header), category `Tag` with its glyph, address in `body`, then locality, province and country in `textSecondary` (country name from `Intl.DisplayNames`, the code when the runtime lacks it). | Photo, no photo, photo that fails (`CoverImage` failure glyph). |
| Check-in action | Primary `lg` full-width "Check in here" that opens Compose for this place. Eligibility (distance, limits) is the server's: the flow explains refusals. | Always shown. |
| Visit card | `Card` with a circle glyph, `title3` text and facts. **Never visited:** neutral circle, "You haven't been here yet" and a line on how to add it. **Visited:** `successSoft` circle with a check marker, "Visited once / n times", then "First visit" and "Last visit" dates. | Never visited, visited. |
| Map preview | `MapSurface` (section 9.6), static, centered on the place with one marker, labelled "Map showing {place}". | Frame is `sunken` until tiles draw; without a key the map is blank but the frame, label and layout hold. |
| Badges | `title3` "Badges". **Grants a badge** (`grantsBadge`): `accentSoft` panel, "A badge can be earned here" and a line (without names while `obtainableBadges` is empty, which is the case until Phase 5); each named badge is a row with its `BadgeArt` (size `sm`, decorative: the row carries the label; section 11), name, "+n points" and a tier `Tag` (`Standard` neutral, `Special` accent; an unknown tier shows no tag). **Names but no landmark badge** (a city badge): same rows on a `sunken` panel. **Nothing linked:** one quiet `textSecondary` line. | Grants with and without names, list only, none. |
| Check-ins | `title3` "Check-ins here", then `CheckInCard` rows (`list` variant, without the place line), newest first, as the server lets the viewer see them. Cursor pagination: reaching the end of the list loads the next page, and a "Show more" secondary button does the same (one request at a time). | **Loading:** two skeleton cards. **Empty:** "No check-ins to show yet". **List error:** danger `Notice` with "Try again" that retries only the list. **Next page loading:** skeleton card under the loaded items. **Next page error:** danger `Notice` with "Try again" under the loaded items, which stay. |

Screen states: **loading** (skeleton shaped like the hero, name, button and visit card),
**error** (`ApiErrorState` with a safe retry; `PLACE_NOT_FOUND` reads "We could not find this
place."), **offline** (the offline panel; refetches by itself when the connection returns).
**Pull to refresh** reloads the place and the check-ins (back to the first page). The screen
also reloads both when it regains focus after another screen was on top of it, so a check-in
just made shows in the visit count and the list.

Cache: `Query.placeCheckIns` is one list per `placeId` (`keyArgs`); a page with a cursor is
appended, a first page replaces the list. `Query.place` is answered from the cache when the
place is known but the detail fields are still fetched.

### 10.5 Check-ins: journal, detail, edit and photos (P3-06)

The check-in is a first-class object. Its card (section 9.6) appears in the profile journal, the
place list and the detail; the detail, edit and photo routes replace their placeholders and keep
their route files and `screen-checkInDetail`, `screen-checkInEdit` and `screen-photoViewer` test
ids in every state. Edit and delete appear only when the server says so (`viewerCanEdit`,
`viewerCanDelete`); the app never compares ids to decide a permission.

| Screen | Contents | States |
|---|---|---|
| Journal (profile tab **Check-ins**) | `CheckInCard` rows (`list` variant) of `userCheckIns(userId)`, newest first, 20 per page by the server's default. Reaching the end loads the next page and a "Show more" secondary button does the same (one request at a time). Pull to refresh reloads the profile and the first page of the journal; the tab also reloads when the screen is seen again after another one was on top (a check-in just made, edited or deleted). The query only runs while the tab is open. | **Loading:** two skeleton cards. **Empty:** "No check-ins yet" with "Discover places". **First page error:** danger `Notice` "Your check-ins could not be loaded" with "Try again" (without a profile, the profile's own error and retry apply). **Next page loading / error:** skeleton card or danger `Notice` with "Try again" under the cards, which stay. Another user's journal (P4-07) reuses `useUserCheckIns`, `JournalEmpty` and `JournalFooter` with its `userId`; hidden content is an empty connection plus `User.isContentHidden`. |
| Check-in detail (`/check-in/[checkInId]`) | Native header "Check-in". The `detail` `CheckInCard`: author header as a link (own profile tab for the viewer's own check-in, `/user/[id]` for others), the carousel with display photos, the whole caption, the place line as a link. Then the social slot (`CheckInSocialSlot`, section 10.7: the like button, the likers entry, the comment count and the comments), then **Edit** (secondary) and **Delete** (destructive) side by side, each only when its own flag is true. A header more-menu with "Report" appears when the server does not let the viewer edit the check-in. **Delete** opens a `Dialog` "Delete this check-in?" (what it undoes, "This cannot be undone"; "Delete" destructive, "Keep it"); on success the check-in leaves every cached list (journal, place list), the profile counters and points come from `DeleteCheckInPayload.user`, a "Check-in deleted" toast shows and the screen goes back (to the profile when there is no history). The cached entry is evicted when the screen is gone, so a stale link reads "not available". | **Loading:** a skeleton card (cached check-ins show at once). **Not available** (`NOT_FOUND`: deleted or hidden): "This check-in is not available" with "Go back". **Error and offline:** `ApiErrorState` with a safe retry. **Deleting:** the dialog's button is busy and nothing can be dismissed. **Delete failed:** a danger `Notice` with the localized reason inside the dialog, which stays open to retry (deleting is idempotent on the server). Pull to refresh. |
| Edit check-in (`/check-in/[checkInId]/edit`) | `TextArea` for the caption with the `count / limit` counter, then the photo strip of the compose screen (`ComposePhotos`): the check-in's saved photos first, in order, each with remove and an options sheet (replace from library, replace with a new photo), "Camera" and "Library" while there is room. New photos are optimized and uploaded as soon as they are chosen (the compose pipeline, `usePhotoPicker`). The limits come from `checkInRules`. "Save changes" sends what changed: the trimmed caption (an empty string clears it) and, when the photos changed, the **complete ordered `mediaIds`** (kept photos by their current id, new ones by upload id). Replacing a photo keeps its position. On success: toast "Check-in updated" and back; the answer updates the one cached check-in, so the detail, the journal and the place list show it with the "Edited" marker. The unsaved-changes guard asks "Discard your changes?" while the form differs from the check-in. | **Loading:** skeleton. **Not available** (`NOT_FOUND` on load or save): "This check-in is not available". **Not editable** (the server's `viewerCanEdit` is false): "You cannot edit this check-in". **Save blocked** (disabled with the reason): nothing changed, a photo uploading, a photo failed, caption too long. **Save problems** (a `Notice` above the button, the form stays): `VALIDATION_FAILED` (cleared by the next change), `FORBIDDEN`, no connection ("Your changes are kept", with "Try again"), anything else with the localized message and a retry when it is repeatable. |
| Photo viewer (`/check-in/[checkInId]/photos?index=`) | The `PhotoViewer` of section 9.6 at the photo `index` (a missing or invalid index is the first). Presented as a full-screen modal with a fade, no native header. Reads the check-in from the cache when a list loaded it. For a check-in the viewer cannot edit (`viewerCanEdit` false) the top bar's right side holds a flag `IconButton` "Report this photo", which opens the report dialog for the photo on screen (`Photo.id`); on the viewer's own check-in that slot is empty. | **Loading:** a screen with a close button and a skeleton. **No photos or not available:** "No photos to show" with "Go back". **Error and offline:** `ApiErrorState` with retry. |

Decisions recorded here: one `CheckInFields` fragment feeds every list and the detail, and
`Query.checkIn(id)` is answered from a check-in a list already loaded; `Query.userCheckIns` is
one list per `userId` and `placeId` (cursor pages appended, a first page replaces the list), like
`placeCheckIns`; the edit screen keeps its photos in a store of its own (never the compose draft);
the viewer is a route (deep-linkable, closes with the system back gesture) rather than an overlay
inside the card; Gesture Handler is declared as a dependency (`~3.3.0`, the SDK 58 version) and the
root layout wraps the app in `GestureHandlerRootView`.

### 10.6 Visit map (P3-08)

`/user/[userId]/map`, opened from the profile Overview; another user's map (Phase 4) reuses the same screen with their `userId`. A full-bleed screen under the native header "Visit map" (`screen-visitMap` in every state): the map fills the space, the counts card sits under it, two sheets open from them. One request, `VisitMap` (`user(id) { isContentHidden }`, `visitedPlaces`, `visitedRegions`), feeds the screen and the profile preview and shares the cache; it reloads when the screen is seen again, so the map grows with every check-in (MAP-7) without moving the view. The view opens once on a region that holds every place (`fitRegion` for the frame's aspect).

| Part | Contents | States |
|---|---|---|
| Map | Interactive `MapSurface` (`fill`) with `MapMarker` pins and `ClusterMarker`s (section 9.6). Pinch, double tap and drag as the native map does. Tapping a **pin** selects it (accent) and opens the marker sheet; tapping a **cluster** animates to the region that holds its places (`regionAnimationMs` 350 ms, immediate under reduce motion). Never shows the device position (MAP-8): no location permission is requested on this screen. | Without a map key the tiles are blank but the frame, markers and controls hold. |
| Zoom controls | `MapZoomControls`, bottom right. Each press halves or doubles the span (MAP-5). | Disabled at the tightest or widest framing. |
| Counts card | A pressable `Card`: places, cities and countries in `numeral` over `caption` labels and a chevron-up; label "Visited: 12 places, 4 cities, 2 countries", hint "Opens the list of places, cities and countries". Opens the regions sheet on the tab last used. | n/a |
| Marker sheet (`PlaceVisitsSheet`, `BottomSheet`) | Title: the place name. Category glyph and `Tag` (from `place(id)`), where it is (address, or district and province), "n visits" in `title3`, "First visit" and "Last visit" facts, a secondary full-width "Open place", then "Visits": `CheckInCard`s (`list` variant, no place line) of `userCheckIns(userId, placeId)`, newest first, cursor pages with "Show more". Opening a visit, the place or a photo closes the sheet first, then navigates (a sheet is a modal and would cover the next screen). Closing: scrim, Android back, VoiceOver escape. The numbers come from the map entry, so the sheet is useful before anything loads. | Visits **loading**: skeleton cards. **Error**: danger `Notice` with "Try again" under the facts, which stay. **Empty**: the journal empty state. **Next page loading and error** as in the journal. |
| Regions sheet (`RegionsSheet`, `BottomSheet`) | `SegmentedControl` Places / Cities / Countries. **Places:** `ListItem` with the category glyph, name, "n visits, last on date"; choosing one closes the sheet, moves the map to it and opens its marker sheet (this list is also the way to reach a place without the map markers). **Cities:** city glyph, name, "n places in Country"; choosing one closes the sheet and opens the city page (`/city/[cityCode]`; the key of a visited city is the city code). **Countries:** globe glyph, name, "n places". Order is the server's, most recently visited first. Long lists grow by `listPageSize` (50) rows with "Show more". | **Empty tab**: neutral empty state "Nothing here yet". |

Screen states: **loading** (a block skeleton shaped like the map and the counts card, labelled "Loading your map"), **error and offline** (`ApiErrorState` with a safe retry; refetches by itself when the connection returns), **empty** (no visits: `EmptyState` "Your map starts with a check-in" with a primary "Check in" action on the own map; "No visited places to show yet" without an action on another's), **hidden** (`isContentHidden`: a lock empty state "This map is private"; the lists are empty by contract, never inferred), **not available** (`NOT_FOUND`: unknown, blocked or suspended user; "This map is not available" with "Go back").

Decisions recorded here: clustering is an in-house grid (section 9.6), not a library: it is a few dozen lines, needs no native or polyfilled dependency, and a few thousand points need nothing more; the screen keeps only the current region (a refetch never moves it); the visit list reads `userCheckIns(userId, placeId)` per D-056 through its own document, so the journal's cache entries stay separate; markers have no callouts (the sheet is the detail).

### 10.7 Home feed, likes and comments (P4-06)

The social heart of the app: the Home tab becomes the feed, the check-in card gains its footer,
the detail gains its social slot, and the Likers route is real. Every count is the server's
counter (`CheckIn.likeCount`, `commentCount`); a counter may exceed the list it belongs to
(blocked and suspended people are left out of lists, D-064), so no count is ever taken from a
list length. No rule value lives in the app: the comment limit is `commentRules.maxLength`.

| Screen or part | Contents | States |
|---|---|---|
| Home feed (`/`, `feed/home-screen.tsx`) | One virtualized `FlatList`. Its header is the "Gezgin" wordmark with the notification bell and the Challenges entry; its rows are `CheckInCard`s (`list` variant) of `homeFeed`, newest first, each with `CheckInCardFooter`. **Follows nobody but the feed has cards** (the viewer's own check-ins, BR-13.1; `followingCount` is known to be 0): `FeedDiscoverCard` (`feed/feed-parts.tsx`) sits under the Challenges entry, a compact `Card` (`md` padding) with an `account-search-outline` glyph in `primary`, "Find people to follow" (`bodyStrong`), the one-line body (`caption`, `textSecondary`) and a `sm` secondary "Find people" button to people search; it reuses the `feed.discover.*` copy and is not drawn while the count is unknown or above 0. The card header opens the author (`useOpenProfile`: own profile tab for the viewer, `/user/[id]` for others), the place line opens the place, the caption and the comments entry open the check-in. Reaching the end loads the next page; a "Show more" button does the same and is the retry after a failed page. Pull to refresh and coming back to the tab reload the newest page and **merge** it (see the decisions below). | **Loading:** two card skeletons ("Loading your feed"). **Empty, follows nobody** (`followingCount` of the own profile is 0 or not known): "Find people to follow" with a primary "Find people" (to people search) and a secondary "Discover places" (to Explore). **Empty, follows people** (`followingCount` above 0): "Nothing new yet" with "Check in". **Error and offline:** `ApiErrorState` with a safe retry; refetches by itself when the connection returns. **Next page failed:** a danger `Notice` with "Try again" under the loaded cards. |
| `CheckInCardFooter` (`social/check-in-card-footer.tsx`) | A hairline `Divider`, then a row: the `LikeButton` with its count and a comments entry (`comment-outline` glyph and the count in `numeralSmall`, both `textSecondary`) that opens the check-in. Both are 44 pt controls. | The count is left out at zero. |
| `LikeButton` (`social/like-button.tsx`) | An outline `heart-outline` in `textSecondary`, a filled `heart` in `accent` when liked (contrast 5.21 on `surface`), the count in `numeralSmall` (`showCount` is off on the detail, where the count is its own control). Role button, label "Like" or "Unlike", `selected` state, the count as the accessibility value ("3 likes"). Motion and haptic: section 7.3. | **Optimistic:** a tap changes the state and the count at once. **Settled:** the server's idempotent answer replaces them as the truth (the count may differ from the guess when others liked meanwhile). **Rollback:** a refusal puts the last confirmed state back and shows the localized reason as an `error` toast. **Racing taps:** one request at a time per check-in (a feed card and the detail share it); taps only change the wish, and when an answer arrives a wish that differs from the server's state is sent next, so the screen always ends in the state of the last tap, which is the server's state (`like-controller.ts`; a burst of three taps is one request). |
| Check-in detail, social slot (`checkin/check-in-social-slot.tsx`) | Under the card: a `Card` with the `LikeButton` (no count), the likes entry (a `label` `primary` link "12 likes" that opens the likers list; "No likes yet" as plain text at zero, never a link to an empty list) and the comment count with its glyph; then the conversation card. Replaces the empty slot of section 10.5. | Lives in the detail's states. |
| Conversation (`social/comments-section.tsx`) | A `Card`: header "Comments (n)" (`title3`, n from the counter), the comments **oldest first** as `CommentRow`s, "Show more comments" when the list has a next page, then the composer. `CommentRow`: `sm` avatar and name (both open the profile), `@username` in `caption` `textSecondary` after the name (CMT-2; the profile link reads "Grace Hopper, @grace. Open profile"), relative time, the text (selectable), and a trash `IconButton` "Delete the comment by {name}" **only when the server says `viewerCanDelete`** (never derived from ids). Delete opens a `Dialog` "Delete this comment?" ("This cannot be undone", "Delete" destructive, "Keep it"); the comment leaves the list, the counter comes from the answer and a "Comment deleted" toast shows. | **Loading:** comment skeleton rows. **Empty:** "No comments yet. Start the conversation." **Error and offline:** `ApiErrorState` with retry. **Check-in gone** (`NOT_FOUND` on the list or on posting): the screen asks for the check-in again and shows its "not available" state. **Next page failed:** a `Notice` with retry. **Delete failed:** a danger `Notice` with the reason inside the dialog, which stays open to retry. |
| Composer (`social/comment-composer.tsx`) | A `TextArea` "Add a comment" with the live `count / limit` counter and input cap from `commentRules.maxLength`, and a primary "Post" button with a send glyph, disabled while the trimmed text is empty. **A pending row, not a blind optimistic row:** on "Post" the text moves to a dimmed row marked busy ("You", the text, "Sending") and the field clears; on success the real comment replaces it at the end of the list and the counter updates; on any failure the text returns to the field with the reason, so nothing written is lost. | **Rules loading:** a skeleton block. **Rules failed:** `ApiErrorState` with retry (no composer without the limit). **Validation:** `VALIDATION_FAILED` on `body` maps its rule to the field: `NotBlank` "Write something before you post.", `Size` "This comment is too long.", `Duplicate` "You just posted this. Wait a moment before posting it again."; typing clears it. **Rate limited:** the server message with the wait ("Try again in 42 seconds"); the button reads "Post in 42 s" and is disabled until the countdown ends. **Check-in gone:** a danger `Notice`, and the button stays disabled. **Other failures:** a danger `Notice` "Your comment was not posted" with the localized reason. **Behind unloaded pages:** when the list still has older pages the new comment is not inserted out of order; a toast says "Comment posted. Show the earlier comments to see it." |
| Likers (`/check-in/[checkInId]/likers`, `social/likers-screen.tsx`) | Native header "Likes". A `FlatList` of `UserRow`s (`Card` with `md` avatar, full name in `bodyStrong`, `@username` in `caption`, chevron; the whole row opens the profile), most recent like first, paged by cursor (end of list, "Show more"). `UserRow` takes a `trailing` slot for the follow button of P4-07. `LoadMoreFooter` (`social/load-more-footer.tsx`) is the shared "next page loading, retry notice or Show more" footer of the feed, the likers and the comments. | **Loading:** five row skeletons. **Empty:** "No likes yet" (`accent` heart). **Error and offline:** `ApiErrorState`. **Not available** (`NOT_FOUND`): the same "This check-in is not available" as the detail. **Next page failed:** `Notice` with retry. Pull to refresh. |

Decisions recorded here: `homeFeed` is one list per viewer (`keyArgs: false`), and a first page that
arrives by the feed's refresh is merged into the loaded list by position (new items on top, the
loaded older part kept with its paging state, items the new page no longer holds dropped, a clean
start when the new page does not reach the loaded list). Apollo writes a `refetch` answer over the
cached field without calling the merge function, so the feed asks for its first page with
`fetchPolicy: "no-cache"` and writes it itself. Cursor lists drop a node they already hold, so a
retried or overlapping page never repeats an item. Likes use `fetchPolicy: "no-cache"` mutations
and write the cache by hand, so an answer for an older tap never flashes over a newer one. Likers
and comments are one list per check-in. A deleted check-in also leaves the feed.

### 10.8 Profiles of others and follow flows (P4-07)

Every state below is the server's: the app never works out a relationship or what the viewer may
see (API_CONTRACT 7). `viewerRelationship`, `followsViewer`, `hasRequestedViewer`,
`isContentHidden` and the error codes are the only inputs.

| Screen or part | Contents and behavior |
|---|---|
| Other user's profile (`/user/[userId]`, `profile/user-profile-screen.tsx`) | Native header `@username` with the more menu (`ActionSheet`: Report, Block). One `FlatList`; its header is the shared `ProfileHeader` (no edit button; its `actions` slot holds the follow controls), then either the private notice or the in-screen `Tabs`. **Overview** is `ProfileOverview` with `own={false}` (10.12): badges, badge progress, hometown only when set, the visit map preview (opens `/user/[id]/map`), statistics and the monthly winner badges only when there are some, each read-only and each honoring the server's hidden content; the follow entries and edit actions are left out. **Check-ins** is the journal of section 10.5 for that user (`useUserCheckIns(userId)`). Pull to refresh; the profile asks again when it is seen again. Own id: `Redirect` to the profile tab without a request, and again when the server answers `SELF`. States: `ProfileSkeleton`, error or offline with a retry (`DataState`), and `NOT_FOUND` (unknown, blocked or suspended) as `EmptyState` "This profile is not available" with a "Go back" action. `screen-user` is present in every state. |
| Follow controls | `FollowButton` (`lg`, full width) from `viewerRelationship`: `NONE` primary "Follow" (or "Follow back" when `followsViewer`), `FOLLOWING` secondary "Following" with a check, `REQUESTED` secondary "Request sent" with a clock, `SELF` nothing. A `Tag` "Follows you" (`info`) shows whenever `followsViewer`. When `hasRequestedViewer`, a `Card` "{name} wants to follow you" holds `RequestActions`. |
| Private account | When `isContentHidden`: the basic profile and the counts stay (PRV-3); instead of the tabs an `EmptyState` (`accent`, lock) "This account is private" says follow to see check-ins, map and badges, or that the request is waiting when the relationship is `REQUESTED`. The follower and following tiles are not buttons then. The notice goes away when the server's answer to a follow says the content is no longer hidden. |
| Followers and following (`/user/[userId]/followers`, `/following`, `social/people-list-screen.tsx`) | Native header "Followers" or "Following". A `FlatList` of `UserRow`s (cursor-paged: end of list and "Show more", a skeleton for the next page, a retry `Notice` that keeps the loaded people). The `trailing` slot holds a small `FollowButton` for every person except the viewer (the server marks the viewer's row `SELF`) and, on the viewer's own followers list (the list owner's relationship is `SELF`), a `plain` `IconButton` "Remove {name} from your followers" that asks in a destructive `Dialog` first (BR-12.4). Unfollowing from a list takes the person out of the loaded lists. States: skeleton rows, `EmptyState` (followers or following wording), a "This list is private" `EmptyState` when the server says `isContentHidden`, "not available" for `NOT_FOUND`, error and offline with a retry; pull to refresh and refresh on focus. |
| Follow requests (`/follow-requests`, `social/follow-requests-screen.tsx`) | Native header "Follow requests". `UserRow` per requester, newest first, with the `footer` slot holding `RequestActions` (Accept primary, Reject secondary, 50/50). An answered request leaves the list at once from the cache, Accept shows a success toast, a failure shows the localized message and keeps the row, and `NOT_FOUND` (the request was withdrawn) refreshes the list. Paging, skeleton, empty ("No follow requests"), error, offline, pull to refresh and refresh on focus as the other lists. |
| Requests entry (own profile Overview) | The "Follow requests" row of the connections card shows `incomingFollowRequestCount` as a `CounterBadge` plus the line "{n} waiting" when it is above zero, and asks again whenever the tab is seen again. Answering a request drops the cached count so the badge asks the server again. A failed count query only hides the badge. |

Components and cache rules:

- `FollowButton` (`social/follow-button.tsx`): props `user` (`id`, names, `viewerRelationship`,
  `followsViewer`), `size`, `fullWidth`. A press while a request runs does nothing and the
  button shows `loading`. Unfollow and cancel-request ask first (destructive `Dialog`: "Unfollow
  {name}?", "Cancel your request?", cancel label "Not now"). Failures show the localized message
  of the error code in an error toast and leave the button usable; every operation is idempotent
  on the server, so pressing again is safe.
- `RequestActions` (`social/request-actions.tsx`): Accept and Reject for one requester, used on
  the requests list and inline on the profile.
- `UserRow` gained the `footer` slot (full-width content under the row). `UserRowFields` now
  also selects `viewerRelationship` and `followsViewer`, so every row can carry a follow button.
- `useFollowActions` (`social/use-follow-actions.ts`) sends the six operations (`follow`,
  `unfollow`, `removeFollower`, `cancelFollowRequest`, `acceptFollowRequest`,
  `rejectFollowRequest`). Each answers with `FollowPayload`; Apollo writes its `user` and `viewer`
  (relationship, `followsViewer`, `hasRequestedViewer`, `isContentHidden`, both counts) into the
  normalized `User` entries, so every button, count and the own profile follow the server. On top,
  `applyFollowResult` (`social/follow-cache.ts`) removes only what the operation removed from
  cached lists (unfollow and remove follower: the person from `following` and `followers`;
  accept and reject: the request from `incomingFollowRequests`, and the cached
  `incomingFollowRequestCount` is evicted so the badge asks again), and when the relationship
  changed it drops that user's cached journal, visit map and people lists so they load again
  under the new visibility. Nothing is guessed on the client.
- Cache policies: `followers` and `following` are one cursor list per `userId`;
  `incomingFollowRequests` is one cursor list (a request is identified by its requester).
- `StatTile` takes `onPress` (section 9.4); `ProfileHeader` takes an `actions` slot and
  `onOpenFollowers` and `onOpenFollowing`.

### 10.9 Explore, search and city (P4-08)

Every list is the server's: order, previews, "has more", search matching, group counts and the
minimum search length. The app sends what was typed and reads the answer. Nothing here is a business number.

| Screen or part | Contents and behavior |
|---|---|
| Explore tab (`/explore`, `explore/explore-screen.tsx`) | `ScreenHeader` "Explore", a `SearchField` (the keyboard's search key opens `/search?q=` with the text), then the sections of `exploreSections(position?)` in the server's order: **Near you** (only when the server returns it, that is, with a position), **Popular lately**, **Places with badges**. A section is a tinted glyph circle, a `title3` name with a `caption` line that says how it is ordered, an optional ghost "See all" (only when `hasMore`) and `PlaceRow`s (distance when known; the popular section adds the `note` "n recent check-ins"). Pull to refresh reads the position again (when there is one) and refetches. | **Loading:** two skeleton sections. **Empty section:** one line of `textSecondary` text naming what is missing. **Error and offline:** `ApiErrorState` with a safe retry, refetches by itself when the connection returns; the nearby slot stays. |
| Location on Explore | Opening Explore only **reads** the permission (no dialog, ever). **Granted:** the position is read through `LocationService` and sent with the query. **Not granted** (never asked, refused, blocked): the sections load without a position and `NearbyOptIn` takes the place of the nearby section. **Granted but no fix** (switched off, timeout): sections load without a position and a warning `LocationNotice` offers "Try again" and "Open settings". |
| `NearbyOptIn` | A `Card` with an `accentSoft` crosshair circle, `title3` "See what is near you", one `body` line and one `secondary` button: "Show places near me" (the only thing that shows the system dialog), "Try again" after a refusal, "Open settings" when blocked. It explains first and never blocks the rest of the screen; it has no dismissal because it takes little room. |
| Explore section (`/explore/[kind]`, `explore/explore-section-screen.tsx`) | Native header with the section name, then a `FlatList` of `PlaceRow`s of `exploreSection(kind, position?, after)`: reaching the end and "Show more places" load the next cursor page, a skeleton shows the next page, a danger `Notice` with "Try again" keeps the loaded rows. `nearby` needs a position: without one the screen shows `NearbyOptIn` (or the location notice) instead of asking the server. An unknown slug shows "This list does not exist". |
| Search (`/search?q=`, `search/search-screen.tsx`) | Native header "Search"; a fixed `SearchField` (autofocus unless a query came with the link); a scrolling body. Typing is debounced (`searchDebounceMs`); the keyboard's search key skips the pause. The text is trimmed and sent as typed: the server folds case and Turkish letters and decides what is too short. Three groups in a fixed order: **People** (`UserRow` with a small `FollowButton`, the server's state), **Places** (`searchPlaces`, one bounded list, `PlaceRow`), **Cities** (`CityRow`, opens `/city/[code]`). Each group shows five rows (`searchSettings.groupStep`) and a secondary "Show more ..." button that reveals five more; when the loaded rows run out and the connection has a next page, the same press asks the server for it. `searchPlaces` is sent without `near` (no position is read for search). |
| Search states | **Input empty:** the recent searches (below), or the "Search Gezgin" invitation when there are none. **Loading:** a skeleton per group (people and places while the pause runs). **A group fails:** a danger `Notice` with "Try again" inside that group only; the others stay. **A group is empty:** one line ("No people match this search."). **Every group empty:** one neutral `EmptyState` "No results for ..." with spelling advice. **Too short:** when every group answers `VALIDATION_FAILED` the screen shows "Keep typing" (no error), as the nearby search does (D-058). **Next page failed:** danger `Notice` with "Try again" under the rows. |
| Recent searches (`search/recent-searches*.ts`) | The texts of the last searches, kept **on the device only** in AsyncStorage (D-031; key `gezgin.recentSearches.<userId>`, so accounts on one phone do not share them), newest first, bounded to `searchSettings.recentLimit` (8). A text is stored when the keyboard's search key is pressed and when a result is opened. A repeat (same letters once folded) moves to the front instead of appearing twice. Each recent is a 44 pt row (history glyph, text) that runs the search again, with a close `IconButton` that removes it; "Clear all" empties the list. |
| City page (`/city/[cityCode]`, `city/city-screen.tsx`) | Native header with the city name. One `FlatList` of the places of the chosen group. Header: `CityHero` (an `infoSoft` tile with the city glyph, the name in `title1`, the country name, a `Tag` with the place count), the **badge area**, and a wrapping row of `Chip`s, one per group ("Landmarks (3)", "Historic and tourist (1)", "Other places (40)"), the first group with places selected at the start. Places are `PlaceRow`s of `city.places(group)`, paged like every list ("Show more places"). |
| City badge area | The server returns `City.badge` as null until the badge catalog exists (Phase 5) and for cities without one. Null shows a quiet `Card` (a `sunken` lock circle, "No badge for this city yet", "If this city has a badge, it will show up here."): honest, no promise, no placeholder art. A badge shows an `accentSoft` medal circle, its name, "Earns n points" and opens `/badge/[id]`. |
| City states | **Loading:** skeleton of the head. **Not found** (`NOT_FOUND`): neutral empty state "City not found" with a "Search" button. **Error and offline:** `ApiErrorState` with a safe retry, refetches when the connection returns. **Group loading, failing or empty:** inside the list (skeleton rows, `ApiErrorState`, "No places in this group"); the head stays. |

Components and cache rules:

- `PlaceRow` takes `note` (one more `caption` line in `primary`, for example "12 recent check-ins"). `CityRow` is a pressable `Card` (an `infoSoft` city circle, name in `title3`, "Country, n places", a chevron).
- Cache policies: `City` is keyed by `code`, its `places` is one cursor list per `group` and `placeGroups` is replaced as a whole; `searchUsers` and `searchCities` are one cursor list per text; `exploreSection` is one cursor list per kind and position. The cursor merge identifies an edge by its node's id, or by the user or place the node carries (an explore entry has no id of its own).
- The visit map's regions sheet opens `/city/[cityCode]` for a visited city (the key of `VisitedCity` is the city code).
- Icons added: `map-marker-radius-outline`, `fire`, `medal-outline`, `crosshairs-gps`, `history`, `compass-off-outline`, `city-variant-outline` (all from the one icon set).

### 10.10 Notification center and push (P4-09)

The notification center, the bell count and push registration. The server sends no display text
(BR-15.3): every sentence is built on the client from `type` and the references, in both
languages. Where a notification leads is the server's `target` and its references; the one
exception is a follow request, which opens the requests list (where it can be answered) instead of
the requester's profile. Visibility, order, the unread count and the omission of notifications of
blocked or suspended people are all the server's: the app never filters or counts.

| Screen or part | Contents | States |
|---|---|---|
| Notification center (`/notifications`, `notifications/notifications-screen.tsx`) | Native header "Notifications". One virtualized `FlatList` of `NotificationRow`s, newest first, paged by cursor (end of list and "Show more notifications"). The list header holds the push invitation (below) and a right-aligned ghost "Mark all as read" button (`check-all`), which exists only when the list has rows and is disabled when the server's unread count is 0 and no row is visibly unread. Pull to refresh; the list and the bell count are asked again whenever the screen is focused again (not on the first focus) and when a push arrives. | **Loading:** six row skeletons ("Loading notifications"). **Empty:** "Nothing here yet" (`bell-outline`, `primary`). **Error and offline:** `ApiErrorState` with a safe retry, refetches by itself when the connection returns. **Next page failed:** danger `Notice` with "Try again" under the loaded rows. **Mark all failed:** an `error` toast with the localized reason; everything stays unread. |
| `NotificationRow` (`notifications/notification-row.tsx`) | A pressable `Card` (`md` padding, the whole row is one control). Left: the actor's `md` avatar with a small type glyph on its lower right corner (a round disc in the type's soft color with a `medium` ring); a notification without an actor shows the type glyph in a round `avatarMd` disc instead. Middle: the sentence (`body`, or `bodyStrong` while unread) and the relative time (`caption`). **Unread:** the card is `primarySoft` (text `textPrimary`, time `onPrimarySoft`, both verified pairs) and an `accent` dot sits on the right; **read:** a plain `surface` card, time in `textSecondary`. The accessibility label is "sentence. time. Unread" and the control is a button. | A tap marks the notification read (without waiting for the server; the answer writes the new unread count and the row's read state) and navigates; a type or target the app does not know shows the neutral sentence "You have a new notification" and does not navigate. |
| Type appearance | `NEW_FOLLOWER` `account-plus-outline` (primary soft), `FOLLOW_REQUEST` `account-clock-outline` (warning soft), `FOLLOW_REQUEST_ACCEPTED` `account-check-outline` (success soft), `CHECKIN_LIKED` `heart` (accent soft), `CHECKIN_COMMENTED` `comment-text-outline` (info soft), `BADGE_EARNED` `medal-outline` (warning soft), `CHALLENGE_COMPLETED` `flag-checkered` (success soft), `MONTHLY_CHAMPION` `trophy-outline` (warning soft). Each glyph uses the matching `on...Soft` foreground. | |
| Sentences (`notifications.text.*`) | "{name} started following you", "{name} wants to follow you", "{name} accepted your follow request", "{name} liked your check-in at {place}", "{name} commented on your check-in at {place}", "You earned the {badge} badge", "You completed the challenge {title}", "You were the champion of {month}" (month as "October 2026" from `YYYY-MM`); the optional reference (place, badge, challenge) falls back to wording without it. Turkish equivalents live beside them. | |
| Where a row opens | `NEW_FOLLOWER`, `FOLLOW_REQUEST_ACCEPTED`: the actor's profile (own profile tab when the actor is the viewer). `FOLLOW_REQUEST`: `/follow-requests`. `CHECKIN_LIKED`, `CHECKIN_COMMENTED`: `/check-in/[id]` (the check-in; the comment is not scrolled to yet). `BADGE_EARNED`: `/badge/[id]` (`/badges` without a badge). `CHALLENGE_COMPLETED`: `/challenges`. `MONTHLY_CHAMPION`: `/leaderboard`. The Phase 5 screens fill in later; the routes already exist. | |
| Bell count (`notifications/notification-bell.tsx`) | The Home header bell shows a `CounterBadge` with the server's `unreadNotificationCount`, never a list length. It is read when Home mounts, again whenever Home is focused again (after the center), after a notification is marked read or all are (the mutation payload's count is written to the cache), and when a push arrives while the app is open. The label reads "Notifications, 3 unread". A failed read only hides the number. | |
| Push invitation (`notifications/push-opt-in.tsx`) | The one place the app asks for push: a `Notice` (`info`, `bell-ring-outline`) at the top of the center, because someone who opens the center wants to hear about activity. It explains first ("Turn on notifications to hear about new followers..."); only its "Continue" button shows the system dialog (the Android channel is created first). After a grant the token is registered at once. **Refused:** "Notifications are off..." with "Try again". **Blocked:** "Open settings". "Not now" is remembered per account on the device (AsyncStorage key `gezgin.pushOptIn.dismissed.<userId>`). Nothing shows once the permission is granted. The app never asks at cold start, on sign-in or anywhere else. | |
| Notification preferences (`/settings/notifications`, P2-06) | Unchanged: eight `Switch` rows calling `updateNotificationPreference`; the intro says they choose which notifications may send a push and that everything still appears in the center (BR-15.5). | |

Push (`src/lib/push` and `src/features/notifications`):

- `PushService` (`lib/push/push-port.ts`) is the mockable interface; the only code that touches
  `expo-notifications` for push is `createExpoPushService` (`expo-push-service.ts`). It shows
  foreground pushes as a banner without sound or icon badge, creates the Android channel, reads the
  Expo push token with the EAS project id (`extra.eas.projectId`; no id or no Firebase/APNs
  configuration gives `null` and the app carries on without push), and reports received pushes,
  taps (warm start) and the launch tap (cold start, read once and cleared).
- `createPushRegistration` (`push-registration.ts`) keeps the server's record right and **never
  asks for the permission**: `sync()` registers the token (`registerPushToken`) only when the
  permission is already granted, again when the app returns to the foreground and when the system
  rotates the device token (the old token is removed); `unregister()` calls `unregisterPushToken`.
  Operations run one at a time; failures are swallowed and retried at the next trigger.
- Sign-out: `AuthService.signOut()` first runs `beforeSignOut` (the registration's `unregister`,
  bounded to 4 s, failures ignored), then logs out and clears tokens, caches and the session, so the
  removal is still authenticated and a signed-out device receives nothing (BR-15.6).
- `PushBridge` (root layout, draws nothing) registers while signed in, refreshes the bell and the
  open center when a push arrives, and handles taps: a push carries `{ notificationId, type }`; the
  notification is read through `notification(id)` and opened like a tap in the list. The launch tap
  is read once the router exists and is dropped when nobody is signed in. A notification the server
  no longer lists, or an unreachable server, opens the center instead.
- Provided through `PushProvider` (`usePush()`); tests provide fakes (`createFakePushRuntime` in
  `notifications/test-utils.tsx`).
- Cache: `notifications` is one cursor list per viewer (`cursorList(false)`); `Notification` is
  normalized by `id`, so reading one updates every list that holds it; marking all read updates
  every cached `Notification` and writes the count 0.

### 10.11 Blocking, reporting and privacy (P4-10)

Safety is two modal routes, one settings screen and four small entry points. The server is the
authority for every result: what the viewer may report or block, what a block removes and what
"no longer available" covers is decided there; the app only shows it.

| Screen or part | Contents | States |
|---|---|---|
| Report dialog (`/report?targetType=&targetId=`, `safety/report-screen.tsx`) | One screen for a user, a check-in, a comment and a photo (`USER`, `CHECKIN`, `COMMENT`, `PHOTO`; a photo is reported by `Photo.id`). Header "Report" with a close button. A `body` intro that names the kind ("Tell us what is wrong with this comment..."), a `title3` "Why are you reporting this?" over five `Radio` rows (spam or advertising, inappropriate content, harassment or bullying, fake or misleading, something else; no default, so a reason is always a choice), an optional `TextArea` "Details" with the `count / 500` counter and the 500 limit as a UX mirror of the schema (`reportNoteMaxLength`), and a full-width `lg` "Send report" button that stays disabled until a reason is chosen. | **Sending:** the button is busy and the form is disabled; a second press sends nothing. **Sent:** `EmptyState` (check, "Thanks for letting us know") with "Done". **`alreadyReported: true`:** the same layout with its own wording ("You already reported this") and no error styling: it is a success. **`NOT_FOUND`:** a neutral "No longer available" state with "Done" (a hidden target is indistinguishable from a missing one). **`OwnContent` (`VALIDATION_FAILED`, field `targetId`):** a danger `Notice` "You cannot report your own profile or content.". **Other failures** (`RATE_LIMITED` with the wait, `INTERNAL_ERROR`, offline): a danger `Notice` with the localized message; the reason and the note stay so sending again is one press, and the server makes repeating safe. **Bad link** (unknown type, no id): "Nothing to report". |
| Block confirmation (`/block/[userId]`, `safety/block-screen.tsx`) | Header "Block user" with a close button. A `title2` "Block {name}?" (the name comes from the profile the viewer just left, read from the cache only; without it "Block this person?"), an intro, an `IconList` of the effects with the `cancel` glyph in `danger`: they cannot find or see your profile, check-ins or comments; follows and follow requests between you are removed; you will not see each other's check-ins, likes or comments; you can unblock any time in Settings, follows are not brought back. An `info` `Notice` "Want to report them too?" explains that a blocked person can no longer be reported and offers "Report instead" (replaces this modal with the report dialog). Then a full-width `lg` destructive "Block" and a ghost "Cancel". | **Blocking:** the button is busy; one request at a time. **Done:** a success toast "{name} is blocked", the modal closes and the profile under it is left too (Home when nothing is behind). **`NOT_FOUND`:** a neutral state "This person is no longer available" with "Close". **Other failures:** a danger `Notice` with the localized message; pressing Block again retries (the server call is idempotent). |
| Blocked users (`/settings/blocked-users`, `safety/blocked-users-screen.tsx`) | Native header "Blocked users". A `FlatList` of `UserRow` cards (basic identity: avatar, name, `@username`; no chevron, a blocked person has no profile to open) most recently blocked first, a `secondary` `sm` "Unblock" button per row (its spoken name is "Unblock {name}"), a short caption above the list, "Show more" paging, pull to refresh. Unblock opens a `Dialog` "Unblock {name}?" that says they can see the profile and follow again and that removed follows are not brought back; cancel is "Keep blocked". | **Loading:** a `UserRowsSkeleton`. **Empty:** "No blocked users" with a line on where people appear. **Error and offline:** `ApiErrorState` with retry; refetches when the connection returns. **Unblocked:** the row leaves, toast "{name} is unblocked". **`NOT_FOUND` (unknown, suspended, or the other side blocked the viewer; the server answers all alike):** the row leaves and a neutral toast says "This person is no longer available", never why. **Other failures:** a `Notice` inside the dialog, which stays open for a retry. |
| Entry points | **Profile** more menu: "Report" first, then "Block" (the target must be visible to be reported). **Check-in detail** more menu: "Report" for a check-in the viewer cannot edit. **Comment:** a flag `IconButton` "Report the comment by {name}" beside each comment whose author is not `SELF` (the server's `viewerRelationship`; the check-in owner may delete others' comments and report them too). **Photo viewer:** the flag in the top bar (section 10.5). | Each opens `/report` with the right target. |

Cache (`safety/block-cache.ts`): after `blockUser`, one pass over the root query removes the blocked
user from **every** cached list (any connection whose node is the user, or whose `author`, `user`
or `actor` is the user: home feed, place and user check-ins, comments, likers, followers and
following of anyone, follow requests, search results, notifications), deletes every field keyed by
the user (`user(id)`, their journal, visit map, followers and following), evicts their check-ins,
comments and notifications and the user entry, and drops `incomingFollowRequestCount`,
`unreadNotificationCount` and `blockedUsers` so the next read asks the server. The viewer's own
counts come from the `BlockPayload.viewer` the cache has already merged. `blockedUsers` is a
`cursorList(false)` and `BlockedUser` a separate entity, so evicting the `User` never touches the
blocked list. `unblockUser` removes the row from `blockedUsers`; nothing else is restored because
the server restores nothing.

Privacy (section 10.2): the switch and its confirmation were built in P2-06; P4-10 completes the
copy. The private account list explains the effects (non-followers see only the basic profile,
BR-12.7) and ends with what going public does to waiting requests (BR-12.6); the public
confirmation says the same in its body.

### 10.12 Badges, statistics and the profile Overview (P5-09)

Everything a viewer may see is the server's answer: `BadgeCollection.isContentHidden`, a null
`userStatistics`, `BadgeDetail.isContentHidden` and the error codes. The app never decides
visibility, and it never works out a badge's state beyond reading `isEarned` and `progress`
(`current` of `target`) to pick the art state (earned, in progress when `current` is above 0,
locked). Every badge is drawn by `BadgeArt`. Numbers use `useFormat` (Turkish dots, English commas).

| Screen or part | Contents and behavior |
|---|---|
| Badge collection (`/badges`, `?userId=` for another user; `badges/badge-collection-screen.tsx`) | One `FlatList`. Header: a `Card` with the "x / 50" in `numeral` (both numbers from the server), "badges earned", the hometown plate (`BadgeArt` `md` and the province name, only when the server sends a hometown) and an accent `ProgressBar`. Then the monthly winner badges in their own area "Special achievements" (only when there are some; each opens the detail with its month), the "Collection" title, a three-option `SegmentedControl` (All, Earned, Locked, a presentation filter on the server's `isEarned`) and the rows: a `label` heading per group (Landmarks, Cities, Achievements, in the server's order) and the badges three to a row as `BadgeTile`s. Pull to refresh; it asks again when seen again. |
| `BadgeTile` (`badges/badge-tile.tsx`) | A `Touchable` column: `BadgeArt` `md` (decorative) in its state, the name in `caption` (two lines, `textSecondary` when locked) and, for a badge in progress, "3 / 10". The tile's label says the state in words ("Name, earned", "Name, locked", "Name, 30 percent complete") so state never relies on color. Opens `/badge/[id]` (with `userId` for another user and `month` for a monthly badge). |
| Collection states | **Loading:** a block and three circles with names (`SkeletonGroup`). **Error or offline:** `ApiErrorState` with a safe retry, refetch on reconnect. **Empty filter:** an `EmptyState` that says what is missing (own: "Check in at landmarks and cities to earn your first badge."). **Hidden** (`isContentHidden`): the summary and hometown stay, the rest is an `accent` lock `EmptyState` "This account is private". **`NOT_FOUND`:** "This profile is not available" with Go back. `screen-badges` is present in every state. |
| Badge detail (`/badge/[badgeId]`, optional `?userId=` and `?month=`; `badges/badge-screen.tsx`) | Centered hero: `BadgeArt` `xl` in its state (with the month banner of a monthly badge), the name in `title1`, a neutral `Tag` with the group ("Landmark") and an accent "Special" `Tag` for the SPECIAL tier, the description in `bodyLarge`. A `Card` with the state: earned shows a success "Earned" `Tag` and "Earned on {date}"; not earned shows a neutral lock `Tag` "Not earned yet" and, when the target is above 1, "4 of 10" with an accent `ProgressBar`. A `Card` "How to earn it" with the server's condition sentence (`condition.text`, no rule logic in the app) and the "+points when earned" accent `Tag`. A landmark badge adds a "Where to earn it" `Card` with the place as a `ListItem` (category glyph, name, category and locality) that opens the place; a city badge adds the city row that opens the city. When `isContentHidden` the state card is replaced by an info `Notice` "Progress is private" (the catalog data stays). Skeleton, error with retry, `NOT_FOUND` as "This badge is not available" with Go back; pull to refresh. |
| Statistics (`/user/[userId]/statistics`; `statistics/statistics-screen.tsx`) | Cards, each with a glyph and a `title3`: **Travel totals** (a two-column grid of `StatTile`s: check-ins, places, cities, countries, badges earned, challenges completed), **Points** (total and this month), **Highlights** (`ListItem`s: longest streak in days; most visited place and most visited city with their visit counts, each opening the place or city, or "No visits yet"), **Places by category** (icon, category name, count and a `ProgressBar` scaled to the largest category; the server's order), **Turkey** ("3 of 81 provinces visited", an accent `ProgressBar` and the province grid). The grid (`ProvinceGrid`) has one `radii.xs` cell per province with its plate code, nine per row, `primary` fill with `textInverse` text when visited and `sunken` otherwise; the count comes from the server's `total` and the visited plates from `visitedCodes`; assistive technology hears the grid as one image with the progress sentence. States: skeleton, error with retry, null answer (another user's hidden content) as an `accent` lock `EmptyState` "This account is private", `NOT_FOUND`, pull to refresh. |
| Profile Overview (`profile/profile-overview.tsx`, own and other) | A card per section in this order, built from `OverviewSection` (title, optional ghost action) and `SectionEmpty`: **Badges** (the earned badges as up to four `BadgeTile`s; action "Open" opens `/badges` or `/badges?userId=`; empty line, private line, error `Notice` with retry, skeleton row), **Badge progress** ("12 of 50 badges earned" and an accent `ProgressBar`; omitted while loading fails), **Hometown** (the plate `BadgeArt` `md` and "Hometown: Ankara"; on the own profile always, with Change or Choose, on another profile only when set and read-only), **Visit map** (section 10.6), **Statistics** (four `StatTile`s from `userStatistics`; "Open" opens the statistics screen; private line when null; error `Notice`), **Special achievements** (the monthly winner badges, four to a row, each opening its detail with the month; the own profile shows an empty line when there are none, another profile leaves the section out). Owner-only parts stay on the own profile: Change or Choose hometown and the follower, following and requests entries (D-067). |
| Profile header hometown | Next to the accent hometown `Tag` a `BadgeArt` `sm` plate of the province (`Province.artworkKey`), on the own and on other profiles. The hometown is an attribute (BR-8): no points, no earned state. |
| Place screen | Obtainable badges keep `BadgeArt` `sm` in the earned look (D-075): the place query has no viewer state. |

### 10.13 Challenges (P5-10)

Everything on a card is the server's answer; the app holds no rule, no window and no amount. Progress
is read as `current` of `target` in the server's `unit`, the time left as `remainingSeconds`, the reward
as `rewardPoints` and `rewardBadge`. A rule type or unit the app does not know shows a neutral flag glyph
and the bare numbers.

| Screen or part | Contents and behavior |
|---|---|
| Challenges (`/challenges`; `challenges/challenges-screen.tsx`) | Native header title, then `Tabs` **Active**, **Completed**, **Past** (opens on Active) over one `FlatList` per tab, each a cursor-paged `challenges(section)` list in the server's order. Pull to refresh (`ThemedRefreshControl`), refetch when the screen is focused again and when the connection returns, `LoadMoreFooter` ("Show more challenges", and a retry notice that keeps the loaded cards). The completed section is also read on every tab so a new completion is noticed wherever the viewer is. |
| States | **Loading:** `ChallengeCardsSkeleton` (three card-shaped placeholders, labelled "Loading challenges"). **Error or offline:** `ApiErrorState` with a safe retry. **Empty (designed per section):** Active "No active challenges" (a flag; a new set starts every month), Completed "Nothing completed yet" (a trophy), Past "No past challenges" (a history glyph). |
| `ChallengeCard` (`challenges/challenge-card.tsx`) | A `Card` (`lg` padding, `md` gaps). Header: a round rule glyph (`primarySoft`; a check on `successSoft` when completed; `sunken` when past), the title (`title3`, header role), the month of a monthly instance in `caption` and the server's description in `body`. Progress row: `numeralSmall` "1 / 3 check-ins" (the number never passes the target) beside a success `Tag` "Completed" with a glyph on completed cards, then a `ProgressBar` (`primary` active, `success` completed, `accent` past; clamped to its end). One state line: the time left (active), "Completed on {date}" (completed) or "Ended on {date} without being completed" (past). Reward row: the reward badge (`BadgeArt` `sm`, decorative, with "Reward badge" and its name; earned look on completed cards, locked look otherwise) and an accent `Tag` "+120 points". No card is pressable because none has a destination. Completed and ended read without color through the tag, the glyph and the sentence. |
| `RemainingTime` | A timer glyph and "3 days 5 hours left": days and hours, hours and minutes under a day, minutes and seconds under an hour, seconds under a minute, "Ending now" at 0. It counts down once per second from the server's `remainingSeconds` (`useCountdown`) and starts again from each new answer; the device clock and the end date are never read. Under an hour it is set in `label` weight and `textPrimary`. Units are localized plural strings (`challenges.time.*`). |
| Celebration of a monthly winner badge (UX-3) | `useMonthlyBadgeCelebrations` (`badges/use-monthly-badge-celebrations.tsx`), mounted once in the signed-in area layout, reads the viewer's own `badgeCollection.monthlyBadges` (the cache the badge screens share) when the area opens and each time the app returns to the foreground. Each earned monthly badge (first, second, third place) not yet celebrated plays the extended `Celebration` with `BadgeArt` `xl` (medal, month label), "Monthly winner badge", the badge name, its description and `+reward`; several play in a row with "1 of 2", "Next" and "Skip all". Same record rules as challenges (D-079): a per-user, per-device ledger `gezgin.celebratedBadges.<userId>` (`lib/storage/celebration-ledger.ts`) with a baseline; only badges granted after the baseline play, each is recorded **before** it plays, and a device with no record starts one without replaying history. Reduce motion follows section 7.5. |
| Celebration outside the check-in flow | Opening Challenges plays the extended `Celebration` (D-077) for each completion the device has not shown yet: trophy emblem (`ChallengeEmblem`), "Challenge completed", the title, the description, "+points"; several in a row show "1 of n", "Next" and "Skip all". Reduce motion follows the component. The device keeps, per user, a baseline time and the completed ids already shown (`celebrated-challenges.ts`); the check-in result records the completions it shows (celebrated or replayed). A completion plays only when it is newer than the baseline and not recorded, and it is recorded before it plays. |
| Entry points | The Home header and the Profile Overview entry (`ChallengesEntry`, `challenges-entry`) open `/challenges`; a `CHALLENGE_COMPLETED` notification opens it too (section 10.10). No counts are shown on the entries: no server field gives one cheaply. |

### 10.14 Leaderboard (P5-11)

The tab shows one of the four views of BR-10.1 (audience Everyone or Friends, period This month or All time).
The choice is made with two in-screen `SegmentedControl`s above the list, not in a modal, so switching is one
tap; the route map therefore has no `/leaderboard-filters` route (decision proposed in the P5-11 report). The last choice
is kept on the device per user (`gezgin.leaderboardView.<userId>` in the `PreferenceStore`); a damaged value
reads as Everyone and This month. Ranks, points, the order, the month and the viewer's own place are the
server's; the app never counts or sorts (the feature folder is covered by the no-rule-values guard).

| Screen or part | Contents and behavior |
|---|---|
| Leaderboard (`/leaderboard`, `leaderboard/leaderboard-screen.tsx`) | `ScreenHeader` "Leaderboard", the two controls (group names "Who to compare with" and "Period"), a `caption` line ("Points earned in Nov 2026" from the server's `month`, or "Points earned since the start"), the `Podium`, then one `Card` row per rank from 4, a "Show more" footer (`LoadMoreFooter`, cursor paging; reaching the end of the list loads too), pull to refresh, a refresh when the tab is seen again and when the connection returns. The podium takes the entries whose server rank is 1, 2 or 3, never the first three rows by position. |
| `Podium` | A `Card` with three columns in the order second, first, third. First place stands higher (no top padding against `lg`) and larger (`RankMedal` `lg` and avatar `lg` against `md`). Each column: `RankMedal`, avatar, first name (`bodyStrong`), `@username`, points (`numeralSmall`) and the special badge. The medals keep their `onRank` ink ring and visible number (sections 4.2 and 11.3), so the 3:1 non-text contrast and the rank without color are met. A column opens the profile; its spoken name is "Rank 2, Ada Lovelace, @ada, 1,200 points. Opens the profile." |
| `LeaderboardRow` | A `Card` (`md` padding): `RankMedal` `sm` (a plain number from rank 4), avatar `md`, name (`bodyStrong`) over `@username` (`caption`), points (`numeralSmall`) over "points" (`caption`), and on the right the special achievement badge. The row opens the profile through `useOpenProfile` (the own profile tab for the viewer); the badge is its own 44 pt target. The viewer's own row (the server's `viewerRelationship` is `SELF`) sits on `primarySoft`. A private account shows exactly the basic identity the server sent (BR-10.8). |
| `SpecialBadge` | `BadgeArt` `sm`, earned look, with the month label, for the user's most recent monthly winner badge (BR-10.9); nothing without one. Opens `/badge/[id]` with `userId` and `month`. Spoken name: "October Champion, monthly winner badge Oct 2026. Opens the badge." |
| `ViewerRow` | Pinned under the list (outside the scroll) when the viewer is not among the loaded rows: a `primarySoft` `Card` with `RankMedal` `sm`, "You" with a primary `Tag` "Your rank", points and the special badge, all from `viewer`. Unranked (`isRanked` false): a flag glyph, "Not ranked yet" and "Earn your first points this month to join the ranking." (All time: "Check in somewhere to earn your first points and join the ranking."); no numbers. When the viewer's row is on a loaded page it is shown in place and nothing is pinned. |
| States | **Loading:** `LeaderboardSkeleton` (podium and four rows; rows only for the next page). **Error or offline:** `ApiErrorState` with a safe retry. **Empty (designed):** Friends and the viewer follows nobody (read from the own profile's `followingCount`, only while the list is empty): "Follow people to compare" with "Find people" (opens search); Friends with follows: "No points among friends yet"; Everyone, This month: "A fresh month, an open board" with "Check in"; All time: "Nobody is ranked yet". The pinned `ViewerRow` stays under an empty list. **Next page failed:** `Notice` with retry that keeps the loaded rows. |

### 10.15 Completeness checklist (P6-03)

One line per screen or route of the route map (section 10.1), checked against PRD §31 (QLT-1 to
QLT-10) in the P6-03 pass. A cell is either satisfied ("yes", with the evidence in the legend) or
names the fix made in that task ("fixed: F#", listed under the table). Nothing is left open.

Legend:

- **Controls real (QLT-1):** every button, link and switch performs a real action; no empty
  handler, no "coming soon" copy (a search of the sources and both locale files found none).
- **States (QLT-4 to QLT-7):** L is loading (skeleton), E empty, X error with retry, O offline.
  Only the letters that apply to the screen are listed, and each listed state has a test in the
  screen's own test file. "n/a" means the screen shows no server data to wait for. Offline is `ApiErrorState` (device offline, or the request never
  arrived) or `DataState`, which refetch when the connection returns.
- **Paging (QLT-9):** cursor pages with "Show more" (`useLoadMore`) or a bounded list from one
  query; "n/a" for a screen without a list.
- **A11y:** two checks. The route-map test serves each of the 41 signed-in and 6 signed-out routes
  with no data (so it sees the skeleton or retry panel, and the screen's static controls) and
  requires every control found to have an accessible name, with a minimum count per route so a
  screen with no controls cannot pass; controls that only appear with data are covered by the
  screens' own tests. `src/ui/a11y-source.test.ts` scans the source of every file: each
  `Touchable` or `Pressable` states a role and has a name (an `accessibilityLabel` or text inside
  it; `{...rest}` is accepted only in the shared `Touchable`), and each `IconButton` a `label`. Decorative icons and avatars are hidden from
  screen readers, meaningful images are labeled. Touch targets are 44 pt (`Touchable` adds
  `hitSlop` below that).
- **TR / EN:** all strings through i18n; `npm run i18n:check` passes and the Turkish and English
  copy was read in full (F9).
- **Small and large:** "S" means a scrolling layout built from tokens with `minHeight` rows and
  text variants capped by `maxFontSizeMultiplier` (section 5.4), which tolerates a 320 pt wide
  phone and the largest font scale by wrapping, not clipping. Only a device can confirm it
  (DEVICE_QA_ITEMS of the P6-03 report).

| Screen (route) | Reachable from | Controls real | States | Paging | A11y | TR / EN | Small and large | Notes or fix |
|---|---|---|---|---|---|---|---|---|
| Intro (`/intro`) | App start while signed out | yes | n/a | n/a | yes | yes | S | Wordmark glyph hidden from readers |
| Sign in (`/sign-in`) | Intro; Register footer | yes | n/a (form, failure banner, offline text) | n/a | yes | yes | S, form scrolls with the keyboard | Adopts the account language on first sign-in (F7) |
| Register (`/register`) | Intro; Sign in footer | yes | n/a (form) | n/a | yes | yes | S | |
| Verify email (`/verify-email`) | Register; Sign in when the email is unverified | yes | n/a (form, resend countdown) | n/a | yes | yes | S | |
| Forgot password (`/forgot-password`) | Sign in | yes | n/a (form) | n/a | yes | yes | S | |
| Reset password (`/reset-password`) | Forgot password | yes | n/a (form) | n/a | yes | yes | S | |
| Home (`/`) | Tab | yes | L E X O | yes (feed) | yes | yes | S | Header: bell, Challenges entry; "Find people" leads on from an empty feed |
| Explore (`/explore`) | Tab | yes | L E X O | n/a (previews; "See all" pages) | yes | yes | S | Never asks for location by itself |
| Explore section (`/explore/[kind]`) | Explore "See all" | yes | L E X O (offline test added, F6) | yes | yes | yes | S | |
| Check-in action (`/check-in`) | Center tab button | yes | n/a | n/a | yes (labeled "Check in") | yes | S | Redirects to the flow |
| Leaderboard (`/leaderboard`) | Tab; monthly champion notification | yes | L E X O | yes | yes | yes | S | |
| Profile, own (`/profile`) | Tab; notifications | yes | L E X O | yes (Check-ins tab) | yes | yes | S | Settings, Edit profile, lists and map entries all open real screens |
| Nearby places (`/new-check-in`) | Center tab; Home and map empty states; Place "Check in here" | yes | L E X O | n/a (server list, search) | yes | yes | S | Closing with an unshared draft asks first (F2) |
| Compose (`/new-check-in/compose`) | Nearby row; Place | yes | L X O; empty n/a (a removed place has its own state) | n/a | yes | yes | S | Discard confirmation on close (F2); draft kept when going back one step |
| Result (`/new-check-in/result`) | After sharing | yes | n/a: the saved check-in is held in memory; a missing result has its own state | n/a | yes | yes | S | Celebration respects reduce motion |
| Check-in detail (`/check-in/[id]`) | Cards; notifications; map sheet; Result | yes | L E X O (empty is the comments invitation) | yes (comments) | yes | yes | S | A comment notification scrolls to the comment and tints it (F8) |
| Edit check-in (`/check-in/[id]/edit`) | Detail, owner actions | yes | L X O; empty n/a (offline test added, F6) | n/a | yes | yes | S | Leave guard repaired (F1) |
| Likers (`/check-in/[id]/likers`) | Detail likes line | yes | L E X O | yes | yes | yes | S | |
| Photo viewer (`/check-in/[id]/photos`) | Photo tap on a card or detail | yes | L X O, E as "no photos" (tests added, F6) | n/a | yes | yes | Fit-to-screen | |
| Place (`/place/[id]`) | Cards, rows, map, explore, city, search | yes | L E X O | yes (check-ins) | yes | yes | S | Obtainable badges show no viewer state (follow-up below) |
| City (`/city/[code]`) | Search; visit map regions; badge detail; statistics | yes | L E X O | yes | yes | yes | S | |
| Search (`/search`) | Explore field; Home and Leaderboard empty states | yes | L E X O (offline presentation fixed, F5) | yes (per group) | yes | yes | S | |
| User (`/user/[id]`) | Rows, cards, comments, notifications | yes | L E X O | yes | yes | yes | S | Private accounts show the server's hidden state |
| Edit profile (`/profile/edit`) | Profile | yes | L X O; empty n/a | n/a | yes | yes | S | Leave guard repaired (F1) |
| Hometown (`/profile/hometown`) | Edit profile; Profile Overview | yes | L E X O (E is "no province found") | n/a (81 provinces, filtered locally) | yes | yes | S | |
| Followers (`/user/[id]/followers`) | Profile counts | yes | L E X O | yes | yes | yes | S | |
| Following (`/user/[id]/following`) | Profile counts | yes | L E X O | yes | yes | yes | S | |
| Follow requests (`/follow-requests`) | Profile; notification | yes | L E X O | yes | yes | yes | S | |
| Visit map (`/user/[id]/map`) | Profile preview and entry | yes | L E X O | n/a (map, regions list grows by 50) | yes (map summary and list as the non-visual route) | yes | S | |
| Statistics (`/user/[id]/statistics`) | Profile entry | yes | L X O, private and gone states; empty n/a (offline test added, F6) | n/a | yes | yes | S | |
| Badge collection (`/badges`) | Profile Overview | yes | L E X O (offline test added, F6) | n/a (the catalog, one query) | yes | yes | S | |
| Badge detail (`/badge/[id]`) | Collection; results; leaderboard; notifications; city | yes | L X O, private and gone states; empty n/a (offline test added, F6) | n/a | yes | yes | S | |
| Challenges (`/challenges`) | Home entry; Result; notification | yes | L E X O | yes | yes | yes | S | |
| Notifications (`/notifications`) | Home bell | yes | L E X O | yes | yes | yes | S | Every type opens its target |
| Settings (`/settings`) | Profile header | yes | n/a | n/a | yes | yes | S | |
| Account info (`/settings/account`) | Settings | yes | L X O; empty n/a | n/a | yes | yes | S | |
| Change password (`/settings/password`) | Settings | yes | n/a (form) | n/a | yes | yes | S | |
| Privacy (`/settings/privacy`) | Settings | yes | L X O; empty n/a | n/a | yes | yes | S | |
| Notification preferences (`/settings/notifications`) | Settings | yes | L X O; empty n/a | n/a | yes | yes | S | |
| Language (`/settings/language`) | Settings | yes | n/a | n/a | yes | yes | S | Choice also saved on the account |
| Blocked users (`/settings/blocked-users`) | Settings | yes | L E X O (offline test added, F6) | yes | yes | yes | S | |
| Help and support (`/settings/help`) | Settings | yes | L X O; empty n/a | n/a | yes | yes | S | |
| Send feedback (`/settings/feedback`) | Settings | yes | n/a (form) | n/a | yes | yes | S | |
| Privacy policy (`/settings/privacy-policy`) | Settings | yes | L X O; empty n/a | n/a | yes | yes | S | Server text, language-matched |
| Terms of use (`/settings/terms`) | Settings | yes | L X O; empty n/a | n/a | yes | yes | S | Server text, language-matched |
| Delete account (`/settings/delete-account`) | Settings | yes | n/a (form) | n/a | yes | yes | S | |
| Report (`/report`) | More menus; comment flag; photo viewer; Block | yes | n/a (form; gone, already-reported and failure states tested) | n/a | yes | yes | S | |
| Block (`/block/[userId]`) | Other user's more menu | yes | n/a (form; gone and failure states tested) | n/a | yes | yes | S | |
| Unknown link (`/+not-found`) | Any path the app has no screen for | yes | n/a | n/a | yes | yes | S | New (F4): replaces the router's development page |
| Component gallery, server status (`/dev/*`) | Development builds only | yes | n/a | n/a | n/a | development only | n/a | Unreachable in production: a router test opens both paths with `__DEV__` off and signed in or out (F13) |

Fixes made in P6-03:

- **F1 Leave guard.** `useLeaveGuard` listened for the `beforeRemove` navigation event, which the
  Expo Router of SDK 58 no longer has, so the "Discard your changes?" dialogs of Edit profile and
  Edit check-in would never have appeared on a device (their tests mocked the old event and
  passed). It now uses `usePreventRemove`; its tests and the two screens' tests use the new
  contract.
- **F2 Compose discard.** Closing the check-in flow with a caption or photos that were not shared
  asks "Discard this draft?"; going back one step still keeps the draft (D-058).
- **F3 Bottom sheet.** The grab handle now works: dragging it down closes the sheet (thresholds are the `sheetDrag` tokens, section 7.3c; a short drag springs back with the `gentle` spring, or a `fast` timing under reduce motion).
- **F4 Unknown links.** `app/+not-found.tsx`, localized, with a way out.
- **F5 Search offline.** A search group that failed because the device is offline says "You are
  offline" instead of "People could not be searched".
- **F6 Offline tests.** Added for Statistics, Badge collection, Badge detail, Blocked users,
  Explore "See all", Search, Edit check-in and the Photo viewer (which also got its first screen test file).
- **F7 Account language.** A sign-in (also after verifying the email or resetting the password) on a
  device with no deliberate language choice adopts the account's language, remembered under its own
  key so the next account that signs in adopts its own; a choice made in Settings always wins.
- **F8 Comment notification.** Opens the check-in with `?commentId=`; the comments load further
  pages until the comment appears (at most 10, one request per cursor), it is tinted and scrolled
  into view; asking for another comment on the same screen starts the search again.
- **F9 Copy.** Turkish: one word for a place ("yer", no more "mekan"), consistent term for
  challenges ("meydan okuma", no more "görev"), natural phrasing for "checked in at" and photo
  positions, one apostrophe style, "Galeri" instead of "Kütüphane", grammar fixes. English:
  apostrophe style. The unused placeholder copy was removed (section 10.1).
- **F10 Placeholders.** `PlaceholderScreen` and the unused `screens.*.body` copy deleted.
- **F11 Router tests.** The router suites load the whole app while the suite is set up
  (`preloadRoutes`), so no test pays the import cost: the first test of `social-navigation` went
  from about 2000 ms to about 400 ms; no timeout was changed.
- **F12 Accessibility guards.** The route-map accessible-name audit and the source scan (what each proves is in the legend).
- **F13 Production dev routes.** Tests described above.
- **F14 Formatting.** `npm run format:check` is part of `npm run verify`; generated GraphQL code
  and build output are listed in `.prettierignore`.

Follow-ups recorded, not done (they need a contract addition or a device): `Place.obtainableBadges`
has no viewer state, so badge rows on the place screen stay in the earned look (D-078); the
point history query (`pointHistory`) has no screen because the PRD asks for none.

## 11. Badge artwork system

There are 50 collection badges, 81 hometown badges and monthly winner badges, and admins
can add more without an app release (ADM-9). There is no image URL anywhere (API_CONTRACT
section 11): artwork is original vector drawing bundled in the app (D-011) and chosen from
data, so a new badge always renders. `BadgeArt` (`src/ui/components/badge-art/`) draws any
badge from its `artworkKey`, `group` and `tier` plus a state and a size.

### 11.1 Inputs

| Prop | Meaning |
|---|---|
| `artworkKey` | `BadgeSummary.artworkKey`, or `Province.artworkKey` (`hometown-NN`). Compared in lowercase and trimmed. |
| `group` | `LANDMARK`, `CITY`, `ACHIEVEMENT` or `MONTHLY`. Used for keys the app does not know; for a known key the key decides the frame. An unknown group is treated as `ACHIEVEMENT`. |
| `tier` | `SPECIAL` gets the accent frame and the sparkle; any other value is standard. Never applied to monthly winner medals. |
| `state` | `earned` (default), `locked`, `inProgress`. |
| `progress` | 0 to 1, drawn as a ring for `inProgress` (clamped; the server supplies the value, the art does no arithmetic on business numbers). |
| `size` | `sm`, `md`, `lg`, `xl` (11.4). |
| `name` | The badge name, spoken with the state. Without it the group or the hometown province is spoken. |
| `monthLabel` | Short month text on a monthly winner medal (size `md` and up, not when locked). |
| `decorative` | Hides the art from assistive technology when the parent row already names the badge (the place screen). |

### 11.2 Artwork rules

- **Original work.** Every glyph is drawn by the team from simple geometry (rectangles,
  domes, arches, polygons, arcs); nothing is traced or copied and no logo or brand mark is
  used. Real buildings are suggested by their silhouette, not reproduced.
- **Tile language.** Flat fills in three theme colors (`primary` ink, `accent`, `surface`
  light) with a 1.2 unit `primary` outline and rounded joins, like glazed tile pieces; thin
  detail is a 2.6 unit round-capped line. No gradients, no shadows, no photographs.
- **Frame per group** (shape tells the group even without color), all in a 100 by 100 art
  box with the glyph drawn in a 48 by 48 box centered inside it:
  - Landmark: a scalloped **stamp** (18 bumps) with a double ring (the stamp motif of section 3.3).
  - City: an **eight-pointed star** tile.
  - Achievement: a **hexagon**.
  - Monthly winner: a **medal disc** with ribbon tails, a laurel and the rank numeral.
  - Hometown: a **mihrab arch plate** (see 11.5).
- **Tier.** Standard: `primary` frame on a `primarySoft` face. Special: `accent` frame on an
  `accentSoft` face plus a four-pointed **sparkle** on the upper right, so the tier shows in
  shape as well as color.
- **Colors come only from tokens.** Gold, silver and bronze appear only on monthly winner
  medals (principle 2 of section 3.2).

### 11.3 States

| State | Frame | Glyph | Extra mark |
|---|---|---|---|
| `earned` | Solid, ring color fill, face inside | Full tile colors | none |
| `locked` | **Dashed** outline (`lockedIcon`), `lockedBg` face, no fill | **Outline only** in `lockedIcon` | **Padlock** disc lower right |
| `inProgress` | Solid thin outline (`borderStrong`), `sunken` face, art shrunk to 80% | **Outline only** in `primary` | **Progress ring** around it: dotted track and a solid `accent` arc from 12 o'clock clockwise |

Locked, in-progress and earned therefore differ in line style (dashed or solid), fill
(hollow or filled), and an added shape (padlock or ring): nothing depends on color alone.
The special sparkle stays in every state, in outline when not earned.

**Contrast.** The ring and every outline carry the non-text 3:1 requirement (WCAG 1.4.11)
on `surface` and `canvas`; the rows are in the table of section 4.2 and checked by tests:
`onRank` (the ink ring of medals) 15.87 on `surface`, `lockedIcon` 4.73 on `surface`, `accent`
and `primary` on the two faces. The rank fills fail 3:1 on `surface` by themselves (gold
2.30, silver 1.86; bronze 3.09 passes) which is why every medal, `RankMedal` included, has the
`onRank` ink ring around it, and the rank numeral is `onRank` on the fill (4.5:1 or better).

### 11.4 Sizes

| Size | Points | Use |
|---|---|---|
| `sm` | `avatarMd` (40) | Rows and lists (place screen, notifications, profile strip) |
| `md` | `avatarLg` (64) | Collection grid tiles |
| `lg` | `avatarXl` (96) | Badge detail, hometown on the profile header |
| `xl` | `avatarXl` x 2 (192) | Celebration (P5-08, the result screen) |

The art is scalable vector: strokes are in art units, so detail thins gracefully at `sm`.
The container is a square `View` of the given size; callers place it, never recolor it.

### 11.5 Hometown badge (P5-07 decision)

The hometown badge is **one shared frame with a per-province monogram, ornament and plate
code**, so 81 provinces are distinct and recognisable without 81 illustrations: a mihrab-arch
plate in `primary`, the province's **first letter** large in the display face (from the
catalog name, `provinces.ts`), a small **ornament** chosen by plate code (code mod 4: diamond,
three dots, eight-pointed star, tulip) and a `primary` band with the **plate code** in
`textInverse`. The owner may replace them with illustrated artwork later (HUMAN_TODO);
the key format `hometown-NN` stays. A plate code the app does not list draws the same plate
without a letter and is reported as a fallback.

### 11.6 Fallback for unknown keys

Anything the app cannot match (an admin-created badge, a key from a newer server, a missing
key) is drawn as a **neutral group drawing** in the group's own frame and the tier styling,
so it still looks designed: landmark a map pin, city two towers, achievement a star,
monthly a laurel with a star (no rank colors, no numeral). Unknown groups use the
achievement drawing. The component never throws and never shows an empty box.

### 11.7 Accessibility

The art is one image for assistive technology: role `image`, label "name, earned",
"name, locked" or "name, 46 percent complete" (with an accessibility value 0 to 100 for the
progress); without a name the group ("Landmark badge") or the hometown ("Hometown badge:
İstanbul") is spoken. Every string is localized (`badgeArt.*`, Turkish and English).
`decorative` removes it from the accessibility tree when the parent row already has a label.
The SVG text (monogram, plate code, numeral, month) is part of the image and does not scale
with the system font size; the same information is in the label.

### 11.8 Supported artwork keys

The 50 collection keys are the badge code in lowercase with `_` replaced by `-`
(SEED_CATALOG section 3). A test reads SEED_CATALOG and fails when a seeded key has no
glyph, when a glyph has no seeded badge, or when any of the 81 provinces does not render.

| Group | Keys (glyph) |
|---|---|
| Landmark (25) | `lm-topkapi` palace with two towers, `lm-ayasofya` great dome and two minarets, `lm-galata` conical tower, `lm-sultanahmet` cascading domes with crescent, `lm-kiz-kulesi` tower on an islet, `lm-dolmabahce` palace front with pediment, `lm-anitkabir` colonnade temple, `lm-efes` two-storey library front, `lm-gobeklitepe` T-shaped pillars, `lm-kapadokya` fairy chimneys and a balloon, `lm-pamukkale` terraced pools, `lm-sumela` cliff monastery, `lm-nemrut` stone heads on a mound, `lm-troya` wooden horse, `lm-aspendos` theatre tiers, `lm-bergama` temple on an acropolis, `lm-ani` ruined walls, `lm-ishak-pasa` hill palace with minaret, `lm-mevlana` fluted cone dome, `lm-selimiye` dome with four tall minarets, `lm-safranbolu` timber houses, `lm-zeugma` mosaic face, `lm-oludeniz` paraglider over a lagoon, `lm-uzungol` mountain lake, `lm-bodrum-kalesi` crenellated castle |
| City (12) | `city-istanbul` suspension bridge, `city-ankara` tower with a disc, `city-izmir` clock tower, `city-antalya` fluted minaret, `city-bursa` many-domed mosque, `city-konya` whirling dervish, `city-trabzon` sailing boat, `city-gaziantep` pistachio, `city-edirne` arched bridge, `city-mardin` stepped stone town, `city-canakkale` anchor, `city-mugla` sea turtle |
| Achievement (13) | `ach-first-step` footprint, `ach-new-traveler` suitcase, `ach-experienced-traveler` compass, `ach-master-traveler` crown, `ach-city-explorer` skyline with a pin, `ach-anatolia-explorer` summit flag, `ach-turkey-explorer` map with a star, `ach-world-traveler` globe with an orbit, `ach-night-traveler` crescent and sparkles, `ach-photographer` camera, `ach-museum-lover` amphora, `ach-nature-lover` leaf, `ach-history-buff` scroll |
| Monthly (3, outside the collection) | `monthly-champion` gold 1, `monthly-second` silver 2, `monthly-third` bronze 3 |
| Hometown (81) | `hometown-01` to `hometown-81` |

### 11.9 How a new badge gets art

1. **No release needed (ADM-9):** an admin-created badge with any new key renders the group
   fallback (11.6) and a SPECIAL tier still gets its accent frame. This is the supported path
   until the owner commissions art.
2. **A glyph for a new key (needs a release):** add the key and its drawing to `glyphs.ts`
   (48 by 48 box, built from the helpers in `geometry.ts`: `rect`, `circle`, `poly`, `dome`,
   `arch`, `wave`, `star`, `sparkle`; roles `ink`, `accent`, `light` and the three lines),
   keep the key format of API_CONTRACT section 11, add the badge to SEED_CATALOG (the test
   cross-checks), and run the tests: they validate every path, reject a duplicate drawing and
   render the key without falling back. Keys are never renamed.
3. **A new province** needs no art: add the code and name to `provinces.ts`.

Glyph rules of thumb: one clear silhouette that still reads at 40 points; at most about ten
parts; the key detail in `accent`; never more than three tile colors.
