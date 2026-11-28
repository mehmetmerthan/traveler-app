import { useCallback, useRef } from 'react';

/**
 * Runs an async task unless one started by the same hook is still running, so a double tap
 * never sends a request twice. Resolves `undefined` when the call was ignored.
 */
export function useSingleFlight() {
  const running = useRef(false);
  return useCallback(async <T>(task: () => Promise<T>): Promise<T | undefined> => {
    if (running.current) return undefined;
    running.current = true;
    try {
      return await task();
    } finally {
      running.current = false;
    }
  }, []);
}
