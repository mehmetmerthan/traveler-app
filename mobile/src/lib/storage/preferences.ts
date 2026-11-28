import AsyncStorage from '@react-native-async-storage/async-storage';

/**
 * Non-sensitive preferences that must survive restarts and be readable before sign-in (D-031).
 * Tokens never go here (see `TokenStore`).
 */
export interface PreferenceStore {
  get: (key: string) => Promise<string | null>;
  set: (key: string, value: string) => Promise<void>;
}

/** AsyncStorage-backed preferences. Failures are swallowed: a preference is a convenience. */
export function createAsyncPreferenceStore(): PreferenceStore {
  return {
    get: (key) => AsyncStorage.getItem(key).catch(() => null),
    set: (key, value) => AsyncStorage.setItem(key, value).catch(() => undefined),
  };
}

export function createMemoryPreferenceStore(initial: Record<string, string> = {}): PreferenceStore {
  const values = new Map(Object.entries(initial));
  return {
    get: (key) => Promise.resolve(values.get(key) ?? null),
    set: (key, value) => {
      values.set(key, value);
      return Promise.resolve();
    },
  };
}
