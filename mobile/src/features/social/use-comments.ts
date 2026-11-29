import { useApolloClient, useQuery } from '@apollo/client/react';
import type { ApolloClient } from '@apollo/client';
import { useCallback, useState } from 'react';

import type { CommentFieldsFragment } from '@/graphql/graphql';
import { useLoadMore } from '@/features/system/use-load-more';
import { normalizeError } from '@/lib/api';

import {
  AddCommentDocument,
  CommentRulesDocument,
  CommentsDocument,
  DeleteCommentDocument,
} from './social-operations';

export type CommentData = CommentFieldsFragment;

/**
 * The comment composer's rule values (BR-2): the app has no copy of them, so the composer waits
 * for the server's answer. Rules change rarely, so a cached answer is used without asking again.
 */
export function useCommentRules() {
  const query = useQuery(CommentRulesDocument, { notifyOnNetworkStatusChange: true });
  return {
    maxLength: query.data?.commentRules.maxLength,
    loading: query.loading,
    error: query.data ? null : (query.error ?? null),
    refetch: query.refetch,
  };
}

/**
 * The comments of a check-in, oldest first, one cursor page at a time. The list can be shorter
 * than `CheckIn.commentCount` (comments of blocked and suspended authors are left out), so the
 * count is never taken from here.
 */
export function useComments(checkInId: string) {
  const query = useQuery(CommentsDocument, {
    variables: { checkInId },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = query.data?.comments;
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
    endCursor: connection?.pageInfo.endCursor ?? null,
    loadMore,
    loadingMore,
    moreError,
    refetch: query.refetch,
  };
}

/** Puts a new comment at the end of the loaded list, unless the list has more pages to come. */
function appendComment(client: ApolloClient, checkInId: string, comment: CommentData): boolean {
  let appended = false;
  client.cache.updateQuery({ query: CommentsDocument, variables: { checkInId } }, (data) => {
    if (!data) return data;
    // With older pages still to load, the comment belongs behind them: it shows once they do.
    if (data.comments.pageInfo.hasNextPage) return data;
    if (data.comments.edges.some((edge) => edge.node.id === comment.id)) return data;
    appended = true;
    return {
      comments: {
        ...data.comments,
        edges: [
          ...data.comments.edges,
          { __typename: 'CommentEdge' as const, cursor: `local-${comment.id}`, node: comment },
        ],
      },
    };
  });
  return appended;
}

/**
 * Writes a comment (CMT-1). The answer carries the comment and the check-in's new counters, which
 * the cache applies; the comment joins the list when it is complete. `send` rejects with the
 * server's error so the composer can show the right message. A repeat of an identical comment
 * within the server's window is `VALIDATION_FAILED` (`Duplicate`), so a retry never double-posts.
 */
export function useAddComment(checkInId: string) {
  const client = useApolloClient();
  const [sending, setSending] = useState(false);
  const send = useCallback(
    async (body: string): Promise<{ shown: boolean }> => {
      setSending(true);
      try {
        const result = await client.mutate({
          mutation: AddCommentDocument,
          variables: { input: { checkInId, body } },
        });
        const added = result.data?.addComment;
        if (!added) throw new Error('addComment answer missing');
        return { shown: appendComment(client, checkInId, added.comment) };
      } finally {
        setSending(false);
      }
    },
    [client, checkInId],
  );
  return { send, sending };
}

/**
 * Deletes a comment (CMT-5). The server decides who may (`viewerCanDelete`). The comment leaves
 * the cached list and the check-in's counters come from the answer. A comment that is already gone
 * (`NOT_FOUND` for it, not for the check-in) leaves the list as well.
 */
export function useDeleteComment() {
  const client = useApolloClient();
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const forget = useCallback(
    (commentId: string) => {
      client.cache.modify({
        fields: {
          comments(existing, { readField }) {
            const connection = existing as { edges: readonly { node: never }[] } | undefined;
            if (!connection) return existing;
            return {
              ...connection,
              edges: connection.edges.filter((edge) => readField('id', edge.node) !== commentId),
            };
          },
        },
      });
      client.cache.evict({ id: client.cache.identify({ __typename: 'Comment', id: commentId }) });
      client.cache.gc();
    },
    [client],
  );

  const remove = useCallback(
    async (commentId: string): Promise<boolean> => {
      setDeleting(true);
      setError(null);
      try {
        await client.mutate({
          mutation: DeleteCommentDocument,
          variables: { input: { commentId } },
          update: () => forget(commentId),
        });
        return true;
      } catch (failure) {
        if (normalizeError(failure).code === 'NOT_FOUND') forget(commentId);
        setError(failure ?? new Error('deleteComment failed'));
        return false;
      } finally {
        setDeleting(false);
      }
    },
    [client, forget],
  );

  return { remove, deleting, error, clearError: () => setError(null) };
}
