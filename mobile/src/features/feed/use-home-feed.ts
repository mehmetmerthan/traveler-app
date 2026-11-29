import { useApolloClient, useQuery } from '@apollo/client/react';
import { useCallback } from 'react';

import { useLoadMore } from '@/features/system/use-load-more';

import { HomeFeedDocument } from './feed-operations';

/**
 * The home feed (FEED-1): the viewer's own check-ins and those of the people they follow, newest
 * first, one cursor page at a time. A refetch merges its first page into the loaded list (the
 * `homeFeed` field policy), so new check-ins appear at the top without a jump or a duplicate.
 *
 * Apollo writes the answer of a `refetch` over the cached field (the merge function then sees no
 * existing list), so a refresh that must merge asks for the first page without the cache and
 * writes it itself. Before a first page exists, `refetch` is the plain query refetch (and clears
 * the query's error state).
 */
export function useHomeFeed() {
  const client = useApolloClient();
  const query = useQuery(HomeFeedDocument, {
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.homeFeed;
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const { loadMore, loadingMore, moreError } = useLoadMore(
    query.fetchMore,
    hasNextPage,
    connection?.pageInfo.endCursor,
  );
  const { refetch: refetchQuery } = query;
  const loaded = connection !== undefined;
  const refresh = useCallback(async () => {
    if (!loaded) {
      await refetchQuery();
      return;
    }
    const result = await client.query({ query: HomeFeedDocument, fetchPolicy: 'no-cache' });
    if (result.data) client.cache.writeQuery({ query: HomeFeedDocument, data: result.data });
  }, [client, loaded, refetchQuery]);

  return {
    items: connection?.edges.map((edge) => edge.node) ?? [],
    /** True once a first page exists (also an empty one). */
    loaded,
    loading: query.loading,
    /** The error of the first page while nothing is loaded; later failures keep the list. */
    error: connection ? null : (query.error ?? null),
    hasNextPage,
    loadMore,
    loadingMore,
    moreError,
    /** Reloads the feed: a merge of the newest page when there is one, else a plain retry. */
    refetch: refresh,
  };
}

export type HomeFeed = ReturnType<typeof useHomeFeed>;
