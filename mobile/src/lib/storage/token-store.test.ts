import * as SecureStore from 'expo-secure-store';

import {
  accessTokenKey,
  createMemoryTokenStore,
  createSecureTokenStore,
  refreshTokenKey,
} from './token-store';

jest.mock('expo-secure-store', () => {
  const data = new Map<string, string>();
  return {
    AFTER_FIRST_UNLOCK_THIS_DEVICE_ONLY: 'afterFirstUnlockThisDeviceOnly',
    getItemAsync: jest.fn((key: string) => Promise.resolve(data.get(key) ?? null)),
    setItemAsync: jest.fn((key: string, value: string) => {
      data.set(key, value);
      return Promise.resolve();
    }),
    deleteItemAsync: jest.fn((key: string) => {
      data.delete(key);
      return Promise.resolve();
    }),
  };
});

describe('secure token store', () => {
  it('stores both tokens in the secure store under their keys and clears them', async () => {
    const store = createSecureTokenStore();
    expect(await store.getAccessToken()).toBeNull();

    await store.setTokens({ accessToken: 'a1', refreshToken: 'r1' });
    expect(await store.getAccessToken()).toBe('a1');
    expect(await store.getRefreshToken()).toBe('r1');
    expect(SecureStore.setItemAsync).toHaveBeenCalledWith(
      accessTokenKey,
      'a1',
      expect.objectContaining({ keychainAccessible: 'afterFirstUnlockThisDeviceOnly' }),
    );
    expect(SecureStore.setItemAsync).toHaveBeenCalledWith(refreshTokenKey, 'r1', expect.anything());

    await store.clear();
    expect(await store.getAccessToken()).toBeNull();
    expect(await store.getRefreshToken()).toBeNull();
  });
});

describe('memory token store', () => {
  it('behaves like the secure one', async () => {
    const store = createMemoryTokenStore();
    expect(await store.getRefreshToken()).toBeNull();
    await store.setTokens({ accessToken: 'a', refreshToken: 'r' });
    expect(await store.getAccessToken()).toBe('a');
    await store.clear();
    expect(await store.getAccessToken()).toBeNull();
  });
});
