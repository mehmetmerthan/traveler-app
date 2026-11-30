# Human To-Do

> **Status: LIVING.** Only the Coordinator edits this file. It lists everything that needs
> the project owner. Agents never wait for these items: they build behind a port or a
> placeholder, add or update the item here, and continue.
>
> Item template:
>
> ```
> ## H-0NN — <title>
> - Status: OPEN | DONE
> - Needed for: <feature>
> - What works without it: <local adapter or placeholder behavior>
> - What the owner must do: <steps>
> - Where it plugs in: <environment variable, file, document section> (filled when known)
> - Added by: <task id or planning session>
> ```

---

## H-001 — Google Places API key for the backend
- Status: OPEN
- Needed for: real nearby and text place search.
- What works without it: places come from the seeded landmarks and from places already stored.
- What the owner must do: create a Google Cloud project with billing, enable "Places API (New)", create a server-side API key restricted to that API. Then run one real nearby search and one real text search (for example near Sultanahmet) and check that a Turkish result is stored with its province code — the adapter has only been tested against documented response shapes, never against the live service.
- Where it plugs in: `GEZGIN_PLACES_PROVIDER=google` and `GEZGIN_PLACES_GOOGLE_API_KEY=<server key>` (properties `gezgin.places.provider`, `gezgin.places.google.api-key`); optional `gezgin.places.google.base-url`, `language-code` (default `tr`), `connect-timeout`, `read-timeout`. Outside production, missing values select the database adapter with a startup warning. In production, `google` without a key stops the start. Details: `docs/ops/PLACES.md` (from P3-02). Production reference: `docs/ops/DEPLOYMENT.md` §2.5. Enable and verify it: §7.1 (a nearby search near Sultanahmet, then the `place` table shows a GOOGLE place with `province_code` 34).
- Added by: planning session

## H-002 — Google Maps SDK keys for Android and iOS
- Status: OPEN
- Needed for: map display in the app.
- What works without it: everything except map tiles; map screens cannot be verified.
- What the owner must do: enable Maps SDK for Android and Maps SDK for iOS; create one key per platform, restricted to the app identifiers.
- Where it plugs in: environment variables `GOOGLE_MAPS_ANDROID_API_KEY` and `GOOGLE_MAPS_IOS_API_KEY` (in `mobile/.env`, git-ignored, or the build environment), read by `mobile/app.config.ts` (from P0-05; see `mobile/.env.example`) and passed to the `react-native-maps` config plugin (from P3-05). Without the iOS key the iOS build uses the system map; with it, the Google provider (D-059). A development-build rebuild is needed after setting them. Step by step: `docs/ops/MOBILE_RUN.md` section 7 "Keys, project id and push credentials" (P6-06).
- Added by: planning session

## H-003 — Expo account and project
- Status: OPEN
- Needed for: development builds in the cloud and the Expo push service.
- What works without it: all automated checks; local native builds if Android Studio is installed.
- What the owner must do: create an Expo account and link the project when asked in `docs/ops/MOBILE_RUN.md`.
- Where it plugs in: the EAS project id comes from the environment variable `EAS_PROJECT_ID`, which `mobile/app.config.ts` writes to `extra.eas.projectId` (P6-06). Without it the app gets no Expo push token and push stays silently off (D-070). Push only works in a development or release build, not in Expo Go. Steps: `docs/ops/MOBILE_RUN.md` section 7 and its "Push notifications end to end"; the build profiles are in `mobile/eas.json` (section 5). Backend (P4-04): set `GEZGIN_PUSH_SENDER=expo` to send through the Expo push service. `GEZGIN_PUSH_EXPO_ACCESS_TOKEN` (a secret) is needed only if the Expo project enables enhanced push security; `GEZGIN_PUSH_EXPO_BASE_URL` is optional. The receipt poll (P6-05) has `GEZGIN_PUSH_RECEIPTS_DELAY` (PT15M), `..._INTERVAL` (PT5M), `..._MAX_AGE` (PT24H) and `..._BATCH_SIZE` (1000). Reference: `docs/ops/DEPLOYMENT.md` §2.6; verify: §7.3. Adapter details: `docs/ops/PUSH.md`.
- Added by: planning session

## H-004 — Firebase project for Android push
- Status: OPEN
- Needed for: push notifications on Android.
- What works without it: in-app notifications; push is logged instead of sent.
- What the owner must do: create a Firebase project, add the Android app with the package from D-008, provide the credentials as documented.
- Where it plugs in: the environment variable `GOOGLE_SERVICES_JSON` (the path of `google-services.json`, or an EAS file variable), read by `mobile/app.config.ts` (P6-06). The FCM credentials go to EAS with `eas credentials`, run by you, for the Expo push service. Steps: `docs/ops/MOBILE_RUN.md` section 7, "Push notifications end to end". Nothing is set on the backend for FCM itself; its side is the same push switch as H-003 (`docs/ops/DEPLOYMENT.md` §7.3, `docs/ops/PUSH.md`).
- Added by: planning session

## H-005 — Apple Developer account
- Status: OPEN
- Needed for: iOS builds on devices, iOS push, App Store release. iOS builds also need macOS or a cloud build service.
- What works without it: Android path; all automated checks.
- What the owner must do: enroll, then follow `docs/ops/MOBILE_RUN.md`.
- Where it plugs in: the APNs credentials go through EAS (`eas credentials`, run by you) for iOS push. iOS builds need macOS (`docs/ops/MOBILE_RUN.md` section 4) or an EAS cloud build (section 5). Push setup is in section 7, "Push notifications end to end" (P6-06).
- Added by: planning session

## H-006 — SMTP provider
- Status: OPEN
- Needed for: real verification and password-reset emails.
- What works without it: emails are captured by the development mail catcher.
- What the owner must do: choose an email provider and supply SMTP host, port, user, password and sender address.
- Where it plugs in: environment variables `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE`, `GEZGIN_MAIL_FROM` (optional `GEZGIN_MAIL_TRANSPORT`, default `smtp`); In production `SPRING_MAIL_HOST` and `GEZGIN_MAIL_FROM` are both required and have no dev default (P6-05). `SPRING_MAIL_PROPERTIES_MAIL_SMTP_SSL_ENABLE` can replace STARTTLS, and `GEZGIN_MAIL_ASYNC` is optional. Reference: `docs/ops/DEPLOYMENT.md` §2.2; verify: §7.2 (register a test account; the code mail arrives).
- Added by: planning session

## H-007 — Cloud bucket for photos
- Status: OPEN
- Needed for: storing media in production.
- What works without it: photos are stored on local disk.
- What the owner must do: create a Google Cloud Storage or Firebase Storage bucket and a service account with access to it.
- Where it plugs in: `GEZGIN_MEDIA_STORAGE_TYPE=gcs` and `GEZGIN_MEDIA_STORAGE_GCS_BUCKET` (required with `gcs`). Optional: `GEZGIN_MEDIA_STORAGE_GCS_PREFIX` and `GEZGIN_MEDIA_STORAGE_GCS_PROJECT_ID`. `GEZGIN_MEDIA_STORAGE_GCS_CREDENTIALS_JSON` holds the service-account key JSON (a secret; blank uses the application default credentials).
  - A Firebase Storage bucket is a Cloud Storage bucket, so the same adapter serves both: `GcsMediaStorage`, selected in `MediaStorageConfig` (P6-05).
  - Local disk stays the default (`GEZGIN_MEDIA_STORAGE_DIRECTORY`, `/data/media` in the image).
  - `GEZGIN_MEDIA_PUBLIC_BASE_URL` is always required in production.
  - Reference: `docs/ops/DEPLOYMENT.md` §2.7; enable and verify: §7.4.
- Added by: planning session

## H-008 — Device QA
- Status: OPEN
- Needed for: confirming how the app looks and behaves; nothing was run on a device.
- What works without it: all automated checks.
- What the owner must do: follow the device QA checklist in `docs/plan/HANDOFF.md` and report what needs changing.
- Where it plugs in: the checklist is `docs/plan/HANDOFF.md` section 4. How to run the app for it: `docs/ops/MOBILE_RUN.md` section 10 "Running the device QA" (P6-06).
- Added by: planning session

## H-009 — Legal texts
- Status: OPEN
- Needed for: privacy policy, terms of use and data-protection notices in Turkish and English.
- What works without it: placeholder texts clearly marked as placeholders.
- What the owner must do: provide final texts.
- Where it plugs in: `backend/src/main/resources/static-pages/privacy-policy.{tr,en}.txt` and `terms-of-use.{tr,en}.txt` (the `help.{tr,en}.txt` files are placeholders too). Format: header lines `title:` and `updated:` (ISO-8601 instant, shown as the last-updated date), a blank line, then plain text with blank-line paragraphs and `# ` headings; the files are validated at startup (from P2-05, D-054). After replacing them, rebuild the image and restart the backend (`docs/ops/DEPLOYMENT.md` §10, the first-deployment checklist).
- Added by: planning session

## H-010 — Confirm app identity
- Status: OPEN
- Needed for: store release. Identifiers cannot change after publication.
- What works without it: defaults from DECISIONS D-008.
- What the owner must do: confirm or change the display name, package and bundle identifiers.
- Where it plugs in: `mobile/app.config.ts` — `name`, `slug`, `scheme`, `ios.bundleIdentifier`, `android.package` (from P0-05), and the localized display name in `mobile/locales/{tr,en}.json` (P6-06). Steps: `docs/ops/MOBILE_RUN.md` section 9.
- Added by: planning session

## H-011 — Optional: custom badge artwork
- Status: OPEN
- Needed for: illustrated badges instead of generated ones.
- What works without it: generated artwork for all badges.
- What the owner must do: supply artwork per badge code and province code if desired (the generated set from P5-07 is complete: 50 collection glyphs, 3 monthly medals, 81 hometown plates; Pamukkale and Uzungöl are the weakest at a glance).
- Where it plugs in: `mobile/src/ui/components/badge-art/` — artwork is chosen by the artwork key (badge code lowercased with hyphens, `hometown-NN` for provinces, D-074); DESIGN_SYSTEM §11 describes the procedure for giving a badge new art (§11.9) and the test that checks every seeded key against SEED_CATALOG.
- Added by: planning session

## H-012 — Optional: git remote
- Status: OPEN
- Needed for: off-machine backup of the repository.
- What works without it: local history only.
- What the owner must do: create a private repository, add it as a remote and push; remove the push deny rules from `.claude/settings.json` if agents should push in future runs.
- Where it plugs in: git configuration.
- Added by: planning session

## H-013 — Production admin credentials and secrets
- Status: OPEN
- Needed for: production deployment (token signing key, admin bootstrap, database password).
- What works without it: development defaults that must never be used in production.
- What the owner must do: generate strong values and set them as environment variables.
- Where it plugs in: token signing key `GEZGIN_TOKEN_SECRET` (at least 32 bytes; blank rejects every token); database `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` (from P0-04). Initial admin (all three or none, from P2-02): `GEZGIN_AUTH_ADMIN_EMAIL`, `GEZGIN_AUTH_ADMIN_USERNAME`, `GEZGIN_AUTH_ADMIN_PASSWORD` — an existing unverified account with that email stops startup. The token secret must be identical on every instance, because code hashes derive from it. In production a blank or short secret, the published dev key or the published dev admin password stops the start: `ProductionGuard` lists every missing or unsafe value by name (P6-05, D-088). Reference: `docs/ops/DEPLOYMENT.md` §2.1, §2.3 and §8.
- Added by: planning session

## H-014 — Confirm the Google Places storage reading
- Status: OPEN
- Needed for: using Google place data in production within the provider's terms (BR-18.3).
- What works without it: everything; the policy below is applied already.
- What the owner must do: read the current Google Maps Platform Terms and Service Specific Terms for Places API (New) and confirm the policy of D-057: place ids kept indefinitely; name, address, position, category and region fields kept with a sync time and refreshed after `places.cacheRefreshDays` (30) before being served again; stale rows kept (not deleted) because check-in history points at them. If keeping name and address for the life of the check-in history is not acceptable, the fallback is to store only the id and fetch the rest on demand (a backend change in `com.gezgin.place`).
- Where it plugs in: `docs/ops/PLACES.md` (storage policy); `places.cacheRefreshDays` runtime setting.
- Added by: P3-02

## H-015 — Optional: place photos
- Status: OPEN
- Needed for: a photo on the place screen (PLC-1). Today every place shows its designed category tile instead.
- What works without it: everything; the category tile stands in for the photo.
- What the owner must do: choose a photo source. Either supply licensed pictures for the 25 seeded landmarks with their sources, or decide to enable Google place photos. That needs attribution handling and a fresh look at the provider's terms (H-014).
- Where it plugs in: the place's photo URL and attribution columns exist but nothing writes them (D-057 deliberately requests no Google photos). A small migration with licensed landmark pictures, or an admin field for the photo, would fill them (D-092).
- Added by: P6-07
