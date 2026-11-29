import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';
import type { ChallengeSection } from '@/graphql/graphql';

import { ChallengesDocument } from './challenge-operations';

/**
 * One section of the viewer's challenges, one cursor page at a time. `cache-and-network` shows
 * what is known and asks again, so progress made since the last visit appears on its own.
 */
export function useChallenges(section: ChallengeSection) {
  const query = useQuery(ChallengesDocument, {
    variables: { section },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.challenges;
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
