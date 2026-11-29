import { useApolloClient } from '@apollo/client/react';
import { useCallback, useRef, useState } from 'react';

import { normalizeError } from '@/lib/api';

import { dropFromBlockedList, forgetBlockedUser } from './block-cache';
import { BlockUserDocument, UnblockUserDocument } from './safety-operations';

export type BlockResult =
  | { ok: true }
  | {
      ok: false;
      skipped?: boolean;
      error: unknown;
      code: ReturnType<typeof normalizeError>['code'];
    };

/**
 * Blocking and unblocking (BR-12.9). One operation at a time; both are idempotent on the server,
 * so asking again after a lost answer is safe. A block leaves nothing of the user in the cache
 * (see `forgetBlockedUser`); an unblock takes them off the blocked list. `NOT_FOUND` for either
 * means the person is no longer available (unknown, suspended, or the other side blocked the
 * viewer; the server answers all alike): the caller shows the same neutral "no longer
 * available" line and the row goes, so nothing about the cause is revealed.
 */
export function useBlockActions() {
  const client = useApolloClient();
  const [pending, setPending] = useState<'block' | 'unblock' | null>(null);
  const busy = useRef(false);

  const run = useCallback(
    async (kind: 'block' | 'unblock', userId: string): Promise<BlockResult> => {
      if (busy.current) return { ok: false, skipped: true, error: null, code: 'UNKNOWN' };
      busy.current = true;
      setPending(kind);
      try {
        await client.mutate({
          mutation: kind === 'block' ? BlockUserDocument : UnblockUserDocument,
          variables: { input: { userId } },
          update: (cache) => {
            if (kind === 'block') forgetBlockedUser(cache, userId);
            else dropFromBlockedList(cache, userId);
          },
        });
        return { ok: true };
      } catch (error) {
        const code = normalizeError(error).code;
        if (code === 'NOT_FOUND') dropFromBlockedList(client.cache, userId);
        return { ok: false, error, code };
      } finally {
        busy.current = false;
        setPending(null);
      }
    },
    [client],
  );

  return { run, pending };
}
