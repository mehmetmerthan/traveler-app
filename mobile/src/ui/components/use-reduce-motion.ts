import { useEffect, useState } from 'react';
import { AccessibilityInfo } from 'react-native';

/**
 * The system "reduce motion" setting (DESIGN_SYSTEM section 7.5): `null` until the platform
 * answered, then `true` or `false`. Choreographies that must not flash a motion effect first
 * wait for the answer; most components use `useReduceMotion`.
 */
export function useReduceMotionState(): boolean | null {
  const [reduce, setReduce] = useState<boolean | null>(null);

  useEffect(() => {
    let active = true;
    AccessibilityInfo.isReduceMotionEnabled()
      .then((enabled) => {
        if (active) setReduce(enabled);
      })
      .catch(() => {
        if (active) setReduce((current) => current ?? false);
      });
    const subscription = AccessibilityInfo.addEventListener('reduceMotionChanged', setReduce);
    return () => {
      active = false;
      subscription.remove();
    };
  }, []);

  return reduce;
}

/** True when the system "reduce motion" setting is on (DESIGN_SYSTEM section 7.5). */
export function useReduceMotion(): boolean {
  return useReduceMotionState() === true;
}
