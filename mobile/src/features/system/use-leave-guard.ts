import { useNavigation } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';

/** The part of the navigation object the guard uses (`beforeRemove`). */
type LeaveGuardNavigation = {
  addListener: (
    type: 'beforeRemove',
    listener: (event: { preventDefault: () => void; data: { action: unknown } }) => void,
  ) => () => void;
  dispatch: (action: never) => void;
};

/**
 * Unsaved-changes guard: while `dirty`, leaving the screen (header back, swipe, hardware back)
 * is held and `confirmOpen` becomes true. `discard()` lets the held navigation continue,
 * `stay()` cancels it, and `allowLeave()` lets the next navigation through without asking (call
 * it right before leaving after a successful save).
 */
export function useLeaveGuard(dirty: boolean) {
  const navigation = useNavigation() as unknown as LeaveGuardNavigation;
  const [confirmOpen, setConfirmOpen] = useState(false);
  const dirtyRef = useRef(dirty);
  const allowed = useRef(false);
  const held = useRef<unknown>(null);

  useEffect(() => {
    dirtyRef.current = dirty;
  }, [dirty]);

  useEffect(
    () =>
      navigation.addListener('beforeRemove', (event) => {
        if (allowed.current || !dirtyRef.current) return;
        event.preventDefault();
        held.current = event.data.action;
        setConfirmOpen(true);
      }),
    [navigation],
  );

  const allowLeave = useCallback(() => {
    allowed.current = true;
  }, []);

  const discard = useCallback(() => {
    setConfirmOpen(false);
    allowed.current = true;
    if (held.current) navigation.dispatch(held.current as never);
  }, [navigation]);

  const stay = useCallback(() => setConfirmOpen(false), []);

  return { confirmOpen, discard, stay, allowLeave };
}
