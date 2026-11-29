import { useEffect, useState } from 'react';

import { countUpMs, countUpTickMs } from './result-settings';

const frames = Math.ceil(countUpMs / countUpTickMs);

/**
 * Counts from 0 up to `target` with an ease-out, in whole numbers, ending on exactly `target`.
 * `run` is `true` to animate, `false` to show the target at once (reduce motion, a replay) and
 * `null` while the system setting is still unknown; the caller keeps the number hidden then.
 * The value only ever interpolates the server's number for display; it is never used elsewhere.
 */
export function useCountUp(target: number, run: boolean | null): number {
  const [frame, setFrame] = useState(0);

  useEffect(() => {
    if (run !== true) return;
    let current = 0;
    const timer = setInterval(() => {
      current += 1;
      setFrame(current);
      if (current >= frames) clearInterval(timer);
    }, countUpTickMs);
    return () => clearInterval(timer);
  }, [run, target]);

  if (run === false || frame >= frames) return target;
  const progress = frame / frames;
  return Math.round(target * (1 - (1 - progress) ** 3));
}
