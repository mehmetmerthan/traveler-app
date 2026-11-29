import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, cleanup, renderHook, waitFor } from '@testing-library/react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { createMemoryPreferenceStore } from '@/lib/storage/preferences';

import { addRecentSearch, parseRecentSearches, useRecentSearches } from './recent-searches';
import { recentSearchesKey, searchSettings } from './search-settings';

describe('addRecentSearch', () => {
  it('puts the newest search first and trims it', () => {
    expect(addRecentSearch(['a'], '  galata ')).toEqual(['galata', 'a']);
  });

  it('moves a repeat to the front instead of listing it twice, ignoring case and accents', () => {
    expect(addRecentSearch(['ayşe', 'izmir', 'galata'], 'AYSE')).toEqual([
      'AYSE',
      'izmir',
      'galata',
    ]);
    expect(addRecentSearch(['ISPARTA', 'izmir'], 'ısparta')).toEqual(['ısparta', 'izmir']);
  });

  it('ignores empty text', () => {
    expect(addRecentSearch(['a'], '   ')).toEqual(['a']);
  });

  it('keeps the list bounded, dropping the oldest', () => {
    const full = Array.from({ length: searchSettings.recentLimit }, (_, index) => `s${index}`);
    const next = addRecentSearch(full, 'new');
    expect(next).toHaveLength(searchSettings.recentLimit);
    expect(next[0]).toBe('new');
    expect(next).not.toContain(`s${searchSettings.recentLimit - 1}`);
    expect(addRecentSearch(['a', 'b', 'c'], 'd', 2)).toEqual(['d', 'a']);
  });
});

describe('parseRecentSearches', () => {
  it('reads a stored list and survives damaged data', () => {
    expect(parseRecentSearches('["a","b"]')).toEqual(['a', 'b']);
    expect(parseRecentSearches(null)).toEqual([]);
    expect(parseRecentSearches('not json')).toEqual([]);
    expect(parseRecentSearches('{"a":1}')).toEqual([]);
    expect(parseRecentSearches('["a",3,"  ","b"]')).toEqual(['a', 'b']);
  });
});

describe('useRecentSearches', () => {
  beforeEach(() => useSessionStore.setState({ status: 'signedIn', userId: 'user-1' }));
  afterEach(async () => {
    // Unmount first: a session change under a mounted hook would update it outside act.
    await cleanup();
    useSessionStore.setState({ status: 'loading', userId: null });
  });

  it('loads the stored list, adds, removes, clears and persists every change', async () => {
    const store = createMemoryPreferenceStore({
      [recentSearchesKey('user-1')]: JSON.stringify(['izmir']),
    });
    const { result } = await renderHook(() => useRecentSearches(store));
    await waitFor(() => expect(result.current.loaded).toBe(true));
    expect(result.current.recents).toEqual(['izmir']);

    await act(async () => {
      result.current.add('galata');
      result.current.add('Izmir');
    });
    expect(result.current.recents).toEqual(['Izmir', 'galata']);
    expect(await store.get(recentSearchesKey('user-1'))).toBe(JSON.stringify(['Izmir', 'galata']));

    await act(async () => result.current.remove('galata'));
    expect(result.current.recents).toEqual(['Izmir']);

    await act(async () => result.current.clear());
    expect(result.current.recents).toEqual([]);
    expect(await store.get(recentSearchesKey('user-1'))).toBe('[]');
  });

  it('keeps one list per user on the device', async () => {
    const store = createMemoryPreferenceStore({
      [recentSearchesKey('user-1')]: JSON.stringify(['mine']),
      [recentSearchesKey('user-2')]: JSON.stringify(['theirs']),
    });
    useSessionStore.setState({ status: 'signedIn', userId: 'user-2' });
    const { result } = await renderHook(() => useRecentSearches(store));
    await waitFor(() => expect(result.current.loaded).toBe(true));
    expect(result.current.recents).toEqual(['theirs']);
  });

  it('works with the AsyncStorage-backed store of the app', async () => {
    await AsyncStorage.clear();
    const first = await renderHook(() => useRecentSearches());
    await waitFor(() => expect(first.result.current.loaded).toBe(true));
    await act(async () => first.result.current.add('kapadokya'));
    await first.unmount();

    const second = await renderHook(() => useRecentSearches());
    await waitFor(() => expect(second.result.current.recents).toEqual(['kapadokya']));
  });
});
