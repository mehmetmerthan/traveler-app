import { useQuery } from '@apollo/client/react';
import { useMemo } from 'react';

import type { UserCheckIns } from '@/features/checkin/use-user-check-ins';
import { useLoadMore } from '@/features/system/use-load-more';
import type { VisitMapQuery } from '@/graphql/graphql';

import { UserPlaceCheckInsDocument, VisitMapDocument } from './visit-map-operations';

export type VisitedPlace = VisitMapQuery['visitedPlaces'][number];
export type VisitedRegions = VisitMapQuery['visitedRegions'];

/**
 * The visit map of a user (own map, or another user's in Phase 4): places, cities and countries
 * in one request, refreshed in the background whenever the screen asks. `hidden` is the server's
 * `isContentHidden`: the lists are empty then, and the screen says why instead of "no visits".
 */
export function useVisitMap(userId: string | undefined) {
  const query = useQuery(VisitMapDocument, {
    variables: { userId: userId ?? '' },
    skip: !userId,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const data = query.data;
  const places = useMemo(() => data?.visitedPlaces ?? [], [data]);
  return {
    /** True once an answer exists (also an empty one). */
    loaded: data !== undefined,
    places,
    regions: data?.visitedRegions,
    hidden: data?.user.isContentHidden ?? false,
    loading: query.loading,
    error: query.error ?? null,
    refetch: query.refetch,
  };
}

export type VisitMap = ReturnType<typeof useVisitMap>;

/**
 * The visits of `userId` at `placeId` (MAP-3, MAP-4), newest first, one cursor page at a time.
 * The same shape as the journal, so `JournalEmpty` and `JournalFooter` serve it too.
 */
export function usePlaceVisits(
  userId: string | undefined,
  placeId: string | undefined,
): UserCheckIns {
  const query = useQuery(UserPlaceCheckInsDocument, {
    variables: { userId: userId ?? '', placeId: placeId ?? '' },
    skip: !userId || !placeId,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.userCheckIns;
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const { loadMore, loadingMore, moreError } = useLoadMore(
    query.fetchMore,
    hasNextPage,
    connection?.pageInfo.endCursor,
  );
  return {
    items: connection?.edges.map((edge) => edge.node) ?? [],
    loaded: connection !== undefined,
    loading: query.loading,
    error: connection ? null : (query.error ?? null),
    hasNextPage,
    loadMore,
    loadingMore,
    moreError,
    refetch: query.refetch,
  } as UserCheckIns;
}
