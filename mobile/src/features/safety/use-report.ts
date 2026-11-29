import { useApolloClient } from '@apollo/client/react';
import { useCallback, useRef, useState } from 'react';

import { normalizeError } from '@/lib/api';

import type { ReportReason } from '@/graphql/graphql';

import type { ReportTarget } from './report-model';
import { ReportContentDocument } from './safety-operations';

export type ReportOutcome =
  /** `already` is the server's `alreadyReported`: a success shown with its own wording. */
  | { ok: true; already: boolean }
  | {
      ok: false;
      skipped?: boolean;
      error: unknown;
      code: ReturnType<typeof normalizeError>['code'];
    };

/**
 * Sends one report (BR-20.1). The server keeps one open report per reporter and target, so a
 * second send (a retry after a lost answer, a second tap on another day) answers the existing one
 * with `alreadyReported: true`; that is a success. The note is trimmed and left out when empty.
 */
export function useReport() {
  const client = useApolloClient();
  const [sending, setSending] = useState(false);
  const busy = useRef(false);

  const send = useCallback(
    async (target: ReportTarget, reason: ReportReason, note: string): Promise<ReportOutcome> => {
      if (busy.current) return { ok: false, skipped: true, error: null, code: 'UNKNOWN' };
      busy.current = true;
      setSending(true);
      const trimmed = note.trim();
      try {
        const result = await client.mutate({
          mutation: ReportContentDocument,
          variables: {
            input: {
              targetType: target.type,
              targetId: target.id,
              reason,
              ...(trimmed ? { note: trimmed } : {}),
            },
          },
        });
        const payload = result.data?.reportContent;
        if (!payload) throw new Error('reportContent answer missing');
        return { ok: true, already: payload.alreadyReported };
      } catch (error) {
        return { ok: false, error, code: normalizeError(error).code };
      } finally {
        busy.current = false;
        setSending(false);
      }
    },
    [client],
  );

  return { send, sending };
}
