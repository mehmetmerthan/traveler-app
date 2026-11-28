import { useCallback, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

import { useIsOffline, useOnReconnect } from '@/lib/connectivity';
import { ErrorState } from '@/ui';

import { ApiErrorState } from './api-error-state';

export type DataStateProps<T> = {
  /** What the query returned; `undefined` until it did. */
  data: T | undefined;
  loading: boolean;
  error: unknown;
  onRetry: () => void;
  /** Shown while the first answer is pending (a skeleton shaped like the content). */
  skeleton: ReactNode;
  /** Rendered once data exists, also when a later refresh failed (stale content beats an error). */
  children: (data: T) => ReactNode;
  testID?: string;
};

/**
 * The four states every data screen has: skeleton while loading, an offline or error panel with
 * a safe retry when nothing could be loaded, and the content once data exists. Refetches keep
 * showing the cached content. Refetches by itself when the connection returns (QLT-5).
 */
export function DataState<T>({
  data,
  loading,
  error,
  onRetry,
  skeleton,
  children,
  testID,
}: DataStateProps<T>) {
  const { t } = useTranslation();
  const offline = useIsOffline();
  useOnReconnect(() => {
    if (data === undefined) onRetry();
  });

  if (data !== undefined && data !== null) return <>{children(data)}</>;
  if (error) return <ApiErrorState testID={testID} error={error} onRetry={onRetry} />;
  if (offline && !loading) {
    return (
      <ErrorState testID={testID} offline message={t('ui.offline.retryBody')} onRetry={onRetry} />
    );
  }
  return <>{skeleton}</>;
}

/** Pull-to-refresh state for a `refetch` function: `refreshing` is true while it runs. */
export function useRefresh(refetch: () => Promise<unknown>) {
  const [refreshing, setRefreshing] = useState(false);
  const onRefresh = useCallback(() => {
    setRefreshing(true);
    refetch()
      .catch(() => undefined)
      .finally(() => setRefreshing(false));
  }, [refetch]);
  return { refreshing, onRefresh };
}
