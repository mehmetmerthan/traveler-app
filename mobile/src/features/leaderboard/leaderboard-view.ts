import { useCallback, useEffect, useState } from 'react';

import { useSession } from '@/features/auth/session-store';
import type { LeaderboardAudience, LeaderboardPeriod } from '@/graphql/graphql';
import { createAsyncPreferenceStore, type PreferenceStore } from '@/lib/storage/preferences';

/** One of the four views of BR-10.1. */
export type LeaderboardView = { audience: LeaderboardAudience; period: LeaderboardPeriod };

/** What the tab shows the first time: everybody, this month. */
export const defaultLeaderboardView: LeaderboardView = {
  audience: 'GLOBAL',
  period: 'THIS_MONTH',
};

/** Preference key of the last chosen view of one signed-in user on this device (D-031). */
export function leaderboardViewKey(userId: string): string {
  return `gezgin.leaderboardView.${userId}`;
}

const audiences: readonly LeaderboardAudience[] = ['GLOBAL', 'FRIENDS'];
const periods: readonly LeaderboardPeriod[] = ['THIS_MONTH', 'ALL_TIME'];

/** The stored view, defensively: anything that is not one of the four views reads as the default. */
export function parseLeaderboardView(raw: string | null): LeaderboardView {
  if (!raw) return defaultLeaderboardView;
  try {
    const value = JSON.parse(raw) as Partial<LeaderboardView> | null;
    const audience = audiences.find((entry) => entry === value?.audience);
    const period = periods.find((entry) => entry === value?.period);
    return audience && period ? { audience, period } : defaultLeaderboardView;
  } catch {
    return defaultLeaderboardView;
  }
}

const defaultStore = createAsyncPreferenceStore();

/**
 * The audience and period the viewer last chose, kept on this device only and per user. `ready`
 * turns true once the stored choice has been read, so the screen asks the server once, for the
 * right view, instead of flashing the default first.
 */
export function useLeaderboardView(store: PreferenceStore = defaultStore) {
  const { userId } = useSession();
  const key = userId ? leaderboardViewKey(userId) : null;
  const [state, setState] = useState<{ key: string | null; view: LeaderboardView }>({
    key: null,
    view: defaultLeaderboardView,
  });
  const ready = key === null || state.key === key;

  useEffect(() => {
    if (!key) return undefined;
    let active = true;
    void store.get(key).then((raw) => {
      if (active) setState({ key, view: parseLeaderboardView(raw) });
    });
    return () => {
      active = false;
    };
  }, [key, store]);

  const setView = useCallback(
    (next: Partial<LeaderboardView>) => {
      setState((current) => {
        const view = { ...current.view, ...next };
        if (key) void store.set(key, JSON.stringify(view));
        return { key: current.key ?? key, view };
      });
    },
    [key, store],
  );

  return { view: ready ? state.view : defaultLeaderboardView, ready, setView };
}
