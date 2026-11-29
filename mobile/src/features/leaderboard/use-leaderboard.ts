import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';

import { LeaderboardDocument } from './leaderboard-operations';
import type { LeaderboardView } from './leaderboard-view';

/**
 * One leaderboard view, one cursor page at a time. `cache-and-network` shows what is known and asks
 * again, so points earned since the last visit appear on their own. Nothing is computed here:
 * ranks, points and the viewer's own place are what the server answered.
 */
export function useLeaderboard(view: LeaderboardView, enabled = true) {
  const query = useQuery(LeaderboardDocument, {
    variables: view,
    skip: !enabled,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.leaderboard;
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const { loadMore, loadingMore, moreError } = useLoadMore(
    query.fetchMore,
    hasNextPage,
    connection?.pageInfo.endCursor,
  );
  return {
    entries: connection?.edges.map((edge) => edge.node) ?? [],
    viewer: connection?.viewer ?? null,
    month: connection?.month ?? null,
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

export type LeaderboardState = ReturnType<typeof useLeaderboard>;
export type LeaderboardEntryData = LeaderboardState['entries'][number];
export type LeaderboardViewerData = NonNullable<LeaderboardState['viewer']>;
