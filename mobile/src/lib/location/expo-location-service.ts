import * as Location from 'expo-location';

import { createLocationPermission } from '../permissions/permissions';
import { withTimeout } from '../timeout';
import { LocationError, type DevicePosition, type LocationService } from './location-port';
import { locationSettings } from './location-settings';

/** The Expo-backed service: the only code that reads positions from `expo-location`. */
export function createExpoLocationService(): LocationService {
  const permission = createLocationPermission();

  return {
    permission,
    async getPosition(): Promise<DevicePosition> {
      let state;
      try {
        state = await permission.get();
      } catch {
        throw new LocationError('unavailable');
      }
      if (state !== 'granted') throw new LocationError('permission');

      let enabled = true;
      try {
        enabled = await Location.hasServicesEnabledAsync();
      } catch {
        // Cannot tell: let the position request decide.
      }
      if (!enabled) throw new LocationError('services-disabled');

      try {
        const fix = await withTimeout(
          Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.High }),
          locationSettings.fixTimeoutMs,
          () => new LocationError('timeout'),
        );
        return {
          latitude: fix.coords.latitude,
          longitude: fix.coords.longitude,
          accuracyMeters: typeof fix.coords.accuracy === 'number' ? fix.coords.accuracy : null,
          isMocked: fix.mocked === true,
        };
      } catch (error) {
        throw error instanceof LocationError ? error : new LocationError('unavailable');
      }
    },
  };
}
