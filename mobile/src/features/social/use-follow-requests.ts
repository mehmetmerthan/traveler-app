import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';

import {
  IncomingFollowRequestCountDocument,
  IncomingFollowRequestsDocument,
} from './follow-operations';

/** The follow requests waiting for the viewer, newest first, one cursor page at a time. */
export function useFollowRequests() {
  const query = useQuery(IncomingFollowRequestsDocument, {
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.incomingFollowRequests;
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
  };
}

/**
 * How many requests wait for the viewer (the badge of the requests entry). The server counts
 * exactly what the list shows. A failure only hides the badge; the entry itself still works.
 */
export function useIncomingRequestCount() {
  const query = useQuery(IncomingFollowRequestCountDocument, {
    fetchPolicy: 'cache-and-network',
  });
  return { count: query.data?.incomingFollowRequestCount ?? 0, refetch: query.refetch };
}
