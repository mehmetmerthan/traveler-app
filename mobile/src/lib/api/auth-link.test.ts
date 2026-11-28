import { ApolloClient, ApolloLink, InMemoryCache } from '@apollo/client';
import { waitFor } from '@testing-library/react-native';
import { parse } from 'graphql';
import { Observable } from 'rxjs';

import { createMemoryTokenStore } from '../storage/token-store';
import { createAuthSession, type TokenRefresher } from './auth-session';
import { createAuthLink } from './auth-link';
import { normalizeError } from './errors';

// Parsed (not tagged) on purpose: code generation validates every `gql` document in src against
// the schema, and this probe is only a transport-level test.
const query = parse('query AuthLinkProbe { ping }');

type Seen = { authorization: string | undefined };

/**
 * A fake server: answers UNAUTHENTICATED unless the bearer token is in `validTokens`.
 * Records the Authorization header of every request.
 */
function setup(options: {
  validTokens: string[];
  refresher: TokenRefresher;
  tokens?: { accessToken: string; refreshToken: string } | null;
}) {
  const tokenStore = createMemoryTokenStore(
    options.tokens === null
      ? undefined
      : (options.tokens ?? { accessToken: 'old', refreshToken: 'r1' }),
  );
  const onSignedOut = jest.fn();
  const session = createAuthSession({
    tokenStore,
    refresher: options.refresher,
    onSignedOut,
  });
  const seen: Seen[] = [];
  const terminating = new ApolloLink(
    (operation) =>
      new Observable((subscriber) => {
        const authorization = (operation.getContext().headers as Record<string, string> | undefined)
          ?.authorization;
        seen.push({ authorization });
        const token = authorization?.replace('Bearer ', '');
        // Resolve asynchronously like a network round trip.
        setTimeout(() => {
          if (token && options.validTokens.includes(token)) {
            subscriber.next({ data: { ping: 'pong' } });
          } else {
            subscriber.next({
              data: null,
              errors: [{ message: 'nope', extensions: { code: 'UNAUTHENTICATED' } }],
            });
          }
          subscriber.complete();
        }, 0);
      }),
  );
  const client = new ApolloClient({
    link: ApolloLink.from([createAuthLink(session), terminating]),
    cache: new InMemoryCache(),
    // Concurrent identical queries must each reach the link in the concurrency test.
    queryDeduplication: false,
  });
  return { client, tokenStore, onSignedOut, seen };
}

describe('auth link', () => {
  it('attaches the bearer token when one exists', async () => {
    const refresher = jest.fn();
    const { client, seen } = setup({ validTokens: ['old'], refresher });
    const result = await client.query({ query, fetchPolicy: 'network-only' });
    expect(result.data).toEqual({ ping: 'pong' });
    expect(seen).toEqual([{ authorization: 'Bearer old' }]);
    expect(refresher).not.toHaveBeenCalled();
  });

  it('sends no Authorization header without a token', async () => {
    const { client, seen } = setup({ validTokens: [], refresher: jest.fn(), tokens: null });
    await client.query({ query, fetchPolicy: 'network-only', errorPolicy: 'all' });
    expect(seen).toEqual([{ authorization: undefined }]);
  });

  it('refreshes once on UNAUTHENTICATED, stores the new tokens and replays the operation', async () => {
    const refresher = jest
      .fn<ReturnType<TokenRefresher>, Parameters<TokenRefresher>>()
      .mockResolvedValue({ accessToken: 'new', refreshToken: 'r2' });
    const { client, tokenStore, seen, onSignedOut } = setup({ validTokens: ['new'], refresher });

    const result = await client.query({ query, fetchPolicy: 'network-only' });

    expect(result.data).toEqual({ ping: 'pong' });
    expect(refresher).toHaveBeenCalledTimes(1);
    expect(refresher).toHaveBeenCalledWith('r1');
    expect(seen.map((s) => s.authorization)).toEqual(['Bearer old', 'Bearer new']);
    expect(await tokenStore.getAccessToken()).toBe('new');
    expect(await tokenStore.getRefreshToken()).toBe('r2');
    expect(onSignedOut).not.toHaveBeenCalled();
  });

  it('shares one refresh between concurrent failing requests', async () => {
    let release: (() => void) | undefined;
    const refresher = jest.fn<ReturnType<TokenRefresher>, Parameters<TokenRefresher>>(
      () =>
        new Promise((resolve) => {
          release = () => resolve({ accessToken: 'new', refreshToken: 'r2' });
        }),
    );
    const { client, seen } = setup({ validTokens: ['new'], refresher });

    const calls = [1, 2, 3].map((n) =>
      client.query({ query, fetchPolicy: 'network-only', context: { n } }),
    );
    // Let every request fail once and queue behind the refresh.
    await waitFor(() => expect(refresher).toHaveBeenCalledTimes(1));
    // Give the other requests the chance to (wrongly) start their own refresh before releasing.
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(refresher).toHaveBeenCalledTimes(1);
    release?.();
    const results = await Promise.all(calls);

    expect(results.every((r) => (r.data as { ping: string }).ping === 'pong')).toBe(true);
    expect(refresher).toHaveBeenCalledTimes(1);
    expect(seen.filter((s) => s.authorization === 'Bearer new')).toHaveLength(3);
  });

  it('a request that failed after the refresh finished replays without a second refresh', async () => {
    const refresher = jest
      .fn<ReturnType<TokenRefresher>, Parameters<TokenRefresher>>()
      .mockResolvedValue({ accessToken: 'new', refreshToken: 'r2' });
    const { client } = setup({ validTokens: ['new'], refresher });
    await client.query({ query, fetchPolicy: 'network-only' });
    // Simulates a stale in-flight request: it used the old token, the store already moved on.
    const session = createAuthSession({
      tokenStore: createMemoryTokenStore({ accessToken: 'new', refreshToken: 'r2' }),
      refresher,
      onSignedOut: jest.fn(),
    });
    await expect(session.refresh('old')).resolves.toBe('new');
    expect(refresher).toHaveBeenCalledTimes(1);
  });

  it('clears the tokens, signs out and fails with UNAUTHENTICATED when the refresh is rejected', async () => {
    const refresher = jest.fn().mockRejectedValue(new Error('rejected'));
    const { client, tokenStore, onSignedOut } = setup({ validTokens: [], refresher });

    const failure = await client.query({ query, fetchPolicy: 'network-only' }).catch((e) => e);

    expect(normalizeError(failure).code).toBe('UNAUTHENTICATED');
    expect(refresher).toHaveBeenCalledTimes(1);
    expect(onSignedOut).toHaveBeenCalledTimes(1);
    expect(await tokenStore.getAccessToken()).toBeNull();
    expect(await tokenStore.getRefreshToken()).toBeNull();
  });

  it('signs out without calling the refresher when there is no refresh token', async () => {
    const refresher = jest.fn();
    const { client, onSignedOut } = setup({ validTokens: [], refresher, tokens: null });
    const failure = await client.query({ query, fetchPolicy: 'network-only' }).catch((e) => e);
    expect(normalizeError(failure).code).toBe('UNAUTHENTICATED');
    expect(refresher).not.toHaveBeenCalled();
    expect(onSignedOut).toHaveBeenCalledTimes(1);
  });

  it('keeps the session when the refresh fails only because of the network', async () => {
    const refresher = jest.fn().mockRejectedValue(new TypeError('Network request failed'));
    const { client, tokenStore, onSignedOut } = setup({ validTokens: [], refresher });
    const failure = await client.query({ query, fetchPolicy: 'network-only' }).catch((e) => e);
    expect(normalizeError(failure).code).toBe('UNAUTHENTICATED');
    expect(onSignedOut).not.toHaveBeenCalled();
    expect(await tokenStore.getRefreshToken()).toBe('r1');
  });

  it('replays only once: a replay answered UNAUTHENTICATED is not refreshed again', async () => {
    const refresher = jest
      .fn<ReturnType<TokenRefresher>, Parameters<TokenRefresher>>()
      .mockResolvedValue({ accessToken: 'still-bad', refreshToken: 'r2' });
    const { client, seen } = setup({ validTokens: [], refresher });
    const failure = await client.query({ query, fetchPolicy: 'network-only' }).catch((e) => e);
    expect(normalizeError(failure).code).toBe('UNAUTHENTICATED');
    expect(refresher).toHaveBeenCalledTimes(1);
    expect(seen).toHaveLength(2);
  });
});
