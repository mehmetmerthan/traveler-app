import { graphql } from '@/graphql';

/**
 * One notification as the center shows it (API_CONTRACT section 11). The server sends no text:
 * the sentence is built on the client from `type` and the references. The actor is the minimal
 * person fragment; the check-in carries its place for the sentence.
 */
export const NotificationFieldsFragment = graphql(`
  fragment NotificationFields on Notification {
    id
    type
    target
    createdAt
    readAt
    isRead
    month
    actor {
      ...UserRowFields
    }
    checkIn {
      id
      place {
        id
        name
      }
    }
    comment {
      id
    }
    badge {
      id
      name
    }
    challenge {
      id
      title
    }
  }
`);

/** The viewer's notifications, newest first, one cursor page at a time. */
export const NotificationsDocument = graphql(`
  query Notifications($after: String) {
    notifications(first: 20, after: $after) {
      edges {
        cursor
        node {
          ...NotificationFields
        }
      }
      pageInfo {
        hasNextPage
        endCursor
      }
    }
  }
`);

/** One notification, for opening a push (its data holds `notificationId`). */
export const NotificationDocument = graphql(`
  query Notification($id: ID!) {
    notification(id: $id) {
      ...NotificationFields
    }
  }
`);

/** The number on the Home bell. The server counts exactly what the list shows. */
export const UnreadNotificationCountDocument = graphql(`
  query UnreadNotificationCount {
    unreadNotificationCount
  }
`);

export const MarkNotificationReadDocument = graphql(`
  mutation MarkNotificationRead($input: MarkNotificationReadInput!) {
    markNotificationRead(input: $input) {
      notification {
        id
        readAt
        isRead
      }
      unreadCount
    }
  }
`);

export const MarkAllNotificationsReadDocument = graphql(`
  mutation MarkAllNotificationsRead {
    markAllNotificationsRead {
      unreadCount
    }
  }
`);

export const RegisterPushTokenDocument = graphql(`
  mutation RegisterPushToken($input: RegisterPushTokenInput!) {
    registerPushToken(input: $input) {
      success
    }
  }
`);

export const UnregisterPushTokenDocument = graphql(`
  mutation UnregisterPushToken($input: UnregisterPushTokenInput!) {
    unregisterPushToken(input: $input) {
      success
    }
  }
`);
