import { useTranslation } from 'react-i18next';

import { normalizeError, useErrorMessage } from '@/lib/api';
import { useIsOffline } from '@/lib/connectivity';
import { ErrorState } from '@/ui';

export type ApiErrorStateProps = {
  /** Whatever the query or mutation failed with (normalized here). */
  error: unknown;
  onRetry: () => void;
  retrying?: boolean;
  /** Overrides the generic title. */
  title?: string;
  testID?: string;
};

/**
 * The standard failed-query panel: a localized message for the error code (never raw server
 * text), an offline presentation when the device has no connection or the request never
 * reached the server, and a retry action. Retrying is always safe (API_CONTRACT section 6).
 */
export function ApiErrorState({ error, onRetry, retrying, title, testID }: ApiErrorStateProps) {
  const { t } = useTranslation();
  const message = useErrorMessage();
  const offlineDevice = useIsOffline();
  const offline = offlineDevice || normalizeError(error).code === 'NETWORK_ERROR';
  return (
    <ErrorState
      testID={testID}
      title={title ?? (offline ? t('ui.offline.title') : undefined)}
      message={offline && offlineDevice ? t('ui.offline.retryBody') : message(error)}
      offline={offline}
      onRetry={onRetry}
      retrying={retrying}
    />
  );
}
