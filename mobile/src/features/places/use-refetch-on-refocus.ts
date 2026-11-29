import { useFocusEffect } from 'expo-router';
import { useCallback, useEffect, useRef } from 'react';

/**
 * Runs `refetch` when the screen becomes focused again after another screen was on top of it (the
 * check-in flow, a check-in detail), so counts and lists reflect what happened meanwhile. The first
 * focus does nothing: the screen has just loaded.
 */
export function useRefetchOnRefocus(refetch: () => void) {
  const latest = useRef(refetch);
  const left = useRef(false);
  useEffect(() => {
    latest.current = refetch;
  }, [refetch]);

  useFocusEffect(
    useCallback(() => {
      if (left.current) {
        left.current = false;
        latest.current();
      }
      return () => {
        left.current = true;
      };
    }, []),
  );
}
