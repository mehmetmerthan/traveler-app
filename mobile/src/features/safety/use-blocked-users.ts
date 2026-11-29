import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';
import type { BlockedUsersQuery } from '@/graphql/graphql';

import { BlockedUsersDocument } from './safety-operations';

export type BlockedUserData = BlockedUsersQuery['blockedUsers']['edges'][number]['node'];

/** The users the viewer blocked, most recently blocked first, one cursor page at a time. */
export function useBlockedUsers() {
  const query = useQuery(BlockedUsersDocument, {
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.blockedUsers;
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
