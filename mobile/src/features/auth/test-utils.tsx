import { render } from '@testing-library/react-native';
import type { ReactElement } from 'react';

import { createApolloClient } from '@/lib/apollo';
import type { ApiRuntime } from '@/lib/api';
import { initI18n } from '@/lib/i18n';
import {
  createMemoryTokenStore,
  type AuthTokens,
  type TokenStore,
} from '@/lib/storage/token-store';
import { ToastProvider, ThemeProvider } from '@/ui';

import { AuthProvider } from './auth-provider';
import { createAuthService, type AuthClient } from './auth-service';
import { useCooldownStore } from './cooldown-store';
import { useSessionStore } from './session-store';

initI18n('en');

/** Id used for signed-in sessions in tests. */
export const testUserId = 'user-1';

export const testAccount = {
  id: testUserId,
  email: 'ada@example.com',
  username: 'ada',
  role: 'USER',
  emailVerified: true,
  firstName: 'Ada',
  lastName: 'Lovelace',
  language: 'TR',
  createdAt: '2026-01-01T00:00:00Z',
};

export const testAuthPayload = {
  accessToken: 'access-1',
  accessTokenExpiresAt: '2026-01-01T00:15:00Z',
  refreshToken: 'refresh-1',
  refreshTokenExpiresAt: '2026-02-01T00:00:00Z',
  account: testAccount,
};

/** A runtime for tests that render the whole app: real Apollo client, in-memory tokens. */
export function createTestRuntime({
  hang = false,
  client,
}: { hang?: boolean; client?: ApiRuntime['client'] } = {}): ApiRuntime {
  const memory = createMemoryTokenStore();
  const tokenStore: TokenStore = hang
    ? { ...memory, getAccessToken: () => new Promise(() => undefined) }
    : memory;
  return {
    client: client ?? createApolloClient(),
    tokenStore,
    authSession: {
      getAccessToken: () => Promise.resolve(null),
      refresh: () => Promise.resolve(null),
    },
    authFetch: () => Promise.reject(new Error('not used in tests')),
    restBaseUrl: 'http://localhost',
  } as ApiRuntime;
}

export type MockAuthClient = {
  mutate: jest.Mock;
  query: jest.Mock;
  clearStore: jest.Mock;
};

export function createMockClient(): MockAuthClient {
  return {
    mutate: jest.fn(),
    query: jest.fn(),
    clearStore: jest.fn(() => Promise.resolve([])),
  };
}

/** Resets the global auth state the screens read (session store, countdowns). */
export function resetAuthState() {
  useSessionStore.setState({ status: 'signedOut', userId: null });
  useCooldownStore.getState().reset();
}

/**
 * Renders an auth screen with a service built on a mocked client and an in-memory token store.
 * `onSignedIn` and `onSignedOut` default to the real session store.
 */
export async function renderAuth(
  ui: ReactElement,
  { tokens, client = createMockClient() }: { tokens?: AuthTokens; client?: MockAuthClient } = {},
) {
  const tokenStore = createMemoryTokenStore(tokens);
  const service = createAuthService({
    client: client as unknown as AuthClient,
    tokenStore,
    onSignedIn: (id) => useSessionStore.getState().signIn(id),
    onSignedOut: () => useSessionStore.getState().signOut(),
  });
  const utils = await render(
    <ThemeProvider>
      <ToastProvider>
        <AuthProvider service={service}>{ui}</AuthProvider>
      </ToastProvider>
    </ThemeProvider>,
  );
  return { ...utils, client, tokenStore, service };
}
