import type { ApolloClient } from '@apollo/client';

import { normalizeError } from '@/lib/api';
import type { TokenStore } from '@/lib/storage/token-store';

import { MeDocument } from './auth-operations';

/**
 * What the app knows about the session when it starts. `unreachable` means tokens exist but the
 * server could not be asked: the tokens are kept and the user gets a retry screen instead of
 * being signed out (D-050 proposal).
 */
export type RestoredSession =
  { status: 'signedIn'; userId: string } | { status: 'signedOut' } | { status: 'unreachable' };

/** Where the session comes from: stored tokens plus the `me` query. */
export type SessionSource = {
  restore: () => Promise<RestoredSession>;
};

export type RestoredSessionOptions = {
  tokenStore: TokenStore;
  /** The authenticated client: it refreshes once when the stored access token has expired. */
  client: Pick<ApolloClient, 'query'>;
};

/**
 * Restores the session at startup. No tokens: signed out. Tokens: ask `me` through the auth
 * link. An expired access token is refreshed by the link; a rejected refresh clears the tokens
 * (the auth session does that) and answers signed out. A network failure never wipes tokens.
 */
export function createRestoredSession({
  tokenStore,
  client,
}: RestoredSessionOptions): SessionSource {
  return {
    async restore() {
      const [access, refresh] = await Promise.all([
        tokenStore.getAccessToken(),
        tokenStore.getRefreshToken(),
      ]);
      if (!access && !refresh) return { status: 'signedOut' };
      try {
        const result = await client.query({ query: MeDocument, fetchPolicy: 'network-only' });
        const id = result.data?.me.id;
        if (!id) return { status: 'unreachable' };
        return { status: 'signedIn', userId: id };
      } catch (error) {
        const { code } = normalizeError(error);
        if (code === 'UNAUTHENTICATED' || code === 'ACCOUNT_SUSPENDED') {
          await tokenStore.clear().catch(() => undefined);
          return { status: 'signedOut' };
        }
        // Offline, a server hiccup or anything unexpected says nothing about the session.
        return { status: 'unreachable' };
      }
    },
  };
}
