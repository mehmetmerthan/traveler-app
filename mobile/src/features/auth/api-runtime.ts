import type { ApolloClient } from '@apollo/client';

import { createApiRuntime, AppError, type ApiRuntime, type TokenRefresher } from '@/lib/api';
import { createApolloClient } from '@/lib/apollo';

import { RefreshSessionDocument } from './auth-operations';
import { useSessionStore } from './session-store';

/**
 * The token refresher: the `refreshSession` mutation sent through a client WITHOUT the auth
 * link (D-045), so a refresh can never trigger another refresh. Returns the rotated pair and
 * rejects when the server refuses the refresh token.
 */
export function createRefresher(client: Pick<ApolloClient, 'mutate'>): TokenRefresher {
  return async (refreshToken) => {
    const result = await client.mutate({
      mutation: RefreshSessionDocument,
      variables: { input: { refreshToken } },
    });
    const session = result.data?.refreshSession;
    if (!session) throw new AppError('UNKNOWN', {}, false);
    return { accessToken: session.accessToken, refreshToken: session.refreshToken };
  };
}

/**
 * The app's API runtime: secure token storage, the Apollo client and the authenticated fetch
 * for REST, all sharing one token lifecycle. A failed refresh signs the user out through the
 * session store.
 */
export function createAppApiRuntime(): ApiRuntime {
  return createApiRuntime({
    refresher: createRefresher(createApolloClient()),
    onSignedOut: () => useSessionStore.getState().signOut(),
  });
}
