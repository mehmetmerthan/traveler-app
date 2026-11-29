import { useQuery } from '@apollo/client/react';

import { UnreadNotificationCountDocument } from './notification-operations';

/**
 * The number on the Home bell (NTF-5): the server's `unreadNotificationCount`, never a list
 * length. It is asked again whenever the bell's screen is focused (see `NotificationBell`),
 * after a notification is marked read (the mutation writes the answer) and when a push arrives
 * (`PushBridge`). A failure only hides the number; the bell itself still works.
 */
export function useUnreadNotificationCount() {
  const query = useQuery(UnreadNotificationCountDocument, { fetchPolicy: 'cache-and-network' });
  return { count: query.data?.unreadNotificationCount ?? 0, refetch: query.refetch };
}
