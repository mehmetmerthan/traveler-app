import { usePreventRemove } from 'expo-router';
import { useCallback, useRef, useState } from 'react';

/**
 * Unsaved-changes guard: while `dirty`, leaving the screen (header back, swipe, hardware back,
 * a modal's close button) is held and `confirmOpen` becomes true. `discard()` lets the held
 * navigation continue, `stay()` cancels it, and `allowLeave()` lets the next navigation through
 * without asking (call it right before leaving after a successful save).
 *
 * Built on `usePreventRemove`, the removal guard of the Expo Router SDK this app uses (the
 * older `beforeRemove` event no longer exists there).
 */
export function useLeaveGuard(dirty: boolean) {
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [allowed, setAllowed] = useState(false);
  const held = useRef<(() => void) | null>(null);

  const disablePrevention = usePreventRemove(dirty && !allowed, ({ repeat }) => {
    held.current = repeat;
    setConfirmOpen(true);
  });

  const allowLeave = useCallback(() => {
    // Synchronous for the navigation that follows at once; the state keeps the hook in sync.
    disablePrevention();
    setAllowed(true);
  }, [disablePrevention]);

  const discard = useCallback(() => {
    setConfirmOpen(false);
    setAllowed(true);
    held.current?.();
    held.current = null;
  }, []);

  const stay = useCallback(() => {
    held.current = null;
    setConfirmOpen(false);
  }, []);

  return { confirmOpen, discard, stay, allowLeave };
}
