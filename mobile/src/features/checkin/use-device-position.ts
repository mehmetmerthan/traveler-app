import { useCallback, useEffect, useRef, useState } from 'react';

import {
  LocationError,
  useLocationService,
  type DevicePosition,
  type LocationFailure,
} from '@/lib/location';

export type DevicePositionState =
  | { status: 'loading' }
  | { status: 'ready'; position: DevicePosition }
  | { status: 'failed'; failure: LocationFailure };

/**
 * Reads the device position once when `enabled` turns true, and again on `refresh()`. A refresh
 * keeps showing the last position while it runs, so the list never flashes empty.
 */
export function useDevicePosition(enabled: boolean) {
  const location = useLocationService();
  const [state, setState] = useState<DevicePositionState>({ status: 'loading' });
  const [refreshing, setRefreshing] = useState(false);
  const latest = useRef(0);

  /** One read; only the newest read may change the state. */
  const fetchPosition = useCallback(() => {
    const attempt = ++latest.current;
    const isLatest = () => attempt === latest.current;
    return location.getPosition().then(
      (position) => {
        if (!isLatest()) return;
        setState({ status: 'ready', position });
        setRefreshing(false);
      },
      (error: unknown) => {
        if (!isLatest()) return;
        setState({
          status: 'failed',
          failure: error instanceof LocationError ? error.reason : 'unavailable',
        });
        setRefreshing(false);
      },
    );
  }, [location]);

  useEffect(() => {
    if (!enabled) return undefined;
    void fetchPosition();
    return () => {
      latest.current += 1;
    };
  }, [enabled, fetchPosition]);

  return {
    state,
    refreshing,
    /** Reads again. `keepCurrent` keeps the shown position while waiting (pull to refresh). */
    refresh: useCallback(
      (keepCurrent = true) => {
        if (keepCurrent) setRefreshing(true);
        else setState({ status: 'loading' });
        return fetchPosition();
      },
      [fetchPosition],
    ),
  };
}
