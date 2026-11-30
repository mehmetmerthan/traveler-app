import type { ConfigContext, ExpoConfig } from 'expo/config';

import tr from './locales/tr.json';

/**
 * Typed Expo app config (D-008). Nothing secret lives here. Build-time values come from the
 * environment and are all optional, so the project builds without any of them (docs/ops/MOBILE_RUN.md):
 *
 * - GOOGLE_MAPS_ANDROID_API_KEY, GOOGLE_MAPS_IOS_API_KEY (H-002): the Maps SDK keys.
 * - EAS_PROJECT_ID (H-003): the Expo project id; without it the app gets no Expo push token.
 * - GOOGLE_SERVICES_JSON (H-004): path of the Firebase `google-services.json` for Android push.
 * - APP_ENV: `development` (the default), `preview` or `production`. Only the last two close the
 *   plain-HTTP local-network exception on iOS (eas.json sets it per build profile).
 */
const googleMapsAndroidApiKey = process.env.GOOGLE_MAPS_ANDROID_API_KEY || undefined;
const googleMapsIosApiKey = process.env.GOOGLE_MAPS_IOS_API_KEY || undefined;
const easProjectId = process.env.EAS_PROJECT_ID || undefined;
const googleServicesFile = process.env.GOOGLE_SERVICES_JSON || undefined;
const isReleaseBuild = ['preview', 'production'].includes(process.env.APP_ENV ?? '');

// The Expo config loader cannot import app source files, so the brand colors are repeated here.
// They MUST equal the theme tokens (src/ui/theme/colors.ts): `canvas` for the splash, `primary`
// for the adaptive icon and notification accent. The test
// src/ui/theme/native-colors.test.ts fails if they drift.
const canvasColor = '#F2F6F6';
const primaryColor = '#0A5C7A';

// Permission texts live in locales/*.json (P6-06). The Info.plist default is Turkish (the app's
// default language); `locales` below adds the Turkish and English InfoPlist.strings files.
const locationText = tr.NSLocationWhenInUseUsageDescription;

export default ({ config }: ConfigContext): ExpoConfig => ({
  ...config,
  name: 'Gezgin',
  slug: 'gezgin',
  scheme: 'gezgin',
  version: '1.0.0',
  orientation: 'portrait',
  icon: './assets/images/icon.png',
  // Light theme only (DESIGN_SYSTEM 4.4): native chrome must match.
  userInterfaceStyle: 'light',
  locales: { tr: './locales/tr.json', en: './locales/en.json' },
  ios: {
    bundleIdentifier: 'com.gezgin.app',
    // The home-screen icon follows the system appearance on iOS 18 and later.
    icon: {
      light: './assets/images/icon.png',
      dark: './assets/images/icon-dark.png',
      tinted: './assets/images/icon-tinted.png',
    },
    infoPlist: {
      // Turkish is the default language; a device in any other language than Turkish or English
      // therefore sees the Turkish permission texts, like the app itself.
      CFBundleDevelopmentRegion: 'tr',
      // Only standard HTTPS (the system's own encryption) is used: no export compliance questions.
      ITSAppUsesNonExemptEncryption: false,
      // Development and local builds reach the backend over plain HTTP on the local network
      // (192.168.x.x or the simulator host). Preview and production builds use HTTPS only.
      ...(isReleaseBuild ? {} : { NSAppTransportSecurity: { NSAllowsLocalNetworking: true } }),
    },
  },
  android: {
    package: 'com.gezgin.app',
    ...(googleServicesFile ? { googleServicesFile } : {}),
    // Only what the app uses (location while in use, camera, notifications): never audio, never
    // broad storage access, never background location (PERM-3). Android has no usage text for
    // manifest permissions: the system dialog is fixed and the app shows its own rationale first.
    blockedPermissions: [
      'android.permission.RECORD_AUDIO',
      'android.permission.READ_EXTERNAL_STORAGE',
      'android.permission.WRITE_EXTERNAL_STORAGE',
      'android.permission.ACCESS_BACKGROUND_LOCATION',
      'android.permission.SYSTEM_ALERT_WINDOW',
    ],
    adaptiveIcon: {
      // Equals the `primary` token (checked by theme/native-colors.test.ts).
      backgroundColor: primaryColor,
      foregroundImage: './assets/images/android-icon-foreground.png',
      backgroundImage: './assets/images/android-icon-background.png',
      monochromeImage: './assets/images/android-icon-monochrome.png',
    },
  },
  web: { favicon: './assets/images/favicon.png' },
  plugins: [
    'expo-router',
    'expo-dev-client',
    [
      'expo-splash-screen',
      {
        // Equals the `canvas` token (checked by theme/native-colors.test.ts).
        backgroundColor: canvasColor,
        image: './assets/images/splash-icon.png',
        imageWidth: 200,
        // No `dark` variant here on purpose: it would switch iOS to the automatic interface style and
        // break the light-only rule (DESIGN_SYSTEM 4.4). splash-icon-dark.png is ready for a dark theme.
      },
    ],
    ['expo-localization', { supportedLocales: { ios: ['tr', 'en'], android: ['tr', 'en'] } }],
    // Tokens only (TECH-1). Face ID is not used, so no usage text is declared.
    ['expo-secure-store', { faceIDPermission: false }],
    // Foreground location only (PERM-3): no background modes on either platform.
    [
      'expo-location',
      {
        locationWhenInUsePermission: locationText,
        // Only "while in use": no Always or motion usage strings in Info.plist.
        locationAlwaysAndWhenInUsePermission: false,
        locationAlwaysPermission: false,
        motionUsagePermission: false,
        isIosBackgroundLocationEnabled: false,
        isAndroidBackgroundLocationEnabled: false,
        isAndroidForegroundServiceEnabled: false,
      },
    ],
    // Camera for check-in photos; the photo picker needs no library permission on modern systems.
    [
      'expo-image-picker',
      {
        photosPermission: tr.NSPhotoLibraryUsageDescription,
        cameraPermission: tr.NSCameraUsageDescription,
        microphonePermission: false,
      },
    ],
    // Permission and token only; the small status-bar icon is the brand mark (white, alpha only).
    ['expo-notifications', { icon: './assets/images/notification-icon.png', color: primaryColor }],
    // Google Maps SDK keys from the build environment. Without a key the app still builds: Android
    // shows an empty map and iOS uses the system map (see `extra.googleMapsIos` and src/lib/maps.ts).
    [
      'react-native-maps',
      {
        androidGoogleMapsApiKey: googleMapsAndroidApiKey,
        iosGoogleMapsApiKey: googleMapsIosApiKey,
      },
    ],
  ],
  // Not secret: tells the app whether the iOS build carries the Google Maps SDK, so it never asks
  // for the Google provider where it is not linked. The EAS project id is public by design.
  extra: {
    ...config.extra,
    googleMapsIos: Boolean(googleMapsIosApiKey),
    ...(easProjectId ? { eas: { projectId: easProjectId } } : {}),
  },
  experiments: { typedRoutes: true },
});
