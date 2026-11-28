import * as SecureStore from 'expo-secure-store';

/** The pair of tokens the API issues at sign-in and rotates on every refresh. */
export type AuthTokens = { accessToken: string; refreshToken: string };

/**
 * Where the session tokens live (TECH-1, TECH-2). Tokens never go to AsyncStorage or any other
 * plain store: production uses `createSecureTokenStore`, tests use `createMemoryTokenStore`.
 */
export interface TokenStore {
  getAccessToken: () => Promise<string | null>;
  getRefreshToken: () => Promise<string | null>;
  /** Replaces both tokens together so a refresh never leaves a mismatched pair. */
  setTokens: (tokens: AuthTokens) => Promise<void>;
  clear: () => Promise<void>;
}

/** Keys allowed by expo-secure-store: alphanumerics, ".", "-" and "_". */
export const accessTokenKey = 'gezgin.accessToken';
export const refreshTokenKey = 'gezgin.refreshToken';

/** Secure-store backed implementation (Keychain on iOS, Keystore-encrypted storage on Android). */
export function createSecureTokenStore(): TokenStore {
  const options: SecureStore.SecureStoreOptions = {
    keychainAccessible: SecureStore.AFTER_FIRST_UNLOCK_THIS_DEVICE_ONLY,
  };
  return {
    getAccessToken: () => SecureStore.getItemAsync(accessTokenKey, options),
    getRefreshToken: () => SecureStore.getItemAsync(refreshTokenKey, options),
    setTokens: async ({ accessToken, refreshToken }) => {
      await SecureStore.setItemAsync(accessTokenKey, accessToken, options);
      await SecureStore.setItemAsync(refreshTokenKey, refreshToken, options);
    },
    clear: async () => {
      await SecureStore.deleteItemAsync(accessTokenKey, options);
      await SecureStore.deleteItemAsync(refreshTokenKey, options);
    },
  };
}

/** In-memory implementation for tests. */
export function createMemoryTokenStore(initial?: AuthTokens): TokenStore {
  let tokens: AuthTokens | null = initial ?? null;
  return {
    getAccessToken: () => Promise.resolve(tokens?.accessToken ?? null),
    getRefreshToken: () => Promise.resolve(tokens?.refreshToken ?? null),
    setTokens: (next) => {
      tokens = { ...next };
      return Promise.resolve();
    },
    clear: () => {
      tokens = null;
      return Promise.resolve();
    },
  };
}
