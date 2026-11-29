import Constants from 'expo-constants';
import { Platform } from 'react-native';
import { PROVIDER_GOOGLE } from 'react-native-maps';

/** `extra` as `app.config.ts` fills it for the maps. */
type MapsExtra = { googleMapsIos?: boolean };

/**
 * The map provider to ask for. Android only has Google Maps. On iOS the Google provider exists only
 * in builds made with an iOS key (`extra.googleMapsIos`); otherwise the system map is used, so a
 * build without keys still opens maps instead of failing (ARCHITECTURE section 2).
 */
export function mapProvider(
  os: string = Platform.OS,
  extra: MapsExtra = (Constants.expoConfig?.extra ?? {}) as MapsExtra,
): typeof PROVIDER_GOOGLE | undefined {
  if (os === 'android') return PROVIDER_GOOGLE;
  if (os === 'ios' && extra.googleMapsIos) return PROVIDER_GOOGLE;
  return undefined;
}
