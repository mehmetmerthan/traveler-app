import Constants from 'expo-constants';
import * as Notifications from 'expo-notifications';
import { AndroidImportance } from 'expo-notifications';
import { Platform } from 'react-native';

import { i18n } from '../i18n';
import { parsePushPayload, type PushPayload, type PushService } from './push-port';

const channelId = 'default';

/** The project id the Expo push service needs; empty until the owner links an EAS project (H-003). */
function projectId(): string | undefined {
  const extra = Constants.expoConfig?.extra as { eas?: { projectId?: string } } | undefined;
  return extra?.eas?.projectId ?? Constants.easConfig?.projectId ?? undefined;
}

function payloadOf(notification: Notifications.Notification): PushPayload | null {
  return parsePushPayload(notification.request.content.data);
}

/** The adapter over `expo-notifications`. The only file that calls it for push. */
export function createExpoPushService(): PushService {
  let prepared = false;
  return {
    async prepare() {
      if (prepared) return;
      prepared = true;
      // A banner and a list entry while the app is open; no sound and no icon badge (the bell
      // carries the count).
      Notifications.setNotificationHandler({
        handleNotification: async () => ({
          shouldShowBanner: true,
          shouldShowList: true,
          shouldPlaySound: false,
          shouldSetBadge: false,
        }),
      });
      if (Platform.OS === 'android') {
        // Android 13 and newer show the permission dialog only once a channel exists.
        await Notifications.setNotificationChannelAsync(channelId, {
          name: i18n.t('notifications.channelName'),
          importance: AndroidImportance.DEFAULT,
        });
      }
    },

    async getToken() {
      const id = projectId();
      if (!id) return null;
      try {
        const token = await Notifications.getExpoPushTokenAsync({ projectId: id });
        return token.data || null;
      } catch {
        // No Firebase or APNs configuration, a simulator, or no network: no token this time.
        return null;
      }
    },

    onTokenChange(listener) {
      const subscription = Notifications.addPushTokenListener(() => listener());
      return () => subscription.remove();
    },

    onReceived(listener) {
      const subscription = Notifications.addNotificationReceivedListener((notification) =>
        listener(payloadOf(notification)),
      );
      return () => subscription.remove();
    },

    onTap(listener) {
      const subscription = Notifications.addNotificationResponseReceivedListener((response) => {
        const payload = payloadOf(response.notification);
        if (payload) listener(payload);
      });
      return () => subscription.remove();
    },

    async takeLaunchTap() {
      const response = await Notifications.getLastNotificationResponseAsync();
      if (!response) return null;
      await Notifications.clearLastNotificationResponseAsync();
      return payloadOf(response.notification);
    },
  };
}
