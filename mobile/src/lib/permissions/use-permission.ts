import { useCallback, useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';

import type { PermissionHelper, PermissionState } from './permissions';

export type PermissionHandle = {
  /** `null` until the first read finished. */
  state: PermissionState | null;
  /** Shows the system dialog (when possible) and updates `state`. */
  request: () => Promise<PermissionState>;
  /** Re-reads the state without a dialog. */
  refresh: () => Promise<void>;
  /** True while a request is waiting for the system dialog. */
  requesting: boolean;
};

/**
 * Tracks one permission. The state is re-read when the app returns to the foreground, so a user
 * who granted access in the system settings sees the screen unlock without any extra tap.
 */
export function usePermission(helper: PermissionHelper): PermissionHandle {
  const [state, setState] = useState<PermissionState | null>(null);
  const [requesting, setRequesting] = useState(false);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const refresh = useCallback(async () => {
    try {
      const next = await helper.get();
      if (mounted.current) setState(next);
    } catch {
      if (mounted.current) setState('undetermined');
    }
  }, [helper]);

  const request = useCallback(async () => {
    setRequesting(true);
    try {
      const next = await helper.request();
      if (mounted.current) setState(next);
      return next;
    } catch {
      if (mounted.current) setState('denied');
      return 'denied' as const;
    } finally {
      if (mounted.current) setRequesting(false);
    }
  }, [helper]);

  useEffect(() => {
    const read = () =>
      helper.get().then(
        (next) => mounted.current && setState(next),
        () => mounted.current && setState('undetermined'),
      );
    void read();
    const subscription = AppState.addEventListener('change', (next) => {
      if (next === 'active') void read();
    });
    return () => subscription.remove();
  }, [helper]);

  return { state, request, refresh, requesting };
}
