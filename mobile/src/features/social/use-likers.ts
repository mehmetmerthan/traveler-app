import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';

import { CheckInLikersDocument } from './social-operations';

/**
 * The people who liked a check-in, most recent first, one cursor page at a time. The list can be
 * shorter than `CheckIn.likeCount` (blocked and suspended users are left out, API_CONTRACT 7), so
 * the count is never taken from here.
 */
export function useLikers(checkInId: string) {
  const query = useQuery(CheckInLikersDocument, {
    variables: { checkInId },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.checkInLikers;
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
    /** The error of the first page while nothing is loaded; later failures keep the list. */
    error: connection ? null : (query.error ?? null),
    hasNextPage,
    loadMore,
    loadingMore,
    moreError,
    refetch: query.refetch,
  };
}
