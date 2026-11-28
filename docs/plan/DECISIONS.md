# Decisions

> **Status: APPEND-ONLY.** Only the Coordinator writes here. Never edit or delete an entry;
> to change a decision, add a new entry that supersedes the old one and say so in both.
>
> Template:
>
> ```
> ## D-0NN — <short title>
> - Date: <YYYY-MM-DD> · By: <owner | planning session | coordinator> · Task: <id or —>
> - Status: ACTIVE | SUPERSEDED by D-0MM
> - Context: <what needed deciding and why>
> - Decision: <what was chosen>
> - Alternatives: <what else was considered>
> - Consequences: <what this commits us to; what to revisit and when>
> ```

Entries D-001 to D-018 were made before the run by the owner and the planning session.
Entries marked "By: owner" are fixed. Entries marked "By: planning session" are defaults the
owner accepted without comment; the Coordinator may supersede them with a good reason.

---

## D-001 — One coordinator with specialized subagents
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner wants a lead agent that decides and workers that implement, with no human involvement.
- Decision: The main session is the Coordinator. Work is delegated to three subagent types (`backend-dev`, `mobile-dev`, `reviewer`). The experimental agent-teams feature is not used.
- Alternatives: Agent teams (experimental, known limitations, higher usage); one long single-agent session (context overload, no independent review).
- Consequences: Sequential, contract-first flow with at most two workers in parallel. All state lives in files.

## D-002 — English for agents, Turkish and English for users
- Date: 2026-11-28 · By: owner · Task: —
- Status: ACTIVE
- Context: Owner rule.
- Decision: Everything in the repository is English. UI strings are localized: Turkish default, English second.
- Alternatives: —
- Consequences: i18n from the first screen; a test keeps both languages in sync.

## D-003 — GraphQL API with a small REST surface
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner permits GraphQL. The app has many viewer-relative, nested reads.
- Decision: GraphQL (Spring for GraphQL) for queries and mutations; REST only for media upload/download and health. No subscriptions in this version.
- Alternatives: REST with OpenAPI.
- Consequences: Schema files are the contract; mobile types are generated from them; a drift check is part of the mobile gate.

## D-004 — Authentication implemented in the backend
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Firebase is permitted, but the run has no credentials (C-16) and the backend must own users, privacy and rules.
- Decision: Accounts, verification, sessions and tokens are implemented in Spring. Firebase Authentication is not used.
- Alternatives: Firebase Authentication with token verification in the backend.
- Consequences: Fully testable offline. Email goes through a mail port.

## D-005 — Zero-secret build through ports and local adapters
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: No keys or accounts exist during the run, and nobody will provide them.
- Decision: Places, mail, push and media storage sit behind ports. Each has a local or fake adapter used in development and tests. Production adapters are implemented, unit-tested against documented shapes, switched on by configuration, and listed as unverified.
- Alternatives: Leave integrations unimplemented until credentials exist.
- Consequences: Everything builds and tests without secrets. Owner follow-up is tracked in HUMAN_TODO.

## D-006 — No AWS; media on local disk now, Google cloud storage later
- Date: 2026-11-28 · By: owner (no AWS) and planning session (storage choice) · Task: —
- Status: ACTIVE
- Context: Owner excludes AWS. Photos need storage.
- Decision: `MediaStorage` port; local disk adapter for development; Google Cloud Storage or Firebase Storage adapter for production. No S3 API or AWS SDK.
- Alternatives: Self-hosted S3-compatible store (rejected to avoid AWS SDK usage).
- Consequences: Production bucket is a HUMAN_TODO item.

## D-007 — Visual identity is designed by the team
- Date: 2026-11-28 · By: owner · Task: —
- Status: ACTIVE
- Context: The owner withdrew the palette and styling notes of the original spec.
- Decision: The mobile developer defines the whole design system in P1-01 using the `frontend-design` and Expo design skills. Requirements that remain: professional, modular, consistent, one theme.
- Alternatives: —
- Consequences: The owner judges the result on a device after the run.

## D-008 — App identity defaults
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Identifiers are needed at project creation; the owner did not specify them.
- Decision: Display name "Gezgin"; slug `gezgin`; URL scheme `gezgin`; Android package and iOS bundle identifier `com.gezgin.app`; Java base package `com.gezgin`.
- Alternatives: "Traveler" naming.
- Consequences: Must be confirmed by the owner before any store release (HUMAN_TODO H-010); identifiers cannot change after publication.

## D-009 — Admin API only
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec lists an admin panel as an extension.
- Decision: This run delivers a role-protected, audited admin API and documentation. No admin web UI.
- Alternatives: Build a web panel now.
- Consequences: Badges, challenges, point rules and configuration are data-driven and manageable through the API.

## D-010 — All "extension" items are in scope
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec marks several features as suggested extensions.
- Decision: City exploration, achievement badges, extra challenges, statistics, social links and top-three monthly badges are all built.
- Alternatives: Defer them.
- Consequences: Reflected in the roadmap.

## D-011 — Badge collection composition and generated artwork
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec requires 50 collection badges and 81 hometown badges but lists only examples and provides no artwork.
- Decision: 25 landmark + 12 city + 13 achievement badges as listed in SEED_CATALOG §3. Artwork is generated in code from data (DESIGN_SYSTEM §11).
- Alternatives: Wait for the owner's list and illustrations.
- Consequences: Landmark coordinates must be verified in P3-02. The owner may replace artwork later (H-011).

## D-012 — Business rule defaults
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The spec leaves several rules open ("according to defined business rules").
- Decision: As written in BUSINESS_RULES: 200 m default and 1000 m wide-area check-in radius; 12-hour same-place cooldown without points; deleting a check-in reverses its points, keeps badges, recomputes active challenges; app timezone Europe/Istanbul; ties go to whoever reached the score first; account deletion is permanent; badges are never revoked; photo bonus decided at creation.
- Alternatives: Various; see each rule.
- Consequences: All values are configuration, changeable through the admin API.

## D-013 — Email verification by six-digit code
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Verification must work on mobile without deep-link setup.
- Decision: Six-digit codes entered in the app for verification and password reset. Development uses a mail catcher container.
- Alternatives: Magic links with deep links.
- Consequences: Real SMTP is a HUMAN_TODO item.

## D-014 — Push through the Expo push service; no real-time channel
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: Push infrastructure is required; real-time updates are not.
- Decision: `PushSender` port with a logging adapter and an Expo push service adapter. The app refreshes on focus, pull-to-refresh and push. No GraphQL subscriptions.
- Alternatives: Direct FCM/APNs integration; WebSocket subscriptions.
- Consequences: Real delivery needs an Expo project, Firebase and Apple credentials (HUMAN_TODO).

## D-015 — Local git only
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner did not ask for a remote.
- Decision: Commits stay local on `main`. No remote is added and nothing is pushed. Push commands are denied in settings.
- Alternatives: Private remote for backup.
- Consequences: The owner can add a remote later (H-012).

## D-016 — Development builds, latest stable Expo SDK
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner asked the team to choose the Expo version and noted confusion about Expo Go.
- Decision: Target development builds, not Expo Go. Use the latest stable Expo SDK confirmed in P0-02 (SDK 58 at planning time).
- Alternatives: An older SDK; relying on Expo Go.
- Consequences: The owner needs a development build to see the app (documented in P6-06).

## D-017 — Places from Google through the backend; geofenced landmark badges
- Date: 2026-11-28 · By: owner (Google) and planning session (design) · Task: —
- Status: ACTIVE
- Context: Google Maps and Places are fixed. No key exists during the run.
- Decision: The backend calls Google Places behind `PlaceProvider` and stores places locally; without a key a database-backed adapter serves seeded and stored places. Landmark badges are earned by a valid check-in at any place inside the landmark's zone, and each landmark is also a seeded place.
- Alternatives: Calling Places from the mobile app; tying badges to a single provider place id.
- Consequences: Provider storage terms must be checked in P3-02 and the refresh policy adjusted.

## D-018 — Model and budget policy
- Date: 2026-11-28 · By: planning session · Task: —
- Status: ACTIVE
- Context: The owner's plan has limited usage and the owner asked for a strong lead with lighter workers.
- Decision: The Coordinator uses the session's model (the owner selects the strongest standard model). `backend-dev`, `mobile-dev` and `reviewer` run on the mid-tier model set in their definitions. At most two workers at once. No model overrides in delegations.
- Alternatives: All agents on the strongest model.
- Consequences: Review depth relies on independent context and explicit checklists rather than a stronger model.
