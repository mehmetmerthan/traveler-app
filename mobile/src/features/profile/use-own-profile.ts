import { useQuery } from '@apollo/client/react';

import { OwnProfileDocument } from './profile-operations';

/**
 * The signed-in account with its own profile. One cache entry per user and per account, so
 * every profile mutation (which answers with both) keeps this query current without a refetch.
 */
export function useOwnProfile() {
  const query = useQuery(OwnProfileDocument, { notifyOnNetworkStatusChange: true });
  return {
    account: query.data?.me,
    loading: query.loading,
    error: query.error,
    refetch: query.refetch,
  };
}

export type OwnAccount = NonNullable<ReturnType<typeof useOwnProfile>['account']>;
export type OwnProfile = OwnAccount['profile'];
