import { ApolloClient } from '@apollo/client';
import { MockLink } from '@apollo/client/testing';
import path from 'node:path';

import * as Notifications from 'expo-notifications';
import { act, fireEvent, renderRouter, screen, waitFor } from 'expo-router/testing-library';

import { OwnProfileDocument } from '@/features/profile/profile-operations';
import { ownProfileData } from '@/features/profile/test-utils';
import { HomeFeedDocument } from '@/features/feed/feed-operations';
import { connectionFixture } from '@/features/checkin/test-utils';
import { UserProfileDocument } from '@/features/social/follow-operations';
import { otherUserFixture } from '@/features/social/test-utils';
import { createAppCache } from '@/lib/apollo';
import { preloadRoutes } from '@/features/shell/preload-routes';
import { initI18n } from '@/lib/i18n';

import { useSessionStore } from '../auth/session-store';
import { createTestRuntime as mockCreateTestRuntime } from '../auth/test-utils';
import {
  MarkNotificationReadDocument,
  NotificationDocument,
  NotificationsDocument,
} from './notification-operations';
import { notificationsByType, notificationsPage, unreadCountMock } from './test-utils';

initI18n('en');

let mockClient: ApolloClient | undefined;
jest.mock('../auth/api-runtime', () => ({
  createAppApiRuntime: () => mockCreateTestRuntime({ client: mockClient }),
}));
jest.mock('@/ui/theme/fonts', () => ({
  useAppFonts: () => ({ ready: true, failed: false }),
}));
jest.mock('expo-splash-screen', () => ({
  preventAutoHideAsync: jest.fn(() => Promise.resolve()),
  hideAsync: jest.fn(() => Promise.resolve()),
}));

// Absolute and derived from this file (TESTING section 7).
const appRoot = path.resolve(__dirname, '../../../app');
preloadRoutes(appRoot);

const mocked = jest.mocked(Notifications);

beforeEach(() => {
  jest.clearAllMocks();
  mocked.getLastNotificationResponseAsync.mockResolvedValue(null);
});
afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
  mockClient = undefined;
});

function serve(mocks: object[]) {
  mockClient = new ApolloClient({
    link: new MockLink(
      [
        {
          request: { query: OwnProfileDocument },
          result: { data: ownProfileData() },
        },
        {
          request: { query: HomeFeedDocument, variables: {} },
          result: { data: { homeFeed: connectionFixture([] as never, null) } },
        },
        unreadCountMock(2),
        ...mocks,
      ].map((mock) => ({ ...mock, maxUsageCount: Number.POSITIVE_INFINITY })) as never,
    ),
    cache: createAppCache(),
  });
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
}

const follower = notificationsByType.NEW_FOLLOWER;
const oneNotification = {
  request: { query: NotificationDocument, variables: { id: follower.id } },
  result: { data: { notification: follower } },
};
const markRead = {
  request: {
    query: MarkNotificationReadDocument,
    variables: { input: { notificationId: follower.id } },
  },
  result: {
    data: {
      markNotificationRead: {
        __typename: 'MarkNotificationReadPayload',
        notification: {
          __typename: 'Notification',
          id: follower.id,
          readAt: '2026-11-29T11:00:00Z',
          isRead: true,
        },
        unreadCount: 1,
      },
    },
  },
};
const profile = {
  request: { query: UserProfileDocument, variables: { userId: 'user-9' } },
  result: { data: { user: otherUserFixture('user-9') } },
};

const responseFor = (notificationId: string) =>
  ({
    notification: { request: { content: { data: { notificationId, type: 'NEW_FOLLOWER' } } } },
    actionIdentifier: 'expo.modules.notifications.actions.DEFAULT',
  }) as never;

describe('push in the whole app', () => {
  it('never shows the permission dialog at cold start, and leaves the badge to the server', async () => {
    serve([]);
    await renderRouter(appRoot, { initialUrl: '/' });
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
    expect(await screen.findByTestId('notification-badge')).toHaveTextContent('2');
    expect(mocked.requestPermissionsAsync).not.toHaveBeenCalled();
    expect(mocked.getExpoPushTokenAsync).not.toHaveBeenCalled();
  });

  it('opens the notification that launched the app (cold start)', async () => {
    mocked.getLastNotificationResponseAsync.mockResolvedValue(responseFor(follower.id));
    serve([oneNotification, markRead, profile]);
    await renderRouter(appRoot, { initialUrl: '/' });
    expect(await screen.findByTestId('screen-user')).toBeTruthy();
    expect(screen).toHavePathname('/user/user-9');
    expect(mocked.clearLastNotificationResponseAsync).toHaveBeenCalledTimes(1);
  });

  it('opens the notification of a push that is tapped while the app runs (warm start)', async () => {
    serve([oneNotification, markRead, profile]);
    await renderRouter(appRoot, { initialUrl: '/' });
    await screen.findByTestId('screen-home');
    await waitFor(() => expect(mocked.addNotificationResponseReceivedListener).toHaveBeenCalled());
    const listener = mocked.addNotificationResponseReceivedListener.mock.calls[0][0];
    await act(async () => listener(responseFor(follower.id)));
    expect(await screen.findByTestId('screen-user')).toBeTruthy();
    expect(screen).toHavePathname('/user/user-9');
  });

  it('opens the center from the bell and lists the notifications', async () => {
    serve([
      {
        request: { query: NotificationsDocument, variables: {} },
        result: { data: { notifications: notificationsPage([follower], null) } },
      },
    ]);
    await renderRouter(appRoot, { initialUrl: '/' });
    await fireEvent.press(await screen.findByTestId('notification-bell'));
    expect(await screen.findByTestId('screen-notifications')).toBeTruthy();
    expect(screen).toHavePathname('/notifications');
    expect(await screen.findByTestId(`notification-${follower.id}`)).toBeTruthy();
  });
});
