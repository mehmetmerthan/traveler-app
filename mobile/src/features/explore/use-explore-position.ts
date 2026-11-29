import { useCallback, useMemo } from 'react';

import { useDevicePosition } from '@/features/checkin/use-device-position';
import { useLocationService, type LocationFailure } from '@/lib/location';
import { usePermission, type PermissionState } from '@/lib/permissions';

/** The position as an API input: coordinates only (the server needs nothing else here). */
export type ExplorePositionInput = { latitude: number; longitude: number };

export type ExploreLocation =
  /** The permission has not been read yet (no dialog is ever shown for this). */
  | { status: 'checking' }
  /** No access: the screen works without a position and offers to turn nearby on. */
  | { status: 'off'; permission: Exclude<PermissionState, 'granted'> }
  /** Access is granted and the position is being read. */
  | { status: 'locating' }
  | { status: 'ready'; position: ExplorePositionInput }
  /** Access is granted but no position could be read. */
  | { status: 'failed'; failure: LocationFailure };

/**
 * The device position for Explore, without ever asking for it on its own: the permission is only
 * read (no dialog). The position is read when access is already granted; otherwise `enable()`
 * is what the user's own tap calls to show the system dialog.
 */
export function useExploreLocation() {
  const location = useLocationService();
  const permission = usePermission(location.permission);
  const granted = permission.state === 'granted';
  const device = useDevicePosition(granted);
  const { state: deviceState } = device;
  const latitude = deviceState.status === 'ready' ? deviceState.position.latitude : null;
  const longitude = deviceState.status === 'ready' ? deviceState.position.longitude : null;
  const position = useMemo<ExplorePositionInput | null>(
    () => (latitude !== null && longitude !== null ? { latitude, longitude } : null),
    [latitude, longitude],
  );

  let state: ExploreLocation;
  if (permission.state === null) state = { status: 'checking' };
  else if (permission.state !== 'granted') state = { status: 'off', permission: permission.state };
  else if (position) state = { status: 'ready', position };
  else if (deviceState.status === 'failed')
    state = { status: 'failed', failure: deviceState.failure };
  else state = { status: 'locating' };

  const { refresh } = device;
  return {
    state,
    /** Shows the system dialog (the user asked for nearby places). */
    enable: permission.request,
    enabling: permission.requesting,
    /** Reads the position again after a failure. */
    retry: useCallback(() => void refresh(false), [refresh]),
    /** Reads the position again, keeping the current one meanwhile (pull to refresh). */
    refresh,
  };
}
