import type { ConfigContext, ExpoConfig } from 'expo/config';

/**
 * Typed Expo app config (D-008). Nothing secret lives here: the map keys are read from the
 * build environment and are empty when unset (see mobile/.env.example).
 */
const googleMapsAndroidApiKey = process.env.GOOGLE_MAPS_ANDROID_API_KEY || undefined;
const googleMapsIosApiKey = process.env.GOOGLE_MAPS_IOS_API_KEY || undefined;

export default ({ config }: ConfigContext): ExpoConfig => ({
  ...config,
  name: 'Gezgin',
  slug: 'gezgin',
  scheme: 'gezgin',
  version: '1.0.0',
  orientation: 'portrait',
  icon: './assets/images/icon.png',
  userInterfaceStyle: 'automatic',
  ios: {
    bundleIdentifier: 'com.gezgin.app',
    // Google Maps SDK key for iOS. Wired through the built-in config field now; when
    // react-native-maps is added (map task) the same variable feeds its config plugin option
    // `iosGoogleMapsApiKey`.
    config: { googleMapsApiKey: googleMapsIosApiKey },
  },
  android: {
    package: 'com.gezgin.app',
    adaptiveIcon: {
      backgroundColor: '#E6F4FE',
      foregroundImage: './assets/images/android-icon-foreground.png',
      backgroundImage: './assets/images/android-icon-background.png',
      monochromeImage: './assets/images/android-icon-monochrome.png',
    },
    // Google Maps SDK key for Android (same note as iOS: plugin option `androidGoogleMapsApiKey`).
    config: { googleMaps: { apiKey: googleMapsAndroidApiKey } },
  },
  plugins: [
    'expo-router',
    'expo-dev-client',
    [
      'expo-splash-screen',
      {
        backgroundColor: '#FFFFFF',
        image: './assets/images/splash-icon.png',
        imageWidth: 120,
      },
    ],
    ['expo-localization', { supportedLocales: { ios: ['tr', 'en'], android: ['tr', 'en'] } }],
  ],
  experiments: { typedRoutes: true },
});
