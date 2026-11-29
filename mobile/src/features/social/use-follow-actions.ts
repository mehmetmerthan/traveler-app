import { useApolloClient } from '@apollo/client/react';
import type { TypedDocumentNode } from '@apollo/client';
import { useCallback, useRef, useState } from 'react';

import type { FollowPayloadFieldsFragment } from '@/graphql/graphql';
import { normalizeError } from '@/lib/api';

import { applyFollowResult, type FollowKind } from './follow-cache';
import {
  AcceptFollowRequestDocument,
  CancelFollowRequestDocument,
  FollowDocument,
  RelationshipFieldFragment,
  RejectFollowRequestDocument,
  RemoveFollowerDocument,
  UnfollowDocument,
} from './follow-operations';

type FollowMutation = TypedDocumentNode<
  Record<string, FollowPayloadFieldsFragment>,
  { input: { userId: string } }
>;

/** What each action calls on the server: the document and the field its answer sits under. */
const mutations: Record<FollowKind, { document: unknown; field: string }> = {
  follow: { document: FollowDocument, field: 'follow' },
  unfollow: { document: UnfollowDocument, field: 'unfollow' },
  removeFollower: { document: RemoveFollowerDocument, field: 'removeFollower' },
  cancelRequest: { document: CancelFollowRequestDocument, field: 'cancelFollowRequest' },
  accept: { document: AcceptFollowRequestDocument, field: 'acceptFollowRequest' },
  reject: { document: RejectFollowRequestDocument, field: 'rejectFollowRequest' },
};

export type FollowResult =
  | { ok: true }
  | {
      ok: false;
      /** Another operation of this control is still running: nothing was sent. */
      skipped?: boolean;
      error: unknown;
      code: ReturnType<typeof normalizeError>['code'];
    };

/**
 * The follow operations of one control (a button, a row, a profile). `run` sends the mutation
 * and lets the cache take the answer: the relationship, the counts and the lists come from the
 * payload, never from a guess here (API_CONTRACT 7). One operation at a time; a second press
 * while one is pending does nothing. Every operation is idempotent on the server, so pressing
 * again after a lost answer is safe.
 */
export function useFollowActions() {
  const client = useApolloClient();
  const [pending, setPending] = useState<FollowKind | null>(null);
  const busy = useRef(false);

  const run = useCallback(
    async (kind: FollowKind, userId: string): Promise<FollowResult> => {
      if (busy.current) return { ok: false, skipped: true, error: null, code: 'UNKNOWN' };
      busy.current = true;
      setPending(kind);
      const userRef = { __typename: 'User', id: userId };
      const stateBefore = client.cache.readFragment({
        id: client.cache.identify(userRef),
        fragment: RelationshipFieldFragment,
      }) as { viewerRelationship?: string } | null;
      const { document, field } = mutations[kind];
      try {
        await client.mutate({
          mutation: document as FollowMutation,
          variables: { input: { userId } },
          update: (cache, result) => {
            const payload = result.data?.[field];
            if (!payload) return;
            const after = cache.readFragment({
              id: cache.identify(userRef),
              fragment: RelationshipFieldFragment,
            }) as { viewerRelationship?: string } | null;
            applyFollowResult(
              cache,
              kind,
              userId,
              payload,
              !!stateBefore && stateBefore.viewerRelationship !== after?.viewerRelationship,
            );
          },
        });
        return { ok: true };
      } catch (error) {
        return { ok: false, error, code: normalizeError(error).code };
      } finally {
        busy.current = false;
        setPending(null);
      }
    },
    [client],
  );

  return { run, pending };
}
