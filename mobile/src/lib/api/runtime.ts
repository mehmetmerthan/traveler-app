import type { ApolloClient } from '@apollo/client';

import { createApolloClient } from '../apollo';
import { apiUrl } from '../config';
import { createSecureTokenStore, type TokenStore } from '../storage/token-store';
import { createAuthSession, type AuthSession, type TokenRefresher } from './auth-session';
import { createAuthenticatedFetch, type AuthenticatedFetch } from './authenticated-fetch';
import { AppError } from './errors';

export type ApiRuntimeOptions = {
  tokenStore?: TokenStore;
  refresher: TokenRefresher;
  /** Signs the user out of the app (the session store). */
  onSignedOut: () => void;
  uri?: string;
  baseFetch?: typeof fetch;
};

/** Everything that talks to the server, sharing one token lifecycle. */
export type ApiRuntime = {
  client: ApolloClient;
  authSession: AuthSession;
  tokenStore: TokenStore;
  /** Authenticated `fetch` for REST calls: `authFetch(`${apiUrl}/api/media`, { method: 'POST', body })`. */
  authFetch: AuthenticatedFetch;
  /** Base URL of the REST endpoints. */
  restBaseUrl: string;
};

/** Refresher used until P2-03 wires the real `refreshSession` call: no session can be refreshed. */
export const unavailableRefresher: TokenRefresher = () =>
  Promise.reject(new AppError('UNAUTHENTICATED'));

export function createApiRuntime({
  tokenStore = createSecureTokenStore(),
  refresher,
  onSignedOut,
  uri,
  baseFetch,
}: ApiRuntimeOptions): ApiRuntime {
  let client: ApolloClient | null = null;
  const authSession = createAuthSession({
    tokenStore,
    refresher,
    onSignedOut: () => {
      onSignedOut();
      // Cached data belongs to the account that just left.
      void client?.clearStore();
    },
  });
  client = createApolloClient({ uri, authSession });
  return {
    client,
    authSession,
    tokenStore,
    authFetch: createAuthenticatedFetch(authSession, baseFetch),
    restBaseUrl: apiUrl,
  };
}
