import { useQuery } from '@apollo/client/react';

import { BadgeCollectionDocument } from './badge-operations';

/**
 * The badges page of a user. The collection screen and the profile Overview read the same cache
 * entry; `cache-and-network` shows what is known and asks again, so a badge earned since the last
 * visit appears without a manual refresh. Nothing is decided here: hidden content is the
 * server's `isContentHidden`.
 */
export function useBadgeCollection(userId: string | null | undefined) {
  const query = useQuery(BadgeCollectionDocument, {
    variables: { userId: userId ?? '' },
    skip: !userId,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  return {
    collection: query.data?.badgeCollection,
    loading: query.loading,
    error: query.error,
    refetch: query.refetch,
  };
}
