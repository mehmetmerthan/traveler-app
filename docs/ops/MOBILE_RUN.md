# Running the mobile app on a device (development build)

How to build and run the Gezgin app on an Android emulator or phone and on iOS, against the backend on your computer. Nothing in this
project was ever run on a device (CLAUDE.md rule 7): this guide is written from the documentation of Expo SDK 58 and from the
configuration checks that were run, so expect to adjust a step if your machine differs, and note what did not work in your device QA report (section 10).

Related: `docs/ops/LOCAL_DEV.md` (the backend, the mail catcher, the clock control), `docs/ops/PUSH.md` (push on the backend side),
`docs/plan/HUMAN_TODO.md` (H-002 to H-005, H-008, H-010), `docs/plan/HANDOFF.md` section 4 (the device QA checklist).

## 1. Read this first

- **The app needs a development build, not Expo Go** (D-016). It uses native modules and config plugins that Expo Go does not carry
  (maps with your key, push, location settings, the app icon and the Turkish and English permission texts). A development build is the
  Gezgin app with the Expo development launcher inside: it starts, asks for the address of the JavaScript server (Metro) on your
  computer and loads the app from there, so most edits show up without a rebuild.
- **Two ways to get a development build.**
  - **Local build** (free): your computer compiles it. Android works on Windows, macOS and Linux with Android Studio. iOS needs a Mac with Xcode.
  - **EAS cloud build** (needs your Expo account, H-003, and for an iPhone the Apple Developer account, H-005; build minutes may cost money): you run `eas build`
    yourself, see section 5. The agents that wrote this project never ran one.
- **Which path:** Android emulator or phone on Windows: section 3, local build. iPhone without a Mac: section 5, EAS cloud build (needs H-005). Mac: section 4.

## 2. Prerequisites

| You need | For | Notes |
|---|---|---|
| Node.js 22.13 or newer, or 24 (24.14 is what the project was checked with) | everything | `node -v`; Expo SDK 58 supports `^22.13.0 \|\| ^24.3.0` and newer |
| Git Bash (Windows) or any shell | the scripts | the commands below use Bash syntax |
| Docker Desktop and a JDK | the backend | `docs/ops/LOCAL_DEV.md` prerequisites |
| **Android:** Android Studio (current stable), with the SDK Platform 37, Build-Tools 37.0.0, NDK 27.1.12297006 and Command-line Tools installed from the SDK Manager (Gradle downloads missing parts itself once the licenses are accepted: `sdkmanager --licenses`) | local Android build | set `ANDROID_HOME` to the SDK folder and add `platform-tools` to `PATH`; use the JDK that Android Studio ships (JDK 17) for Gradle if your default JDK is newer (`JAVA_HOME`) |
| **Android emulator:** a virtual device with a **Google Play** system image (API 34 or newer) | emulator | the Play image is needed for push; a plain image runs the app but cannot receive push |
| **Android phone:** a cable, developer options and USB debugging switched on | phone | check with `adb devices` |
| **iOS simulator:** a Mac, the current stable Xcode with an iOS simulator runtime, CocoaPods (ships with Xcode tooling for Expo builds) | simulator | Windows and Linux cannot build for iOS locally |
| **iPhone:** the Apple Developer account (H-005), a Mac with Xcode for a local build or an EAS build, and Developer Mode switched on on the phone (Settings, Privacy and Security) | device | an internal build also needs the phone registered with EAS: `eas device:create` |

Then, once, in a terminal at the repository root:

```bash
cd mobile
npm ci
cp .env.example .env     # the mobile environment file; git-ignored, never committed
```

## 3. Android: emulator or phone (local build)

1. Start the backend first (section 6 for the address your device needs):
   ```bash
   bash scripts/dev-up.sh
   bash scripts/backend-run.sh      # leave it running in its own terminal
   ```
2. In `mobile/.env` set the backend address (section 6 table). For the emulator the default of `.env.example`
   (`http://127.0.0.1:58080`) is **wrong**: use `http://10.0.2.2:58080`.
3. Start the emulator in Android Studio (Device Manager), or plug in the phone and check `adb devices`.
4. Build and install the development build (first time: 10 to 25 minutes while Gradle downloads and compiles):
   ```bash
   cd mobile
   npx expo run:android            # for a phone with several devices add: --device
   ```
   **Windows warning:** while it says "Running prebuild" the first step can take a very long time (tens of minutes, one CPU core busy). The cause appears to be a Windows path
   problem inside Expo's package-rename step, which scans the whole project folder including `node_modules`; it is not a hang. If you do not want to wait, build on Linux or macOS, in WSL2 (keep the
   repository inside the WSL file system), or use an EAS cloud build (section 5). On the machine of the agents, the same prebuild finished in 5 seconds once `node_modules` was not inside the project folder.
   This generates the `android/` folder (continuous native generation; git-ignored, never committed), compiles the app with the
   development client, installs it, starts Metro and opens the app. Without a map key (section 7) it still builds; maps are empty on Android.
5. Later runs: start only the JavaScript server and open the installed app, which lists it:
   ```bash
   npx expo start --dev-client
   ```
   Press `a` for the Android device, or scan the QR code with the app. After changing `.env` or `app.config.ts` restart with `-c` (clears the cache).
   **`EXPO_PUBLIC_API_URL` is inlined when the JavaScript is bundled**, so a changed address needs a restart of Metro with `-c`, not a rebuild.
   Maps keys, permission texts, icons and anything in `app.config.ts` need a new native build (`npx expo run:android` again, add `--no-build-cache` if a change does not show).
6. Android allows plain `http://` to your computer in this (debug) build. A release build (`preview`, `production`) does not: they must talk HTTPS (section 12).
7. **Emulator location:** the emulator has no GPS. Open the emulator's Extended controls (the three dots), Location, set a point in a Turkish city
   and press Save/Set location, before opening the check-in flow. The server decides whether you are close enough to a place (D-017 radii).

## 4. iOS: simulator or device on a Mac (local build)

1. Backend as in section 3 step 1.
2. In `mobile/.env` set `EXPO_PUBLIC_API_URL=http://localhost:58080` for the simulator (it shares your Mac's network). For a real iPhone use your Mac's LAN address (section 6).
3. Simulator:
   ```bash
   cd mobile
   npx expo run:ios                 # picks a simulator; add --device to choose a simulator or a connected iPhone
   ```
   The first run generates `ios/` (git-ignored), installs the pods and compiles (10 to 30 minutes). Without the iOS map key the app uses Apple Maps; with it, Google Maps (D-059).
4. **iPhone with a cable:** `npx expo run:ios --device`. Xcode signing needs your Apple Developer team: open `mobile/ios/Gezgin.xcworkspace` once in Xcode, select the target Gezgin,
   Signing & Capabilities, choose your team, and let Xcode create the profile. The bundle identifier `com.gezgin.app` (D-008) may already be taken by another account:
   if Xcode says so, confirm your own identifiers first (H-010, section 9), then rebuild.
5. **Simulator location and photos:** Features, Location, pick a custom location or a city run. Drag a photo onto the simulator to add it to the library. The simulator has no camera: choose "from library" in the check-in flow.
6. Later runs: `npx expo start --dev-client`, press `i`.

## 5. EAS cloud builds (optional; run by you, costs may apply)

The profiles are in `mobile/eas.json`. Nothing is started by any script. You need the Expo account (H-003) and, for iOS devices or the stores, H-005.

| Profile | What it is | Command (run in `mobile/`) |
|---|---|---|
| `development` | Android development client (APK), internal distribution; iOS device build | `npx eas-cli build --profile development --platform android` (or `ios`) |
| `development-simulator` | iOS development client for the simulator (extends `development`, `localhost` API address) | `npx eas-cli build --profile development-simulator --platform ios` |
| `preview` | A release-mode build for testers, internal distribution; **HTTPS backend only** | `npx eas-cli build --profile preview --platform all` |
| `production` | The store build (Android app bundle, auto-incremented build numbers); **HTTPS backend only** | `npx eas-cli build --profile production --platform all` |

One-time setup:

1. `npx eas-cli login`, then `npx eas-cli init` in `mobile/`. It creates the project in your Expo account and prints the **project id**. The configuration is dynamic
   (`app.config.ts`), so the command may not write it for you: put the id into the variable `EAS_PROJECT_ID` (section 7), which `app.config.ts` copies into `extra.eas.projectId`.
2. Build-time variables are **not** read from your `mobile/.env` in the cloud (it is git-ignored and never uploaded). Create them as EAS environment variables:
   `npx eas-cli env:create` and answer the prompts (name, value, environments development, preview and production, visibility "Sensitive" for keys). The profiles select the
   environment of the same name. For `preview` and `production` also create `EXPO_PUBLIC_API_URL` with the HTTPS address of a deployed backend (there is none in this project yet; the
   deployment is not part of this run).
3. Install the finished build: Android, open the build page link on the phone and install the APK (allow installs from the browser); iOS, register the device first (`npx eas-cli device:create`), then
   rebuild, and install from the link.
4. Run Metro on your computer (`npx expo start --dev-client`) and open the app on the device. An EAS development build for Android or an iPhone finds your computer only through the LAN address (section 6).

## 6. Pointing the app at the backend

The app reads `EXPO_PUBLIC_API_URL` (`mobile/src/lib/config.ts`) and calls `<value>/graphql`. The backend (profile `dev`) listens on port 58080.

| Where the app runs | Set in `mobile/.env` | Backend setting |
|---|---|---|
| Android emulator | `EXPO_PUBLIC_API_URL=http://10.0.2.2:58080` (10.0.2.2 is the emulator's name for your computer) | none: the default loopback bind is reachable |
| iOS simulator (Mac) | `EXPO_PUBLIC_API_URL=http://localhost:58080` | none |
| **A phone (Android or iPhone) on your Wi-Fi** | `EXPO_PUBLIC_API_URL=http://<your computer's LAN address>:58080` | **the opt-in below** |

Alternative for an Android phone on a cable, without opening the backend to the network: `adb reverse tcp:58080 tcp:58080` and `adb reverse tcp:8081 tcp:8081`, then use
`EXPO_PUBLIC_API_URL=http://127.0.0.1:58080`. It forwards the phone's own loopback to your computer.

### A phone on the local network (D-088)

By default the backend listens on `127.0.0.1` only, so a phone cannot reach it. Opening it to the network is an explicit choice, and the backend **refuses to start** until you replace
the two values that are published in this repository (the token signing key and the administrator password of the `dev` profile; on a network, anybody could forge an administrator token or sign in as the administrator with
them). The full explanation is in `docs/ops/LOCAL_DEV.md`, "Reaching the backend from a phone on the LAN".

1. Find your computer's LAN address: Windows `ipconfig` (the IPv4 address of your Wi-Fi adapter, for example `192.168.1.23`), macOS `ipconfig getifaddr en0`. The phone must be on the same network (a guest or "client isolation" network blocks it).
2. In the terminal that starts the backend (Git Bash), with your own values (12 or more characters for the password with a letter and a digit, at least 32 characters for the secret):
   ```bash
   export GEZGIN_DEV_BIND_ADDRESS=0.0.0.0            # or just the address of your Wi-Fi adapter
   export GEZGIN_TOKEN_SECRET='<your own random string of at least 32 characters>'
   export GEZGIN_AUTH_ADMIN_PASSWORD='<your own password>'
   bash scripts/dev-up.sh
   bash scripts/backend-run.sh
   ```
3. **An existing database:** the administrator account is created once, so a database that was used before still holds the published password, and the backend refuses to start (`DevAdminPasswordGuard`). Either throw the
   data away (`bash scripts/dev-down.sh --reset`, then `bash scripts/dev-up.sh`) or change that password with the `changePassword` mutation while the backend runs on loopback (sign in as `gezgin.admin`, see `docs/ops/ADMIN_API.md` section 1), then restart with the variables above.
4. Allow the ports through the firewall. Windows asks the first time Java listens: allow **private networks**. Otherwise add an inbound rule for TCP 58080 (backend) and TCP 8081 (Metro).
5. Check from the phone's browser: `http://<address>:58080/actuator/health` must show `{"status":"UP"}`. If not, it is the network or firewall, not the app.
6. Put `EXPO_PUBLIC_API_URL=http://<address>:58080` in `mobile/.env`, restart Metro with `npx expo start --dev-client -c`, and open the app. The first screen that talks to the server shows the error state with "Try again" while the address is wrong.

The database and the mail catcher stay on `127.0.0.1` in every case. Do this only on a network you trust, and stop the backend (Ctrl+C) when you are done.
iOS allows the plain `http://` address in development builds because `app.config.ts` adds the local-network exception for them (`NSAllowsLocalNetworking`); `preview` and `production` builds do not carry it.

## 7. Keys, project id and push credentials

All build-time values are environment variables read by `mobile/app.config.ts`. None is required for the app to build and run; each switches one feature on. For local builds put them in `mobile/.env`
(git-ignored); for EAS cloud builds create them with `npx eas-cli env:create` (section 5 step 2). After changing one, make a new native build.

| Variable | Item | Effect | Where it comes from |
|---|---|---|---|
| `GOOGLE_MAPS_ANDROID_API_KEY` | H-002 | Maps on Android (without it the map is empty) | Google Cloud console: enable "Maps SDK for Android", create a key restricted to the package `com.gezgin.app` and your signing certificate's SHA-1 (a debug build is signed with the debug keystore: `cd mobile/android && ./gradlew signingReport`) |
| `GOOGLE_MAPS_IOS_API_KEY` | H-002 | Google Maps on iOS (without it the app uses Apple Maps) | Google Cloud console: enable "Maps SDK for iOS", key restricted to the bundle id `com.gezgin.app` |
| `EAS_PROJECT_ID` | H-003 | The Expo project id; without it the app gets no push token and push stays silently off (D-070) | printed by `npx eas-cli init` (a UUID); copied to `extra.eas.projectId` |
| `GOOGLE_SERVICES_JSON` | H-004 | Firebase configuration for Android push | Firebase console: create a project, add an Android app with the package `com.gezgin.app`, download `google-services.json`. Local build: save it to `mobile/google-services.json` (git-ignored) and set `GOOGLE_SERVICES_JSON=./google-services.json`. EAS: create the variable with type **File** and upload the file |
| `APP_ENV` | none | `development` (default), `preview` or `production`; the two release values remove the plain-HTTP exception on iOS. Set by `eas.json`; leave unset locally | |

Example `mobile/.env` (never commit it):

```
EXPO_PUBLIC_API_URL=http://10.0.2.2:58080
GOOGLE_MAPS_ANDROID_API_KEY=AIza...your key...
GOOGLE_MAPS_IOS_API_KEY=AIza...your key...
EAS_PROJECT_ID=00000000-0000-0000-0000-000000000000
GOOGLE_SERVICES_JSON=./google-services.json
```

### Push notifications end to end (H-003, H-004, H-005)

Push needs all of these; each step is separate and the app works without any of them (in-app notifications are unaffected, the backend only logs push):

1. **Expo project:** `EAS_PROJECT_ID` as above. Push works only in a development or release build on a real device or a Google Play emulator, never in Expo Go.
2. **Android (FCM):** `google-services.json` as above, then upload the FCM credentials to Expo: Firebase console, Project settings, Service accounts, "Generate new private key" (a JSON file; keep it out of the repository), then
   `npx eas-cli credentials`, platform Android, your build profile, "Google Service Account", "Manage your Google Service Account Key for Push Notifications (FCM V1)", upload it.
3. **iOS (APNs):** needs the Apple Developer account (H-005). An EAS build creates and stores the push key for you when you sign in with your Apple account during the first iOS build (`npx eas-cli credentials` shows or recreates it). A local Xcode build needs the "Push Notifications" capability, which you add under Signing & Capabilities.
4. **Backend:** start it with `GEZGIN_PUSH_SENDER=expo` (and the optional variables of `docs/ops/PUSH.md`). Without it the backend uses the logging sender.
5. **Try it:** sign in on the device, accept the notification permission (Settings screen or the first prompt), then have another account follow or like from a second device, the simulator, or the API. The backend logs one line per batch; a removed token (`DeviceNotRegistered`) is deleted automatically.

## 8. Test accounts, verification codes, the clock and the administrator

- **Verification codes.** Registration, email verification and password reset send an email. In development the backend sends it to the mail catcher, not to the internet: open **http://127.0.0.1:58025** (Mailpit) on your computer and read the six-digit code from the newest message.
  The catcher keeps mail only in memory (a restart of the stack empties it). It is bound to your computer only, so open it on the computer, not on the phone.
- **Throwaway accounts.** Register as many as you like. To see social features you need two accounts: use the simulator or emulator for the second one, or a second install.
- **The dev administrator and the clock control.** `docs/ops/LOCAL_DEV.md` ("Development clock control") documents `GET and POST /dev/clock` and `POST /dev/jobs/run`, which move the backend's clock and run the monthly close and the challenge generation.
  They need the access token of an `ADMIN` account: on loopback that is `gezgin.admin` with the local-only password of LOCAL_DEV; on a network-facing backend it is the password **you** set in section 6. Useful for the device QA of the month-based features
  (the leaderboard rollover, monthly champion badges and notifications, challenges of the new month). Warnings that matter on a device:
  - Moving the clock forward signs every app session out after the access token's 15 minutes (the app refreshes it by itself, or asks you to sign in again).
  - The close of a month is permanent: do this only on a database you can throw away (`bash scripts/dev-down.sh --reset`).
  - Never use the clock control on a network you do not trust: bind the backend to loopback again afterwards.
- **Content.** The places, badges and challenges come from the seed data of the backend (`docs/product/SEED_CATALOG.md`); the admin API (`docs/ops/ADMIN_API.md`) edits them without a new release.

## 9. The app identity (H-010)

Display name "Gezgin", slug `gezgin`, URL scheme `gezgin`, Android package and iOS bundle identifier `com.gezgin.app` (D-008). Change them before any store release in `mobile/app.config.ts`
(`name`, `slug`, `scheme`, `ios.bundleIdentifier`, `android.package`), and in `mobile/locales/tr.json` and `en.json` (`CFBundleDisplayName`). Identifiers cannot change after publication.
If you change the package or bundle id, also use the same value in the Firebase app (H-004), the Maps key restrictions (H-002) and the Apple identifier (H-005), delete the generated `android/` and `ios/` folders, and build again.

Icons and splash: `mobile/assets/images/` (generated by `npm run brand:assets` in `mobile/` from `mobile/scripts/brand-assets.cjs`; the SVG sources are in `mobile/assets/brand/`; design in `docs/architecture/DESIGN_SYSTEM.md` section 8.6).
Permission texts: `mobile/locales/tr.json` and `en.json` (iOS, shown in the device language: Turkish or English, Turkish for any other language). Android has no manifest permission text: the app shows its own explanation before the system dialog.

## 10. Running the device QA (H-008)

1. Get the app running against the backend (sections 3 to 6) and sign in with a new account.
2. Open `docs/plan/HANDOFF.md` section 4 "Device QA checklist". Go through it flow by flow, on **an Android device and an iPhone** where you have both, and with Turkish and English as the phone language
   (the app follows the phone: English phone, English app; any other language, Turkish).
3. For each line note: passed, or what is wrong and a screenshot. Pay special attention to what no test can see: looks and feel, fonts and Turkish letters, spacing and balance of colors, animation smoothness,
   the keyboard covering fields, safe areas, the permission dialogs and their texts, map behavior, push arriving, photos from the camera and library, the icon and the splash.
4. Also try the odd conditions: airplane mode (the offline notices), stopping the backend (the error states and "Try again"), the largest system font size, the phone's reduce-motion setting, and a small phone.
5. Report what should change; the owner's list becomes the next task list.

A short smoke path for the first launch: splash, intro, register, read the code from Mailpit, verify, sign in, allow location, find a place, check in with a photo, see the reward screen, open the feed, the map, badges, the leaderboard and settings; then switch the language and sign out.

## 11. Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| The app opens and says the server cannot be reached, "Try again" does nothing | Wrong `EXPO_PUBLIC_API_URL` for this device (section 6), backend not running, or a firewall. Test `http://<address>:58080/actuator/health` in the device browser. After changing `.env`, restart Metro with `-c`. |
| Backend refuses to start after `GEZGIN_DEV_BIND_ADDRESS` | `DevNetworkGuard` or `DevAdminPasswordGuard`: override `GEZGIN_TOKEN_SECRET` and `GEZGIN_AUTH_ADMIN_PASSWORD`, and reset the database or change the old administrator's password (section 6 step 3). The message names which one. |
| The development launcher cannot find Metro | Same Wi-Fi? Firewall rule for 8081? Enter the address by hand (`http://<address>:8081`) in the launcher, or use `adb reverse tcp:8081 tcp:8081` on Android. |
| `npx expo run:android` or `prebuild` sits at "Running prebuild" for a very long time on Windows | The Windows path problem described in section 3 step 4. Wait, or build in WSL2, on Linux or macOS, or in the cloud. |
| Android build fails on SDK, NDK or licenses | Install the parts of section 2 from the SDK Manager, run `sdkmanager --licenses`, set `ANDROID_HOME` and `JAVA_HOME`. `cd mobile/android && ./gradlew clean` and run again. |
| A change in `app.config.ts`, `.env` keys or assets does not show | Native settings need a new build: delete `mobile/android` or `mobile/ios` (generated, safe to delete) and run `npx expo run:android` or `run:ios` again. |
| Map is empty on Android | No `GOOGLE_MAPS_ANDROID_API_KEY`, or the key restriction does not match the package and the signing certificate's SHA-1. |
| No code arrives | It never leaves your computer: open http://127.0.0.1:58025 on the computer. After a stack restart the catcher is empty; request a new code. |
| No push | Expo Go instead of a development build; no `EAS_PROJECT_ID`; missing FCM or APNs credentials; backend not started with `GEZGIN_PUSH_SENDER=expo`; the emulator has no Google Play image; the notification permission was denied. |
| Everything signs out after moving the clock | Expected (section 8). Sign in again. |

## 12. Known limitations

- **Windows and `expo prebuild` for Android.** Very slow on Windows with Expo SDK 58 (section 3 step 4). It was not tried with the real `node_modules` inside the project folder to the end; the agents' check avoided it by keeping `node_modules` in the parent folder.
- **Never run on a device.** Every step above is from documentation and from the configuration checks (`expo prebuild` for both platforms in a temporary directory succeeded: Android natively, iOS with the platform check of Expo's CLI bypassed because Windows cannot generate it; the JavaScript bundles for both platforms build). The first real build can reveal local setup problems; section 11 lists the likely ones.
- **No hosted backend.** `preview` and `production` builds need an HTTPS backend that does not exist in this project; Android release builds refuse plain `http://` and iOS release builds carry no local-network exception. Until one exists, use a `development` build for everything.
- **iOS needs a Mac** for local builds, and the EAS route for a real iPhone needs the paid Apple Developer account (H-005). Windows can build and run Android only.
- **Light theme only** (DESIGN_SYSTEM 4.4). The dark and tinted iOS home-screen icons work; the dark splash artwork is prepared but not wired (it would switch iOS to the automatic interface style), until a dark theme exists.
- **Emulators and simulators** have no real GPS, camera or push in every combination (section 3 step 7, section 4 step 5, section 7): the final QA of location, the camera and push should be done on a phone.
- **Maps** show nothing on Android without a Google key and use Apple Maps on iOS without one. Keys must be restricted to the app identifiers before a store release.
- **Push** needs the Expo project, FCM and APNs credentials (section 7); the backend does not poll push receipts (`docs/ops/PUSH.md`).
- **Legal texts** are placeholders until H-009; the store listing, privacy labels and review are not part of this run.
- **EAS builds were never started** and the `eas.json` profiles are unvalidated by the service: `eas build` may ask you for one more answer (for example the Android keystore: let EAS generate one).
