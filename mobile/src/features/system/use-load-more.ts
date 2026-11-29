import { useCallback, useRef, useState } from 'react';

/**
 * Next-page loading for a cursor-paged list: one request at a time, the error of the last
 * attempt kept so the list can offer a retry under the items that are already loaded. The
 * caller passes Apollo's `fetchMore` bound to the query and the paging state of the connection.
 */
export function useLoadMore(
  fetchMore: (options: { variables: { after: string } }) => Promise<unknown>,
  hasNextPage: boolean,
  endCursor: string | null | undefined,
) {
  const [loadingMore, setLoadingMore] = useState(false);
  const [moreError, setMoreError] = useState<unknown>(null);
  const inFlight = useRef(false);

  const loadMore = useCallback(async () => {
    if (inFlight.current || !hasNextPage || !endCursor) return;
    inFlight.current = true;
    setLoadingMore(true);
    setMoreError(null);
    try {
      await fetchMore({ variables: { after: endCursor } });
    } catch (error) {
      setMoreError(error ?? new Error('fetchMore failed'));
    } finally {
      inFlight.current = false;
      setLoadingMore(false);
    }
  }, [fetchMore, hasNextPage, endCursor]);

  return { loadMore, loadingMore, moreError };
}
