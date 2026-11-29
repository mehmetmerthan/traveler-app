import type { ConfigContext, ExpoConfig } from 'expo/config';

/**
 * Typed Expo app config (D-008). Nothing secret lives here: the map keys are read from the
 * build environment and are empty when unset (see mobile/.env.example).
 */
const googleMapsAndroidApiKey = process.env.GOOGLE_MAPS_ANDROID_API_KEY || undefined;
const googleMapsIosApiKey = process.env.GOOGLE_MAPS_IOS_API_KEY || undefined;

// The Expo config loader cannot import app source files, so the native-chrome colors are
// repeated here. They MUST equal the `canvas` color token (src/ui/theme/colors.ts); the test
// src/ui/theme/native-colors.test.ts fails if they drift.
const canvasColor = '#F2F6F6';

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
  ios: {
    bundleIdentifier: 'com.gezgin.app',
  },
  android: {
    package: 'com.gezgin.app',
    adaptiveIcon: {
      // Equals the `canvas` token (checked by theme/native-colors.test.ts).
      backgroundColor: canvasColor,
      foregroundImage: './assets/images/android-icon-foreground.png',
      backgroundImage: './assets/images/android-icon-background.png',
      monochromeImage: './assets/images/android-icon-monochrome.png',
    },
  },
  plugins: [
    'expo-router',
    'expo-dev-client',
    [
      'expo-splash-screen',
      {
        // Equals the `canvas` token (checked by theme/native-colors.test.ts).
        backgroundColor: canvasColor,
        image: './assets/images/splash-icon.png',
        imageWidth: 120,
      },
    ],
    ['expo-localization', { supportedLocales: { ios: ['tr', 'en'], android: ['tr', 'en'] } }],
    // Tokens only (TECH-1). Face ID is not used, so no usage text is declared.
    'expo-secure-store',
    // Foreground location only (PERM-3): no background modes on either platform. Default
    // permission texts in English; the full bilingual native strings are P6-06.
    [
      'expo-location',
      {
        locationWhenInUsePermission:
          'Gezgin uses your location while the app is open to find nearby places and to confirm you are there when you check in.',
        isIosBackgroundLocationEnabled: false,
        isAndroidBackgroundLocationEnabled: false,
        isAndroidForegroundServiceEnabled: false,
      },
    ],
    // Camera for check-in photos; the photo picker needs no library permission on modern systems.
    [
      'expo-image-picker',
      {
        photosPermission:
          'Gezgin needs access to your photos so you can add pictures to your check-ins.',
        cameraPermission: 'Gezgin uses your camera to take photos for your check-ins.',
        microphonePermission: false,
      },
    ],
    // Permission only; registering for push tokens is P4-09.
    'expo-notifications',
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
  // for the Google provider where it is not linked.
  extra: { ...config.extra, googleMapsIos: Boolean(googleMapsIosApiKey) },
  experiments: { typedRoutes: true },
});
