import { ApolloLink } from '@apollo/client';
import { Observable, type Subscription } from 'rxjs';

import type { AuthSession } from './auth-session';
import { hasUnauthenticatedError } from './errors';

/**
 * Apollo link that attaches `Authorization: Bearer <access token>` and, when the server
 * answers UNAUTHENTICATED, refreshes ONCE (shared by concurrent requests) and replays the
 * operation once. If the session is over, the original UNAUTHENTICATED answer is delivered,
 * which the normalizer turns into an `UNAUTHENTICATED` error.
 */
export function createAuthLink(session: AuthSession): ApolloLink {
  return new ApolloLink((operation, forward) => {
    return new Observable<ApolloLink.Result>((subscriber) => {
      let inner: Subscription | undefined;
      let cancelled = false;

      const send = (token: string | null, mayRefresh: boolean) => {
        operation.setContext(({ headers }: { headers?: Record<string, string> }) => {
          const { authorization: _previous, ...rest } = headers ?? {};
          return { headers: token ? { ...rest, authorization: `Bearer ${token}` } : rest };
        });
        inner = forward(operation).subscribe({
          next: (result) => {
            if (mayRefresh && hasUnauthenticatedError(result.errors)) {
              inner?.unsubscribe();
              void refreshAndReplay(token, result);
              return;
            }
            subscriber.next(result);
          },
          error: (error: unknown) => subscriber.error(error),
          complete: () => subscriber.complete(),
        });
      };

      async function refreshAndReplay(usedToken: string | null, original: ApolloLink.Result) {
        let fresh: string | null = null;
        try {
          fresh = await session.refresh(usedToken);
        } catch (error) {
          if (!cancelled) subscriber.error(error);
          return;
        }
        if (cancelled) return;
        if (fresh) {
          send(fresh, false);
        } else {
          subscriber.next(original);
          subscriber.complete();
        }
      }

      session.getAccessToken().then(
        (token) => {
          if (!cancelled) send(token, true);
        },
        () => {
          if (!cancelled) send(null, true);
        },
      );

      return () => {
        cancelled = true;
        inner?.unsubscribe();
      };
    });
  });
}
