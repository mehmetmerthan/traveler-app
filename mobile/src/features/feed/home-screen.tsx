import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { ChallengesEntry } from '@/features/challenges/challenges-entry';
import { NotificationBell } from '@/features/notifications/notification-bell';
import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import { Screen, ScreenHeader, useTheme } from '@/ui';

/** Home tab: the wordmark with the notification bell, the Challenges entry and the feed. */
export function HomeScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <Screen edges={['top']} testID="screen-home">
      <ScreenHeader title="Gezgin" variant="display" trailing={<NotificationBell />} />
      <View style={{ gap: spacing.lg }}>
        <ChallengesEntry />
        <PlaceholderScreen
          id="home"
          icon="map-marker-path"
          embedded
          actions={[
            {
              label: t('shell.discoverPlaces'),
              href: routes.explore,
              icon: 'compass-outline',
              variant: 'secondary',
            },
          ]}
        />
      </View>
    </Screen>
  );
}
