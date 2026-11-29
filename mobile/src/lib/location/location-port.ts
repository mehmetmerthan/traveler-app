import type { PermissionHelper } from '../permissions/permissions';

/** The device position at one moment, as the check-in input needs it. */
export type DevicePosition = {
  latitude: number;
  longitude: number;
  /** Accuracy radius in meters; `null` when the device reports none (the server then rejects it). */
  accuracyMeters: number | null;
  /** True when the platform reports the position as mocked (Android reports it; iOS does not). */
  isMocked: boolean;
};

/**
 * Why a position could not be read. `permission`: foreground access is missing; `services-disabled`:
 * location is switched off on the device; `timeout`: no fix in time; `unavailable`: anything else.
 */
export type LocationFailure = 'permission' | 'services-disabled' | 'timeout' | 'unavailable';

export class LocationError extends Error {
  readonly reason: LocationFailure;

  constructor(reason: LocationFailure) {
    super(`LOCATION_${reason}`);
    this.name = 'LocationError';
    this.reason = reason;
  }
}

/** Foreground location only (MAP-8): a permission helper plus a one-shot position read. */
export interface LocationService {
  permission: PermissionHelper;
  /** Reads one fresh position. Rejects with a `LocationError`. */
  getPosition: () => Promise<DevicePosition>;
}
