import { useEffect, useState } from 'react';

type Wait = { start: number; restartKey: unknown; left: number };

/**
 * Whole seconds left of a wait that started now; `0` when there is none or it is over. Pass
 * `null` for "no wait". A new `seconds` value (or a new `restartKey`) starts the wait again.
 */
export function useCountdown(seconds: number | null, restartKey?: unknown): number {
  const start = seconds !== null && seconds > 0 ? Math.ceil(seconds) : 0;
  const [wait, setWait] = useState<Wait>({ start, restartKey, left: start });

  // A new wait replaces the old one during render, so the first frame already shows the new count.
  let current = wait;
  if (wait.start !== start || wait.restartKey !== restartKey) {
    current = { start, restartKey, left: start };
    setWait(current);
  }

  useEffect(() => {
    if (start <= 0) return undefined;
    const timer = setInterval(() => {
      setWait((previous) => ({ ...previous, left: Math.max(0, previous.left - 1) }));
    }, 1000);
    return () => clearInterval(timer);
  }, [start, restartKey]);

  return current.left;
}
