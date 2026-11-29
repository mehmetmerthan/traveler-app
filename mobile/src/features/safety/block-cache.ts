import type { ApolloCache, Reference } from '@apollo/client';

type ReadField = (name: string, from: Reference | object) => unknown;
type Connection = { edges: readonly { node: Reference | object }[] };

/** The fields of a cached node that point at the person who made it. */
const personFields = ['author', 'user', 'actor'] as const;

const idOf = (read: ReadField, from: unknown): string | undefined => {
  if (!from || typeof from !== 'object') return undefined;
  const id = read('id', from);
  return typeof id === 'string' ? id : undefined;
};

/** Whether a list node is the blocked user, or was written by, sent by or is about them. */
function belongsTo(read: ReadField, node: Reference | object, userId: string): boolean {
  if (read('__typename', node) === 'User' && idOf(read, node) === userId) return true;
  return personFields.some((field) => idOf(read, read(field, node)) === userId);
}

/** Entity types whose person field makes them the blocked user's content. */
const contentTypes: ReadonlySet<string> = new Set(['CheckIn', 'Comment', 'Notification']);

/**
 * Makes one user vanish from everything the app has cached (BR-12.9, D-066). After a block the
 * server answers `NOT_FOUND` for them everywhere, so the cache must not keep showing them:
 * - every list that holds them or their content (feed, place check-ins, comments, likers,
 *   followers and following of anyone, follow requests, search results, notifications) loses
 *   those entries, and the lists and profile data keyed by them (journal, visit map, `user`) go;
 * - their check-ins, comments and notifications and the user itself are evicted;
 * - the counters that follows and notifications feed (`incomingFollowRequestCount`,
 *   `unreadNotificationCount`) are dropped so the next read asks the server again.
 * The viewer's counts come from the `BlockPayload` itself, which Apollo has already merged.
 */
export function forgetBlockedUser(cache: ApolloCache, userId: string) {
  cache.modify({
    id: 'ROOT_QUERY',
    fields: (value, { fieldName, storeFieldName, readField, DELETE }) => {
      // The blocked list is the one place where the user stays, and counters are re-read.
      if (fieldName === 'blockedUsers') return DELETE;
      if (fieldName === 'incomingFollowRequestCount' || fieldName === 'unreadNotificationCount') {
        return DELETE;
      }
      // A query keyed by the user (their profile, journal, map, followers, following).
      if (storeFieldName.includes(`"${userId}"`)) return DELETE;
      const list = value as Connection | undefined;
      if (!list || !Array.isArray(list.edges)) return value;
      const read = readField as ReadField;
      return {
        ...list,
        edges: list.edges.filter((edge) => !belongsTo(read, edge.node, userId)),
      };
    },
  });

  const userKey = cache.identify({ __typename: 'User', id: userId });
  const stored = cache.extract() as Record<string, Record<string, unknown> | undefined>;
  for (const [key, entity] of Object.entries(stored)) {
    if (!entity || typeof entity.__typename !== 'string' || !contentTypes.has(entity.__typename)) {
      continue;
    }
    const mine = personFields.some((field) => {
      const ref = entity[field] as { __ref?: string } | undefined;
      return !!userKey && ref?.__ref === userKey;
    });
    if (mine) cache.evict({ id: key });
  }
  if (userKey) cache.evict({ id: userKey });
  cache.gc();
}

/** Takes a user off the cached blocked list after an unblock (or after they turned out to be gone). */
export function dropFromBlockedList(cache: ApolloCache, userId: string) {
  cache.modify({
    id: 'ROOT_QUERY',
    fields: {
      blockedUsers: (existing, { readField }) => {
        const list = existing as Connection | undefined;
        if (!list) return existing;
        const read = readField as ReadField;
        return { ...list, edges: list.edges.filter((edge) => idOf(read, edge.node) !== userId) };
      },
    },
  });
}
