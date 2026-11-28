import { ApolloClient, ApolloLink, InMemoryCache } from '@apollo/client';
import { Observable } from 'rxjs';

import { AppError } from '@/lib/api';
import { createAuthLink } from '@/lib/api/auth-link';
import { createAuthSession, type TokenRefresher } from '@/lib/api/auth-session';
import { createMemoryTokenStore } from '@/lib/storage/token-store';

import { createRefresher } from './api-runtime';
import { createRestoredSession } from './session-source';
import { restoreSession, useSessionStore } from './session-store';
import { testAccount, testAuthPayload } from './test-utils';

type RefresherClient = Parameters<typeof createRefresher>[0];

beforeEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

/** A fake server behind the real auth link: `me` answers only for the valid bearer tokens. */
function serverSetup(options: {
  validTokens: string[];
  refresher: TokenRefresher;
  tokens?: { accessToken: string; refreshToken: string };
  offline?: boolean;
}) {
  const tokenStore = createMemoryTokenStore(options.tokens);
  const onSignedOut = jest.fn(() => useSessionStore.getState().signOut());
  const session = createAuthSession({ tokenStore, refresher: options.refresher, onSignedOut });
  const terminating = new ApolloLink(
    (operation) =>
      new Observable((subscriber) => {
        if (options.offline) {
          subscriber.error(new TypeError('Network request failed'));
          return;
        }
        const header = (operation.getContext().headers as Record<string, string> | undefined)
          ?.authorization;
        const token = header?.replace('Bearer ', '');
        setTimeout(() => {
          if (token && options.validTokens.includes(token)) {
            subscriber.next({ data: { me: { __typename: 'Account', ...testAccount } } });
          } else {
            subscriber.next({
              data: null,
              errors: [{ message: 'x', extensions: { code: 'UNAUTHENTICATED' } }],
            });
          }
          subscriber.complete();
        }, 0);
      }),
  );
  const client = new ApolloClient({
    link: ApolloLink.from([createAuthLink(session), terminating]),
    cache: new InMemoryCache(),
  });
  return { tokenStore, onSignedOut, source: createRestoredSession({ tokenStore, client }) };
}

describe('session restore', () => {
  it('is signed out when no tokens are stored, without asking the server', async () => {
    const { source } = serverSetup({ validTokens: [], refresher: jest.fn() });
    await expect(source.restore()).resolves.toEqual({ status: 'signedOut' });
  });

  it('survives an app restart: stored tokens plus me sign the user in', async () => {
    const { source, tokenStore } = serverSetup({
      validTokens: ['access-1'],
      refresher: jest.fn(),
      tokens: { accessToken: 'access-1', refreshToken: 'refresh-1' },
    });
    await restoreSession(source);
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'user-1' });
    expect(await tokenStore.getRefreshToken()).toBe('refresh-1');
  });

  it('refreshes once when the stored access token has expired, then signs in', async () => {
    const refresher = jest.fn(() =>
      Promise.resolve({ accessToken: 'access-2', refreshToken: 'refresh-2' }),
    );
    const { source, tokenStore } = serverSetup({
      validTokens: ['access-2'],
      refresher,
      tokens: { accessToken: 'expired', refreshToken: 'refresh-1' },
    });
    await restoreSession(source);
    expect(refresher).toHaveBeenCalledTimes(1);
    expect(refresher).toHaveBeenCalledWith('refresh-1');
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'user-1' });
    expect(await tokenStore.getAccessToken()).toBe('access-2');
    expect(await tokenStore.getRefreshToken()).toBe('refresh-2');
  });

  it('is signed out and clears the tokens when the server rejects the refresh', async () => {
    const refresher = jest.fn(() => Promise.reject(new AppError('UNAUTHENTICATED')));
    const { source, tokenStore } = serverSetup({
      validTokens: [],
      refresher,
      tokens: { accessToken: 'expired', refreshToken: 'revoked' },
    });
    await restoreSession(source);
    expect(useSessionStore.getState().status).toBe('signedOut');
    expect(await tokenStore.getAccessToken()).toBeNull();
    expect(await tokenStore.getRefreshToken()).toBeNull();
  });

  it('keeps the tokens and reports unreachable when the network is down', async () => {
    const { source, tokenStore } = serverSetup({
      validTokens: [],
      refresher: jest.fn(),
      offline: true,
      tokens: { accessToken: 'access-1', refreshToken: 'refresh-1' },
    });
    await restoreSession(source);
    expect(useSessionStore.getState()).toMatchObject({ status: 'unreachable', userId: null });
    expect(await tokenStore.getAccessToken()).toBe('access-1');
    expect(await tokenStore.getRefreshToken()).toBe('refresh-1');
  });

  it('a retry after the network returns signs in', async () => {
    const tokens = { accessToken: 'access-1', refreshToken: 'refresh-1' };
    const down = serverSetup({ validTokens: [], refresher: jest.fn(), offline: true, tokens });
    await restoreSession(down.source);
    expect(useSessionStore.getState().status).toBe('unreachable');
    const up = serverSetup({ validTokens: ['access-1'], refresher: jest.fn(), tokens });
    await restoreSession(up.source);
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'user-1' });
  });
});

describe('refresher', () => {
  it('calls refreshSession with the refresh token and returns the rotated pair', async () => {
    const client = {
      mutate: jest.fn(() => Promise.resolve({ data: { refreshSession: testAuthPayload } })),
    };
    const refresh = createRefresher(client as unknown as RefresherClient);
    await expect(refresh('old-refresh')).resolves.toEqual({
      accessToken: 'access-1',
      refreshToken: 'refresh-1',
    });
    expect(client.mutate).toHaveBeenCalledWith(
      expect.objectContaining({ variables: { input: { refreshToken: 'old-refresh' } } }),
    );
  });

  it('rejects when the server refuses the token', async () => {
    const client = { mutate: jest.fn(() => Promise.reject(new AppError('UNAUTHENTICATED'))) };
    await expect(createRefresher(client as unknown as RefresherClient)('x')).rejects.toMatchObject({
      code: 'UNAUTHENTICATED',
    });
  });
});
