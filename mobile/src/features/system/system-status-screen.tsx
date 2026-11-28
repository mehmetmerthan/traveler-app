import { useQuery } from '@apollo/client/react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { DevGalleryLink } from '@/features/dev/dev-gallery-link';
import { ErrorState, Screen, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import { PingQuery } from './system-queries';

/**
 * Sample screen proving the typed API path end to end: generated document -> Apollo -> UI,
 * built only from the shared component library.
 */
export function SystemStatusScreen() {
  const { t } = useTranslation();
  const { data, loading, refetch } = useQuery(PingQuery);
  const { spacing } = useTheme();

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
        ) : loading ? (
          <SkeletonGroup accessibilityLabel={t('system.loading')} style={{ gap: spacing.sm }}>
            <Text>{t('system.loading')}</Text>
            <Skeleton />
            <Skeleton width="60%" />
          </SkeletonGroup>
        ) : (
          <ErrorState
            title={t('system.errorTitle')}
            message={t('system.errorBody')}
            onRetry={() => void refetch()}
          />
        )}

        <DevGalleryLink />
      </View>
    </Screen>
  );
}
