import { ApolloClient, ApolloLink, HttpLink, InMemoryCache } from '@apollo/client';

import { createAuthLink } from './api/auth-link';
import type { AuthSession } from './api/auth-session';
import { graphqlUrl } from './config';
import { i18n } from './i18n';

export type ApolloClientOptions = {
  uri?: string;
  /** When given, every request carries the access token and refreshes once on UNAUTHENTICATED. */
  authSession?: AuthSession;
};

/**
 * Sends the app language with every request so the server answers in it (for example
 * `staticPage`). Read per request, so a language switch applies at once.
 */
const languageLink = new ApolloLink((operation, forward) => {
  operation.setContext(({ headers }: { headers?: Record<string, string> }) => ({
    headers: { ...headers, 'Accept-Language': i18n.language || 'tr' },
  }));
  return forward(operation);
});

type Connection = { edges: readonly unknown[] } & Record<string, unknown>;

/** Field policy of a cursor-paged connection: one list per `keyArgs`, pages appended in order. */
function cursorList(keyArgs: string[]) {
  return {
    keyArgs,
    merge(
      existing: Connection | undefined,
      incoming: Connection,
      { args }: { args: Record<string, unknown> | null },
    ) {
      if (!existing || !args?.after) return incoming;
      return { ...incoming, edges: [...existing.edges, ...incoming.edges] };
    },
  };
}

/** The app's cache: normalized by `id`, with the few type policies the contract needs. */
export function createAppCache() {
  return new InMemoryCache({
    typePolicies: {
      // A province is identified by its plate code; it has no `id` field.
      Province: { keyFields: ['code'] },
      // Lists of objects without ids are always replaced as a whole by the newest answer.
      User: { fields: { socialLinks: { merge: false } } },
      Query: {
        fields: {
          notificationPreferences: { merge: false },
          // Check-in lists are one growing list per owner (a place, a user's journal): a page that
          // has a cursor is appended, a first page (also a refetch) replaces it. Newest first, as
          // the server sends.
          placeCheckIns: cursorList(['placeId']),
          userCheckIns: cursorList(['userId', 'placeId']),
          // A check-in already loaded by a list answers `checkIn(id)` the same way, so opening it is
          // instant; fields the list did not select are fetched as usual.
          checkIn: {
            read(existing, { args, toReference }) {
              if (existing) return existing;
              const id = args?.id;
              return typeof id === 'string'
                ? toReference({ __typename: 'CheckIn', id })
                : undefined;
            },
          },
          // A place the app has already loaded (a nearby result, a check-in) answers `place(id)`
          // from the cache; a place with missing fields is fetched as usual.
          place: {
            read(existing, { args, toReference }) {
              if (existing) return existing;
              const id = args?.id;
              return typeof id === 'string' ? toReference({ __typename: 'Place', id }) : undefined;
            },
          },
        },
      },
    },
  });
}

/** Creates the Apollo client: token attachment and refresh (when a session is given) + HTTP. */
export function createApolloClient({
  uri = graphqlUrl,
  authSession,
}: ApolloClientOptions = {}): ApolloClient {
  const http = new HttpLink({ uri });
  return new ApolloClient({
    link: ApolloLink.from(
      authSession ? [languageLink, createAuthLink(authSession), http] : [languageLink, http],
    ),
    cache: createAppCache(),
  });
}
