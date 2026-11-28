import { ApolloClient, ApolloLink, HttpLink, InMemoryCache } from '@apollo/client';

import { createAuthLink } from './api/auth-link';
import type { AuthSession } from './api/auth-session';
import { graphqlUrl } from './config';

export type ApolloClientOptions = {
  uri?: string;
  /** When given, every request carries the access token and refreshes once on UNAUTHENTICATED. */
  authSession?: AuthSession;
};

/** Creates the Apollo client: token attachment and refresh (when a session is given) + HTTP. */
export function createApolloClient({
  uri = graphqlUrl,
  authSession,
}: ApolloClientOptions = {}): ApolloClient {
  const http = new HttpLink({ uri });
  return new ApolloClient({
    link: authSession ? ApolloLink.from([createAuthLink(authSession), http]) : http,
    cache: new InMemoryCache(),
  });
}
