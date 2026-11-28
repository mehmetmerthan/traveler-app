import { ApolloClient, HttpLink, InMemoryCache } from '@apollo/client';

import { graphqlUrl } from './config';

/**
 * Creates the Apollo client. Token attachment, refresh and cache policies arrive with the
 * application infrastructure task (P1-04).
 */
export function createApolloClient(uri: string = graphqlUrl): ApolloClient {
  return new ApolloClient({
    link: new HttpLink({ uri }),
    cache: new InMemoryCache(),
  });
}
