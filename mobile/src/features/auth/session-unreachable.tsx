import { useState } from 'react';

import { ErrorState, Screen } from '@/ui';
import { useTranslation } from 'react-i18next';

/**
 * Shown at startup when the stored session could not be checked because the server was
 * unreachable. The tokens stay; retrying asks again. Nothing here signs the user out.
 */
export function SessionUnreachable({ onRetry }: { onRetry: () => Promise<void> }) {
  const { t } = useTranslation();
  const [retrying, setRetrying] = useState(false);

  async function retry() {
    if (retrying) return;
    setRetrying(true);
    try {
      await onRetry();
    } finally {
      setRetrying(false);
    }
  }

  return (
    <Screen testID="screen-sessionUnreachable" scroll={false}>
      <ErrorState
        offline
        title={t('auth.unreachable.title')}
        message={t('auth.unreachable.body')}
        retrying={retrying}
        onRetry={() => void retry()}
      />
    </Screen>
  );
}
