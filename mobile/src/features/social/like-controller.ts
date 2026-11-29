import type { ApolloClient } from '@apollo/client';

import {
  CheckInSocialFieldsFragment,
  LikeCheckInDocument,
  UnlikeCheckInDocument,
} from './social-operations';

/** What a like control shows and what the server last confirmed. */
export type LikeState = { liked: boolean; count: number };

type LikeAnswer = { checkIn: { viewerHasLiked: boolean; likeCount: number } };

type Entry = {
  /** What the viewer wants after their last tap. */
  desired: boolean;
  /** The last state the server confirmed: the baseline for the optimistic count and the rollback. */
  confirmed: LikeState;
  running: boolean;
  onError: (error: unknown) => void;
};

// One in-flight like per check-in and client: a feed card and the detail of the same check-in
// share it, and a new client (tests, a new session) starts clean.
const registry = new WeakMap<ApolloClient, Map<string, Entry>>();

function entries(client: ApolloClient): Map<string, Entry> {
  let map = registry.get(client);
  if (!map) {
    map = new Map();
    registry.set(client, map);
  }
  return map;
}

function cacheId(client: ApolloClient, checkInId: string): string | undefined {
  return client.cache.identify({ __typename: 'CheckIn', id: checkInId });
}

/** The like state the cache shows right now (optimistic while a request is in flight). */
export function readLike(client: ApolloClient, checkInId: string): LikeState | null {
  const id = cacheId(client, checkInId);
  if (!id) return null;
  const data = client.cache.readFragment({ id, fragment: CheckInSocialFieldsFragment });
  return data ? { liked: data.viewerHasLiked, count: data.likeCount } : null;
}

function showLike(client: ApolloClient, checkInId: string, state: LikeState) {
  const id = cacheId(client, checkInId);
  if (!id) return;
  client.cache.modify({
    id,
    fields: {
      viewerHasLiked: () => state.liked,
      likeCount: () => state.count,
    },
  });
}

/** The count to show for a wish, counted from what the server confirmed (never below zero). */
function optimistic(confirmed: LikeState, liked: boolean): LikeState {
  const delta = (liked ? 1 : 0) - (confirmed.liked ? 1 : 0);
  return { liked, count: Math.max(0, confirmed.count + delta) };
}

async function pump(client: ApolloClient, checkInId: string, entry: Entry) {
  entry.running = true;
  try {
    // One request at a time. Taps made while a request flies only change the wish; when the
    // answer arrives, a wish that differs from the server's state is sent next. The last tap
    // therefore always wins, and the server's answer is the final state shown.
    while (entry.desired !== entry.confirmed.liked) {
      const liked = entry.desired;
      try {
        const result = await client.mutate({
          mutation: liked ? LikeCheckInDocument : UnlikeCheckInDocument,
          variables: { input: { checkInId } },
          // The cache is written by hand: an answer for an older tap must not flash over a newer one.
          fetchPolicy: 'no-cache',
        });
        const data = result.data as
          { likeCheckIn?: LikeAnswer; unlikeCheckIn?: LikeAnswer } | undefined;
        const answer = data?.likeCheckIn ?? data?.unlikeCheckIn;
        if (!answer) throw new Error('like answer missing');
        entry.confirmed = {
          liked: answer.checkIn.viewerHasLiked,
          count: answer.checkIn.likeCount,
        };
      } catch (error) {
        entry.desired = entry.confirmed.liked;
        showLike(client, checkInId, entry.confirmed);
        entry.onError(error);
        return;
      }
      showLike(
        client,
        checkInId,
        entry.desired === entry.confirmed.liked
          ? entry.confirmed
          : optimistic(entry.confirmed, entry.desired),
      );
    }
  } finally {
    entry.running = false;
    entries(client).delete(checkInId);
  }
}

/**
 * Flips the viewer's like at once and settles it with the server (BR-14.1). The count and the
 * state change immediately; the server's idempotent answer replaces them as the truth; on a
 * failure the last confirmed state returns and `onError` is told. Rapid taps are safe: only one
 * request is in flight, and the state the viewer left it in is where it ends. Resolves to the new
 * wish, or `null` when the check-in is not in the cache.
 */
export function toggleLike(
  client: ApolloClient,
  checkInId: string,
  onError: (error: unknown) => void,
): boolean | null {
  const map = entries(client);
  const shown = readLike(client, checkInId);
  if (!shown) return null;
  const existing = map.get(checkInId);
  const liked = !shown.liked;
  if (existing) {
    existing.desired = liked;
    existing.onError = onError;
    showLike(client, checkInId, optimistic(existing.confirmed, liked));
    if (!existing.running) void pump(client, checkInId, existing);
    return liked;
  }
  const entry: Entry = { desired: liked, confirmed: shown, running: false, onError };
  map.set(checkInId, entry);
  showLike(client, checkInId, optimistic(entry.confirmed, liked));
  void pump(client, checkInId, entry);
  return liked;
}
