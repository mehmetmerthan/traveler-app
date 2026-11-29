import { useCallback, useEffect, useRef, useState } from 'react';

import { useSession } from '@/features/auth/session-store';
import { createAsyncPreferenceStore, type PreferenceStore } from '@/lib/storage/preferences';
import { foldForSearch } from '@/lib/text/fold';

import { recentSearchesKey, searchSettings } from './search-settings';

/**
 * Puts a search text first in the list: trimmed, a repeat (same letters once folded, so "Ayşe"
 * and "ayse" are one) moves to the front instead of appearing twice, and the list stays bounded.
 */
export function addRecentSearch(
  list: readonly string[],
  text: string,
  limit: number = searchSettings.recentLimit,
): string[] {
  const trimmed = text.trim();
  if (trimmed.length === 0) return list.slice(0, limit);
  const folded = foldForSearch(trimmed);
  const others = list.filter((entry) => foldForSearch(entry) !== folded);
  return [trimmed, ...others].slice(0, limit);
}

/** The stored list, defensively: anything that is not a list of texts reads as empty. */
export function parseRecentSearches(raw: string | null): string[] {
  if (!raw) return [];
  try {
    const value: unknown = JSON.parse(raw);
    if (!Array.isArray(value)) return [];
    return value
      .filter((entry): entry is string => typeof entry === 'string' && entry.trim().length > 0)
      .slice(0, searchSettings.recentLimit);
  } catch {
    return [];
  }
}

const defaultStore = createAsyncPreferenceStore();

/**
 * The recent searches of the signed-in user, kept on the device only (D-031: not sensitive, never
 * sent anywhere). One list per user, so a second account on the phone does not see them.
 */
export function useRecentSearches(store: PreferenceStore = defaultStore) {
  const { userId } = useSession();
  const key = userId ? recentSearchesKey(userId) : null;
  // The list together with the key it was read for, so a change of user never shows another list.
  const [state, setState] = useState<{ key: string | null; recents: string[] }>({
    key: null,
    recents: [],
  });
  const loaded = key !== null && state.key === key;
  // The newest list, so two quick changes build on each other instead of on a stale render.
  const latest = useRef<string[]>([]);
  const loadedKey = useRef<string | null>(null);

  useEffect(() => {
    if (!key) return undefined;
    let active = true;
    void store.get(key).then((raw) => {
      if (!active) return;
      latest.current = parseRecentSearches(raw);
      loadedKey.current = key;
      setState({ key, recents: latest.current });
    });
    return () => {
      active = false;
    };
  }, [key, store]);

  const commit = useCallback(
    (next: string[]) => {
      // Nothing is changed before the stored list was read: that would overwrite it.
      if (!key || loadedKey.current !== key) return;
      latest.current = next;
      setState({ key, recents: next });
      void store.set(key, JSON.stringify(next));
    },
    [key, store],
  );

  return {
    recents: loaded ? state.recents : [],
    loaded,
    add: useCallback((text: string) => commit(addRecentSearch(latest.current, text)), [commit]),
    remove: useCallback(
      (text: string) => commit(latest.current.filter((entry) => entry !== text)),
      [commit],
    ),
    clear: useCallback(() => commit([]), [commit]),
  };
}
