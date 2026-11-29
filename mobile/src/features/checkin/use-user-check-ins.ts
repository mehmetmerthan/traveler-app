import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';

import { UserCheckInsDocument } from './checkin-operations';

/**
 * The journal of a user (PRF-4), newest first, one cursor page at a time. Works for the own
 * profile and, with another `userId`, for any profile the viewer may open: content the viewer may
 * not see arrives as an empty connection and `User.isContentHidden` says why (API_CONTRACT 7).
 * `skip` holds the query back (a tab that is not open, an id that is not known yet).
 */
export function useUserCheckIns(userId: string | undefined, skip = false) {
  const query = useQuery(UserCheckInsDocument, {
    variables: { userId: userId ?? '' },
    skip: skip || !userId,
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
    /** The loaded check-ins, newest first. */
    items: connection?.edges.map((edge) => edge.node) ?? [],
    /** True once a first page exists (also an empty one). */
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

export type UserCheckIns = ReturnType<typeof useUserCheckIns>;
