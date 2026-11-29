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
type MergeOptions = {
  args: Record<string, unknown> | null;
  readField: (name: string, from: never) => unknown;
};

/**
 * The id of the node of an edge, as the cache stores it. A node without an id of its own is
 * identified by what it carries: the user of a follow request, the place of an explore entry.
 */
function edgeNodeId(edge: unknown, options: MergeOptions): string | undefined {
  const node = options.readField('node', edge as never) as never;
  const idOf = (from: unknown) =>
    from === undefined || from === null ? undefined : options.readField('id', from as never);
  const id =
    idOf(node) ?? idOf(options.readField('user', node)) ?? idOf(options.readField('place', node));
  return typeof id === 'string' ? id : undefined;
}

/**
 * Field policy of a cursor-paged connection: one list per `keyArgs`, pages appended in order. A
 * node that is already in the list is not added twice (a retried page, a page that overlaps).
 */
function cursorList(keyArgs: string[] | false) {
  return {
    keyArgs,
    merge(existing: Connection | undefined, incoming: Connection, options: MergeOptions) {
      if (!existing || !options.args?.after) return incoming;
      const known = new Set(existing.edges.map((edge) => edgeNodeId(edge, options)));
      const added = incoming.edges.filter((edge) => {
        const id = edgeNodeId(edge, options);
        return id === undefined || !known.has(id);
      });
      return { ...incoming, edges: [...existing.edges, ...added] };
    },
  };
}

/**
 * Field policy of the home feed: the one list of the viewer. A page with a cursor is appended
 * like any list. A first page (a refresh, coming back to the tab) is merged instead of replacing
 * the list, so the feed stays stable: new items appear at the top, the items the viewer already
 * scrolled past stay where they are, and an item the new first page no longer holds (deleted, or
 * no longer visible) leaves. When the first page does not reach the loaded list (more new items
 * than one page) the list starts over from the first page.
 */
function feedList() {
  const append = cursorList(false);
  return {
    keyArgs: false as const,
    merge(existing: Connection | undefined, incoming: Connection, options: MergeOptions) {
      if (!existing || options.args?.after) return append.merge(existing, incoming, options);
      const last = incoming.edges[incoming.edges.length - 1];
      const lastId = last ? edgeNodeId(last, options) : undefined;
      const position =
        lastId === undefined
          ? -1
          : existing.edges.findIndex((edge) => edgeNodeId(edge, options) === lastId);
      if (position < 0) return incoming;
      // The older part of the loaded list (and its paging state) stays behind the fresh page.
      return {
        ...existing,
        edges: [...incoming.edges, ...existing.edges.slice(position + 1)],
      };
    },
  };
}

/** The app's cache: normalized by `id`, with the few type policies the contract needs. */
export function createAppCache() {
  return new InMemoryCache({
    typePolicies: {
      // A province is identified by its plate code; it has no `id` field.
      Province: { keyFields: ['code'] },
      // A city is identified by its code (the key of `VisitedCity`). Its places are one cursor list
      // per group; the group counts are replaced as a whole by the newest answer.
      City: {
        keyFields: ['code'],
        fields: { places: cursorList(['group']), placeGroups: { merge: false } },
      },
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
          // The home feed is one list per viewer (the cache lives and dies with the session).
          homeFeed: feedList(),
          // Likers (most recent first) and comments (oldest first), one list per check-in.
          checkInLikers: cursorList(['checkInId']),
          comments: cursorList(['checkInId']),
          // The people of a profile (one list per user) and the viewer's incoming follow requests.
          followers: cursorList(['userId']),
          following: cursorList(['userId']),
          incomingFollowRequests: cursorList(false),
          // The users the viewer blocked: one list, most recently blocked first.
          blockedUsers: cursorList(false),
          // The viewer's notification center: one list per viewer, newest first.
          notifications: cursorList(false),
          // The viewer's challenges: one list per section (active, completed, past).
          challenges: cursorList(['section']),
          // One leaderboard per view (audience and period); the viewer's own entry is replaced by the newest answer.
          leaderboard: cursorList(['audience', 'period']),
          // Search results: one list per search text. The explore "see all" list is one list per
          // section and position.
          searchUsers: cursorList(['text']),
          searchCities: cursorList(['text']),
          exploreSection: cursorList(['kind', 'position']),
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
