import type { ApolloCache, Reference } from '@apollo/client';

export type FollowKind =
  'follow' | 'unfollow' | 'removeFollower' | 'cancelRequest' | 'accept' | 'reject';

type Connection = { edges: readonly { node: Reference }[] };
type ReadField = (name: string, from: Reference) => unknown;

/** Whether a stored field name (`followers:{"userId":"u1"}`) belongs to `userId`. */
const isListOf = (storeFieldName: string, userId: string) =>
  storeFieldName.includes(`"userId":"${userId}"`);

/**
 * Takes one person out of the cached lists a follow operation made stale. The payload itself
 * (`user`, `viewer`) is written to the cache by Apollo; only list membership is decided here, and
 * only for removals the operation implies (never a guess about what the server would add).
 */
function dropPerson(
  cache: ApolloCache,
  fieldName: 'followers' | 'following',
  ownerId: string,
  personId: string,
) {
  cache.modify({
    fields: {
      [fieldName]: (existing, { readField, storeFieldName }) => {
        const list = existing as Connection | undefined;
        if (!list || !isListOf(storeFieldName, ownerId)) return existing;
        return {
          ...list,
          edges: list.edges.filter(
            (edge) => (readField as ReadField)('id', edge.node) !== personId,
          ),
        };
      },
    },
  });
}

/** The content of a user that follow changes decide: journal, map and people lists. */
export function dropUserContent(cache: ApolloCache, userId: string) {
  cache.modify({
    fields: {
      userCheckIns: (existing, { storeFieldName, DELETE }) =>
        isListOf(storeFieldName, userId) ? DELETE : existing,
      visitedPlaces: (existing, { storeFieldName, DELETE }) =>
        isListOf(storeFieldName, userId) ? DELETE : existing,
      visitedRegions: (existing, { storeFieldName, DELETE }) =>
        isListOf(storeFieldName, userId) ? DELETE : existing,
      followers: (existing, { storeFieldName, DELETE }) =>
        isListOf(storeFieldName, userId) ? DELETE : existing,
      following: (existing, { storeFieldName, DELETE }) =>
        isListOf(storeFieldName, userId) ? DELETE : existing,
    },
  });
}

/** Removes the request of one user from the cached incoming requests. */
function dropRequest(cache: ApolloCache, userId: string) {
  cache.modify({
    fields: {
      incomingFollowRequests: (existing, { readField }) => {
        const list = existing as Connection | undefined;
        if (!list) return existing;
        const read = readField as ReadField;
        return {
          ...list,
          edges: list.edges.filter(
            (edge) => read('id', read('user', edge.node) as Reference) !== userId,
          ),
        };
      },
    },
  });
}

/**
 * Applies a finished follow operation to the cache. `payload` is what the server answered (its
 * `user` and `viewer` are already merged into their normalized entries, so the button, the
 * relationship and the counts come from the server). On top of that:
 * - the people the operation removed leave the cached lists (unfollow, remove follower);
 * - an accepted or rejected request leaves the incoming list and the badge count is asked again;
 * - when the relationship changed, the content that depends on it (journal, map, lists) is
 *   dropped so it is fetched again under the new visibility.
 */
export function applyFollowResult(
  cache: ApolloCache,
  kind: FollowKind,
  userId: string,
  payload: { viewer: { id: string } },
  relationshipChanged: boolean,
) {
  const viewerId = payload.viewer.id;
  if (kind === 'unfollow') {
    dropPerson(cache, 'following', viewerId, userId);
    dropPerson(cache, 'followers', userId, viewerId);
  }
  if (kind === 'removeFollower') {
    dropPerson(cache, 'followers', viewerId, userId);
    dropPerson(cache, 'following', userId, viewerId);
  }
  if (kind === 'accept' || kind === 'reject') {
    dropRequest(cache, userId);
    cache.evict({ id: 'ROOT_QUERY', fieldName: 'incomingFollowRequestCount' });
  }
  if (relationshipChanged) dropUserContent(cache, userId);
}
