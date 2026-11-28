import { useQuery } from '@apollo/client/react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { DevGalleryLink } from '@/features/dev/dev-gallery-link';
import { useIsOffline, useOnReconnect } from '@/lib/connectivity';
import { ErrorState, Screen, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import { ApiErrorState } from './api-error-state';
import { PingQuery } from './system-queries';

/**
 * Sample screen proving the typed API path end to end: generated document -> Apollo -> UI,
 * built only from the shared component library. It shows every data state: loading, content,
 * offline (no connection, nothing to show) and error with retry. It refetches by itself when
 * the connection returns.
 */
export function SystemStatusScreen() {
  const { t } = useTranslation();
  const { data, loading, error, refetch } = useQuery(PingQuery);
  const offline = useIsOffline();
  const { spacing } = useTheme();

  useOnReconnect(() => {
    if (!data) void refetch().catch(() => undefined);
  });

  return (
    <Screen>
      <View
        style={{ flex: 1, justifyContent: 'center', gap: spacing.md, paddingTop: spacing.xxxl }}
      >
        <Text variant="display" accessibilityRole="header">
          {t('system.title')}
        </Text>
        <Text variant="bodyLarge" color="textSecondary">
          {t('system.subtitle')}
        </Text>

        {data ? (
          <View style={{ gap: spacing.xs }}>
            <Text testID="system-connected">{t('system.connected', { message: data.ping })}</Text>
            <Text testID="system-version">
              {t('system.serverVersion', { version: data.appInfo.serverVersion })}
            </Text>
          </View>
        ) : offline ? (
          <ErrorState
            testID="system-offline"
            offline
            message={t('ui.offline.retryBody')}
            onRetry={() => void refetch().catch(() => undefined)}
          />
        ) : loading ? (
          <SkeletonGroup accessibilityLabel={t('system.loading')} style={{ gap: spacing.sm }}>
            <Text>{t('system.loading')}</Text>
            <Skeleton />
            <Skeleton width="60%" />
          </SkeletonGroup>
        ) : (
          <ApiErrorState
            title={t('system.errorTitle')}
            error={error}
            onRetry={() => void refetch().catch(() => undefined)}
          />
        )}

        <DevGalleryLink />
      </View>
    </Screen>
  );
}
