import type { ApolloClient } from '@apollo/client';
import { useApolloClient } from '@apollo/client/react';
import { router } from 'expo-router';
import { useCallback, useState } from 'react';

import { useSession } from '@/features/auth/session-store';
import { routes } from '@/lib/routes';

import { notificationHref, type NotificationItem } from './notification-model';
import {
  MarkAllNotificationsReadDocument,
  MarkNotificationReadDocument,
  NotificationDocument,
  UnreadNotificationCountDocument,
} from './notification-operations';

/** Writes the server's unread count where the Home bell reads it. */
function writeUnreadCount(client: ApolloClient, count: number) {
  client.writeQuery({
    query: UnreadNotificationCountDocument,
    data: { unreadNotificationCount: count },
  });
}

/**
 * Asks the server again for what a new notification changes: the bell count and, when the
 * center is open, its list. Only queries that are running are refetched; nothing else is touched.
 */
export function refreshNotificationState(client: ApolloClient) {
  for (const query of client.getObservableQueries('active')) {
    if (query.queryName === 'UnreadNotificationCount' || query.queryName === 'Notifications') {
      void query.refetch().catch(() => undefined);
    }
  }
}

/** Marks one notification read; the answer carries the new unread count for the bell. */
export function useMarkNotificationRead() {
  const client = useApolloClient();
  return useCallback(
    async (notificationId: string) => {
      try {
        const result = await client.mutate({
          mutation: MarkNotificationReadDocument,
          variables: { input: { notificationId } },
          fetchPolicy: 'no-cache',
        });
        const payload = result.data?.markNotificationRead;
        if (!payload) return;
        // The notification leaves "unread" in every list that holds it (one normalized entry).
        client.cache.modify({
          id: client.cache.identify({ __typename: 'Notification', id: notificationId }),
          fields: {
            isRead: () => payload.notification.isRead,
            readAt: () => payload.notification.readAt,
          },
        });
        writeUnreadCount(client, payload.unreadCount);
      } catch {
        // Reading is a convenience: the row stays unread and the next refresh shows the truth.
      }
    },
    [client],
  );
}

/** Marks everything read (NTF-6). Rejects with the failure so the screen can say why. */
export function useMarkAllNotificationsRead() {
  const client = useApolloClient();
  const [marking, setMarking] = useState(false);
  const markAll = useCallback(async () => {
    setMarking(true);
    try {
      const result = await client.mutate({
        mutation: MarkAllNotificationsReadDocument,
        fetchPolicy: 'no-cache',
      });
      const payload = result.data?.markAllNotificationsRead;
      if (!payload) return;
      const readAt = new Date().toISOString();
      // Every notification the cache holds is read now.
      for (const key of Object.keys(client.cache.extract() as Record<string, unknown>)) {
        if (!key.startsWith('Notification:')) continue;
        client.cache.modify({
          id: key,
          fields: {
            isRead: () => true,
            readAt: (current: string | null) => current ?? readAt,
          },
        });
      }
      writeUnreadCount(client, payload.unreadCount);
    } finally {
      setMarking(false);
    }
  }, [client]);
  return { markAll, marking };
}

/**
 * Opens what a notification is about (NTF-4): marks it read (without waiting for the server)
 * and navigates to its target. Used by a row of the center and by a push tap.
 */
export function useOpenNotification() {
  const { userId } = useSession();
  const markRead = useMarkNotificationRead();
  return useCallback(
    (notification: NotificationItem) => {
      if (!notification.isRead) void markRead(notification.id);
      const href = notificationHref(notification, userId);
      if (href) router.push(href);
    },
    [markRead, userId],
  );
}

/**
 * Opens the notification a push message announced: it is read through `notification(id)` (the
 * push carries only its id), then opened like a tap in the list. When the server no longer
 * lists it (deleted, a blocked actor) or cannot be reached, the center opens instead.
 */
export function useOpenPushTarget(client: ApolloClient) {
  const open = useOpenNotification();
  return useCallback(
    async (notificationId: string) => {
      try {
        const result = await client.query({
          query: NotificationDocument,
          variables: { id: notificationId },
          fetchPolicy: 'network-only',
        });
        if (!result.data) throw new Error('empty');
        open(result.data.notification);
      } catch {
        router.push(routes.notifications);
      }
    },
    [client, open],
  );
}
