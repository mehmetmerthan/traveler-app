import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';

import { NotificationsDocument } from './notification-operations';

/** The viewer's notifications, newest first, one cursor page at a time. */
export function useNotifications() {
  const query = useQuery(NotificationsDocument, {
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.notifications;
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
