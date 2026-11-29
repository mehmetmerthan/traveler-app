import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { routes } from '@/lib/routes';
import { CounterBadge, IconButton, useTheme } from '@/ui';

import { useUnreadNotificationCount } from './use-unread-count';

/** Top-right entry point of Home to the Notification center (NAV-3), with the unread count. */
export function NotificationBell() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  // Home asks the server again whenever it is focused (see `HomeScreen`); the query is shared.
  const { count: unread } = useUnreadNotificationCount();

  return (
    <View>
      <IconButton
        testID="notification-bell"
        icon="bell-outline"
        label={
          unread > 0 ? t('shell.notificationsUnread', { count: unread }) : t('shell.notifications')
        }
        onPress={() => router.push(routes.notifications)}
      />
      {unread > 0 ? (
        <View
          pointerEvents="none"
          style={{ position: 'absolute', top: spacing.xxs, right: spacing.xxs }}
        >
          <CounterBadge count={unread} testID="notification-badge" />
        </View>
      ) : null}
    </View>
  );
}
