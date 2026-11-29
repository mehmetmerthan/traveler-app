import { useQuery } from '@apollo/client/react';

import { useLoadMore } from '@/features/system/use-load-more';

import { FollowersDocument, FollowingDocument } from './follow-operations';
import type { UserRowData } from './user-row';

export type PeopleKind = 'followers' | 'following';

/**
 * The followers or the following of a user, newest first, one cursor page at a time. `hidden`
 * is the server's `User.isContentHidden`: the list is an empty connection then and the screen
 * says why instead of "nobody yet" (API_CONTRACT 7). `isSelf` is the server's `SELF`
 * relationship, which decides whether "Remove" is offered.
 */
export function usePeople(kind: PeopleKind, userId: string) {
  const document = kind === 'followers' ? FollowersDocument : FollowingDocument;
  const query = useQuery(document, {
    variables: { userId },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const data = query.data as
    | {
        user: { isContentHidden: boolean; viewerRelationship: string };
        followers?: Connection;
        following?: Connection;
      }
    | undefined;
  const connection = data?.[kind];
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const { loadMore, loadingMore, moreError } = useLoadMore(
    query.fetchMore as never,
    hasNextPage,
    connection?.pageInfo.endCursor,
  );
  return {
    items: connection?.edges.map((edge) => edge.node) ?? [],
    loaded: connection !== undefined,
    loading: query.loading,
    hidden: data?.user.isContentHidden ?? false,
    isSelf: data?.user.viewerRelationship === 'SELF',
    /** The error of the first page while nothing is loaded; later failures keep the list. */
    error: connection ? null : (query.error ?? null),
    hasNextPage,
    loadMore,
    loadingMore,
    moreError,
    refetch: query.refetch,
  };
}

type Connection = {
  edges: { node: UserRowData }[];
  pageInfo: { hasNextPage: boolean; endCursor?: string | null };
};

export type People = ReturnType<typeof usePeople>;
