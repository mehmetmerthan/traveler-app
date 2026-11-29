import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { Linking } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { i18n } from '@/lib/i18n';
import { routes } from '@/lib/routes';

import { NotificationBell } from './notification-bell';
import {
  MarkAllNotificationsReadDocument,
  MarkNotificationReadDocument,
  NotificationsDocument,
} from './notification-operations';
import { NotificationsScreen } from './notifications-screen';
import { PushProvider } from './push-context';
import {
  createFakePermission,
  createFakePushRuntime,
  notificationFixture,
  notificationsByType,
  notificationsPage,
  unreadCountMock,
} from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
}));

beforeEach(async () => {
  jest.clearAllMocks();
  await i18n.changeLanguage('en');
  await AsyncStorage.clear();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

type Fixture = ReturnType<typeof notificationFixture>;

const listMock = (nodes: Fixture[], next: string | null = null, after?: string) => ({
  request: { query: NotificationsDocument, variables: after ? { after } : {} },
  result: { data: { notifications: notificationsPage(nodes, next) } },
});

const markReadMock = (id: string, unreadCount: number) => ({
  request: { query: MarkNotificationReadDocument, variables: { input: { notificationId: id } } },
  result: {
    data: {
      markNotificationRead: {
        __typename: 'MarkNotificationReadPayload',
        notification: {
          __typename: 'Notification',
          id,
          readAt: '2026-11-29T11:00:00Z',
          isRead: true,
        },
        unreadCount,
      },
    },
  },
});

const markAllMock = () => ({
  request: { query: MarkAllNotificationsReadDocument },
  result: {
    data: {
      markAllNotificationsRead: {
        __typename: 'MarkAllNotificationsReadPayload',
        unreadCount: 0,
      },
    },
  },
});

/** The center inside a push runtime that has already been granted (no invitation shows). */
function center(permission: Parameters<typeof createFakePushRuntime>[1] = {}) {
  const registrationClient = { mutate: jest.fn(() => Promise.resolve({ data: {} })) };
  const fakes = createFakePushRuntime(registrationClient as never, permission);
  const ui = (
    <PushProvider value={fakes.runtime}>
      <NotificationBell />
      <NotificationsScreen />
    </PushProvider>
  );
  return { ...fakes, registrationClient, ui };
}

const rowIds = () =>
  screen.queryAllByTestId(/^notification-n-[a-z]+$/).map((row) => row.props.testID);

describe('notification center: content', () => {
  it('shows a skeleton, then every one of the eight types with its sentence and the unread state', async () => {
    const all = Object.values(notificationsByType);
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock(all), unreadCountMock(8)] as never });
    expect(screen.getByTestId('notifications-skeleton')).toBeTruthy();
    await view.release();
    await screen.findByTestId('notification-n-follower');

    expect(rowIds()).toEqual(all.map((n) => `notification-${n.id}`));
    expect(screen.queryByTestId('notifications-skeleton')).toBeNull();
    const text = (id: string) => screen.getByTestId(`notification-${id}`).props.accessibilityLabel;
    expect(text('n-follower')).toContain('Grace Hopper started following you');
    expect(text('n-request')).toContain('Grace Hopper wants to follow you');
    expect(text('n-accepted')).toContain('Grace Hopper accepted your follow request');
    expect(text('n-liked')).toContain('Grace Hopper liked your check-in at Galata Tower');
    expect(text('n-commented')).toContain(
      'Grace Hopper commented on your check-in at Galata Tower',
    );
    expect(text('n-badge')).toContain('You earned the Explorer badge');
    expect(text('n-challenge')).toContain('You completed the challenge Five cities');
    expect(text('n-champion')).toContain('You were the champion of October 2026');
    expect(text('n-follower')).toContain('Unread');
    expect(screen.getByTestId('notification-n-follower-unread')).toBeTruthy();
  });

  it('shows the sentences in Turkish', async () => {
    await i18n.changeLanguage('tr');
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [listMock([notificationsByType.NEW_FOLLOWER])] as never,
    });
    await view.release();
    expect(await screen.findByText('Grace Hopper seni takip etmeye başladı')).toBeTruthy();
    expect(screen.getByText('Tümünü okundu işaretle')).toBeTruthy();
  });

  it('draws a read notification plainly, without the unread dot', async () => {
    const read = notificationFixture('n-read', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
      isRead: true,
      readAt: '2026-11-29T10:30:00Z',
    });
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock([read])] as never });
    await view.release();
    await screen.findByTestId('notification-n-read');
    expect(screen.queryByTestId('notification-n-read-unread')).toBeNull();
    expect(screen.getByTestId('notification-n-read').props.accessibilityLabel).not.toContain(
      'Unread',
    );
  });

  it('shows a neutral row for an unknown type and does not navigate', async () => {
    const unknown = notificationFixture('n-new', 'SOMETHING_NEW', { target: 'MOON', isRead: true });
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock([unknown])] as never });
    await view.release();
    await fireEvent.press(await screen.findByTestId('notification-n-new'));
    expect(screen.getByText('You have a new notification')).toBeTruthy();
    expect(router.push).not.toHaveBeenCalled();
  });
});

describe('notification center: opening', () => {
  const cases: [string, keyof typeof notificationsByType, unknown][] = [
    ['a new follower opens the profile', 'NEW_FOLLOWER', routes.user('user-9')],
    ['a follow request opens the requests', 'FOLLOW_REQUEST', routes.followRequests],
    ['an accepted request opens the profile', 'FOLLOW_REQUEST_ACCEPTED', routes.user('user-9')],
    ['a like opens the check-in', 'CHECKIN_LIKED', routes.checkIn('c1')],
    [
      'a comment opens the check-in at that comment',
      'CHECKIN_COMMENTED',
      routes.checkIn('c1', { commentId: 'm1' }),
    ],
    ['a badge opens the badge', 'BADGE_EARNED', routes.badge('badge-1')],
    ['a completed challenge opens the challenges', 'CHALLENGE_COMPLETED', routes.challenges],
    ['a monthly champion opens the leaderboard', 'MONTHLY_CHAMPION', routes.leaderboard],
  ];

  it.each(cases)('%s, and marks it read', async (_name, type, href) => {
    const notification = notificationsByType[type];
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [listMock([notification]), markReadMock(notification.id, 0)] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId(`notification-${notification.id}`));
    expect(router.push).toHaveBeenCalledWith(href);
    await view.release();
    await waitFor(() =>
      expect(screen.queryByTestId(`notification-${notification.id}-unread`)).toBeNull(),
    );
  });

  it('opens the own profile tab when the actor is the viewer', async () => {
    const own = notificationFixture('n-self', 'NEW_FOLLOWER', {
      actor: { ...notificationsByType.NEW_FOLLOWER.actor, id: 'user-1' },
    });
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [listMock([own]), markReadMock('n-self', 0)] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('notification-n-self'));
    expect(router.push).toHaveBeenCalledWith(routes.profile);
  });

  it('does not ask the server again for a notification that is already read', async () => {
    const read = notificationFixture('n-read', 'CHECKIN_LIKED', {
      ...notificationsByType.CHECKIN_LIKED,
      id: 'n-read',
      isRead: true,
      readAt: '2026-11-29T10:30:00Z',
    });
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock([read])] as never });
    await view.release();
    await fireEvent.press(await screen.findByTestId('notification-n-read'));
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('c1'));
    expect(view.gate.held()).toBe(false);
  });
});

describe('unread badge and mark all read', () => {
  it('shows the server count on the bell, never the length of the list', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [listMock([notificationsByType.NEW_FOLLOWER]), unreadCountMock(7)] as never,
    });
    await view.release();
    expect(await screen.findByTestId('notification-badge')).toHaveTextContent('7');
    expect(screen.getByTestId('notification-bell').props.accessibilityLabel).toBe(
      'Notifications, 7 unread',
    );
  });

  it('shows no badge at zero', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock([]), unreadCountMock(0)] as never });
    await view.release();
    await screen.findByTestId('notifications-empty');
    expect(screen.queryByTestId('notification-badge')).toBeNull();
    expect(screen.getByTestId('notification-bell').props.accessibilityLabel).toBe('Notifications');
  });

  it('lowers the badge with the count the server answers when one is read', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [
        listMock([notificationsByType.NEW_FOLLOWER, notificationsByType.BADGE_EARNED]),
        unreadCountMock(5),
        markReadMock('n-follower', 4),
      ] as never,
    });
    await view.release();
    expect(await screen.findByTestId('notification-badge')).toHaveTextContent('5');
    await fireEvent.press(screen.getByTestId('notification-n-follower'));
    await view.release();
    await waitFor(() => expect(screen.getByTestId('notification-badge')).toHaveTextContent('4'));
  });

  it('marks everything read: the rows lose their dots, the badge goes and the action rests', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [
        listMock([notificationsByType.NEW_FOLLOWER, notificationsByType.BADGE_EARNED]),
        unreadCountMock(2),
        markAllMock(),
      ] as never,
    });
    await view.release();
    await screen.findByTestId('notification-n-follower-unread');
    await fireEvent.press(screen.getByTestId('notifications-mark-all'));
    await view.release();
    await waitFor(() => expect(screen.queryByTestId('notification-badge')).toBeNull());
    expect(screen.queryByTestId('notification-n-follower-unread')).toBeNull();
    expect(screen.queryByTestId('notification-n-badge-unread')).toBeNull();
    expect(screen.getByTestId('notifications-mark-all').props.accessibilityState.disabled).toBe(
      true,
    );
  });

  it('says why when marking all read fails, and keeps everything unread', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [
        listMock([notificationsByType.NEW_FOLLOWER]),
        unreadCountMock(1),
        { ...markAllMock(), result: graphqlError('INTERNAL_ERROR') },
      ] as never,
    });
    await view.release();
    await screen.findByTestId('notification-n-follower-unread');
    await fireEvent.press(screen.getByTestId('notifications-mark-all'));
    await view.release();
    expect(await screen.findByText(/Something went wrong/)).toBeTruthy();
    expect(screen.getByTestId('notification-n-follower-unread')).toBeTruthy();
    expect(screen.getByTestId('notification-badge')).toHaveTextContent('1');
  });

  it('offers no mark-all action when there are no notifications', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    await screen.findByTestId('notifications-empty');
    expect(screen.queryByTestId('notifications-mark-all')).toBeNull();
  });
});

describe('notification center: lists and states', () => {
  it('pages by cursor: "Show more" appends the next page, in order, once', async () => {
    const first = notificationFixture('n-a', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
    });
    const second = notificationFixture('n-b', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
    });
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [listMock([first], 'cursor-n-a'), listMock([second], null, 'cursor-n-a')] as never,
    });
    await view.release();
    await screen.findByTestId('notification-n-a');
    await fireEvent.press(screen.getByTestId('notifications-more'));
    await view.release();
    await waitFor(() =>
      expect(
        screen.queryAllByTestId(/^notification-n-[ab]$/).map((row) => row.props.testID),
      ).toEqual(['notification-n-a', 'notification-n-b']),
    );
    expect(screen.queryByTestId('notifications-more')).toBeNull();
  });

  it('loads the next page when the list nears its end', async () => {
    const first = notificationFixture('n-a', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
    });
    const second = notificationFixture('n-b', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
    });
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [listMock([first], 'cursor-n-a'), listMock([second], null, 'cursor-n-a')] as never,
    });
    await view.release();
    await screen.findByTestId('notification-n-a');
    await act(async () => screen.getByTestId('notifications-list').props.onEndReached());
    await view.release();
    expect(await screen.findByTestId('notification-n-b')).toBeTruthy();
  });

  it('keeps the loaded notifications and offers a retry when the next page fails', async () => {
    const first = notificationFixture('n-a', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
    });
    const second = notificationFixture('n-b', 'NEW_FOLLOWER', {
      actor: notificationsByType.NEW_FOLLOWER.actor,
    });
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [
        listMock([first], 'cursor-n-a'),
        { ...listMock([], null, 'cursor-n-a'), result: graphqlError('INTERNAL_ERROR') },
        listMock([second], null, 'cursor-n-a'),
      ] as never,
    });
    await view.release();
    await screen.findByTestId('notification-n-a');
    await fireEvent.press(screen.getByTestId('notifications-more'));
    await view.release();
    const notice = await screen.findByTestId('notifications-more-error');
    expect(screen.getByTestId('notification-n-a')).toBeTruthy();
    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('notification-n-b')).toBeTruthy();
  });

  it('has a designed empty state', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    expect(await screen.findByText('Nothing here yet')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [
        { ...listMock([]), result: graphqlError('INTERNAL_ERROR') },
        listMock([notificationsByType.NEW_FOLLOWER]),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('notification-n-follower')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, { mocks: [], offline: true });
    await view.release().catch(() => undefined);
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });

  it('refreshes by pulling down', async () => {
    const { ui } = center();
    const view = await renderWithApi(ui, {
      mocks: [
        listMock([notificationsByType.NEW_FOLLOWER]),
        listMock([notificationsByType.NEW_FOLLOWER, notificationsByType.BADGE_EARNED]),
      ] as never,
    });
    await view.release();
    await screen.findByTestId('notification-n-follower');
    const refresh = screen.getByTestId('notifications-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await view.release();
    expect(await screen.findByTestId('notification-n-badge')).toBeTruthy();
  });
});

describe('push invitation', () => {
  it('shows an explanation first and asks nothing until the button is pressed', async () => {
    const { ui, permission } = center({ permission: 'undetermined' });
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    expect(await screen.findByTestId('push-opt-in')).toBeTruthy();
    expect(screen.getByText(/Turn on notifications to hear about new followers/)).toBeTruthy();
    expect(permission.request).not.toHaveBeenCalled();
  });

  it('asks on the button, then registers the token of the device', async () => {
    const permission = createFakePermission('undetermined', 'granted');
    const { ui, registrationClient, push } = center({
      permission,
      token: 'ExponentPushToken[abc]',
    });
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    await fireEvent.press(await screen.findByTestId('push-opt-in-allow'));
    await waitFor(() => expect(permission.request).toHaveBeenCalledTimes(1));
    expect(push.service.prepare).toHaveBeenCalled();
    await waitFor(() => expect(registrationClient.mutate).toHaveBeenCalledTimes(1));
    expect(registrationClient.mutate.mock.calls[0]).toMatchObject([
      { variables: { input: { token: 'ExponentPushToken[abc]' } } },
    ]);
    await waitFor(() => expect(screen.queryByTestId('push-opt-in')).toBeNull());
  });

  it('explains a refusal and offers to try again', async () => {
    const permission = createFakePermission('denied', 'denied');
    const { ui, registrationClient } = center({ permission });
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    expect(await screen.findByText(/Notifications are off/)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await waitFor(() => expect(permission.request).toHaveBeenCalledTimes(1));
    expect(registrationClient.mutate).not.toHaveBeenCalled();
  });

  it('leads to the system settings when the permission is blocked', async () => {
    const spy = jest.spyOn(Linking, 'openSettings').mockResolvedValue(undefined);
    const { ui, permission } = center({ permission: 'blocked' });
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Open settings' }));
    expect(spy).toHaveBeenCalled();
    expect(permission.request).not.toHaveBeenCalled();
    spy.mockRestore();
  });

  it('is dismissed with "Not now" and stays away', async () => {
    const { ui, permission } = center({ permission: 'undetermined' });
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Not now' }));
    await waitFor(() => expect(screen.queryByTestId('push-opt-in')).toBeNull());
    expect(permission.request).not.toHaveBeenCalled();
  });

  it('is not shown once the permission is granted', async () => {
    const { ui } = center({ permission: 'granted' });
    const view = await renderWithApi(ui, { mocks: [listMock([])] as never });
    await view.release();
    await screen.findByTestId('notifications-empty');
    expect(screen.queryByTestId('push-opt-in')).toBeNull();
  });
});
