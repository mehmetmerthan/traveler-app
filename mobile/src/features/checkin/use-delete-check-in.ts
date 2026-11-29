import { useMutation } from '@apollo/client/react';
import type { ApolloCache, Reference } from '@apollo/client';
import { useCallback, useState } from 'react';

import { DeleteCheckInDocument } from './checkin-operations';

type Connection = { edges: readonly { node: Reference }[] };

/**
 * Takes a deleted check-in out of every cached list (a user's journal, a place's check-ins, the home feed) so no
 * screen shows it again, without asking the server for the lists once more.
 */
export function removeCheckInFromLists(cache: ApolloCache, checkInId: string) {
  const without = (
    existing: Connection | undefined,
    readField: (name: string, ref: Reference) => unknown,
  ) =>
    existing
      ? {
          ...existing,
          edges: existing.edges.filter((edge) => readField('id', edge.node) !== checkInId),
        }
      : existing;
  cache.modify({
    fields: {
      userCheckIns: (existing, { readField }) =>
        without(existing as Connection | undefined, readField as never),
      placeCheckIns: (existing, { readField }) =>
        without(existing as Connection | undefined, readField as never),
      homeFeed: (existing, { readField }) =>
        without(existing as Connection | undefined, readField as never),
    },
  });
}

/** Drops the check-in itself (and the `checkIn(id)` answer) from the cache once nothing shows it. */
export function forgetCheckIn(cache: ApolloCache, checkInId: string) {
  cache.evict({ id: cache.identify({ __typename: 'CheckIn', id: checkInId }) });
  cache.evict({ id: 'ROOT_QUERY', fieldName: 'checkIn', args: { id: checkInId } });
  cache.gc();
}

/**
 * Deletes a check-in (CHK-15). On success the check-in leaves every cached list and the viewer's
 * counters and points come from `DeleteCheckInPayload.user` (BR-6.3), which updates the cached
 * profile. Deleting is idempotent on the server, so a retry after a lost answer is safe.
 */
export function useDeleteCheckIn(checkInId: string) {
  const [run, { loading }] = useMutation(DeleteCheckInDocument);
  const [error, setError] = useState<unknown>(null);

  const remove = useCallback(async (): Promise<boolean> => {
    setError(null);
    try {
      await run({
        variables: { input: { checkInId } },
        update: (cache) => removeCheckInFromLists(cache, checkInId),
      });
      return true;
    } catch (failure) {
      setError(failure ?? new Error('deleteCheckIn failed'));
      return false;
    }
  }, [run, checkInId]);

  return { remove, deleting: loading, error, clearError: () => setError(null) };
}
