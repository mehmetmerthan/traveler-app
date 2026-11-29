import { act, screen, waitFor } from '@testing-library/react-native';
import { router } from 'expo-router';
import { View } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { initI18n } from '@/lib/i18n';
import { routes } from '@/lib/routes';

import { NotificationBell } from './notification-bell';
import {
  MarkNotificationReadDocument,
  NotificationDocument,
  UnreadNotificationCountDocument,
} from './notification-operations';
import { PushBridge } from './push-bridge';
import { PushProvider } from './push-context';
import { createFakePushRuntime, notificationFixture, notificationsByType } from './test-utils';

initI18n('en');

const mockRootState = jest.fn((): { key: string } | undefined => ({ key: 'root' }));
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
  useRootNavigationState: () => mockRootState(),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockRootState.mockReturnValue({ key: 'root' });
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const oneMock = (id: string, node: object) => ({
  request: { query: NotificationDocument, variables: { id } },
  result: { data: { notification: node } },
});

const markMock = (id: string) => ({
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
        unreadCount: 0,
      },
    },
  },
});

function mount(options: Parameters<typeof createFakePushRuntime>[1] = {}) {
  const registrationClient = {
    mutate: jest.fn((_options: unknown) => Promise.resolve({ data: {} })),
  };
  const fakes = createFakePushRuntime(registrationClient as never, options);
  const ui = (
    <PushProvider value={fakes.runtime}>
      <NotificationBell />
      <PushBridge />
      <View />
    </PushProvider>
  );
  return { ...fakes, registrationClient, ui };
}

describe('push: registration', () => {
  it('registers the token at start when the permission was granted before', async () => {
    const { ui, registrationClient, permission } = mount({ token: 'ExponentPushToken[abc]' });
    await renderWithApi(ui, { mocks: [] });
    await waitFor(() => expect(registrationClient.mutate).toHaveBeenCalledTimes(1));
    expect(permission.request).not.toHaveBeenCalled();
  });

  it.each(['undetermined', 'denied', 'blocked'] as const)(
    'shows no permission prompt at cold start (permission %s)',
    async (state) => {
      const { ui, registrationClient, permission, push } = mount({
        permission: state,
        token: 'ExponentPushToken[abc]',
      });
      await renderWithApi(ui, { mocks: [] });
      await waitFor(() => expect(push.service.takeLaunchTap).toHaveBeenCalled());
      await act(async () => undefined);
      expect(permission.request).not.toHaveBeenCalled();
      expect(registrationClient.mutate).not.toHaveBeenCalled();
    },
  );

  it('registers again when the system rotates the token', async () => {
    const { ui, registrationClient, push } = mount({ token: 'ExponentPushToken[one]' });
    await renderWithApi(ui, { mocks: [] });
    await waitFor(() => expect(registrationClient.mutate).toHaveBeenCalledTimes(1));
    push.setToken('ExponentPushToken[two]');
    await act(async () => push.rotateToken());
    // The new token is registered and the old one removed.
    await waitFor(() => expect(registrationClient.mutate).toHaveBeenCalledTimes(3));
  });

  it('does nothing for a signed-out user and stops listening at sign-out', async () => {
    useSessionStore.setState({ status: 'signedOut', userId: null });
    const { ui, registrationClient, push } = mount({ token: 'ExponentPushToken[abc]' });
    await renderWithApi(ui, { mocks: [] });
    await act(async () => undefined);
    expect(registrationClient.mutate).not.toHaveBeenCalled();
    expect(push.subscribers()).toBe(0);

    await act(async () => useSessionStore.setState({ status: 'signedIn', userId: 'user-1' }));
    await waitFor(() => expect(registrationClient.mutate).toHaveBeenCalledTimes(1));
    expect(push.subscribers()).toBe(3);
    await act(async () => useSessionStore.setState({ status: 'signedOut', userId: null }));
    expect(push.subscribers()).toBe(0);
  });
});

describe('push: taps', () => {
  it('opens the announced notification when a push is tapped while the app runs (warm start)', async () => {
    const node = notificationsByType.CHECKIN_LIKED;
    const { ui, push } = mount();
    const view = await renderWithApi(ui, {
      mocks: [oneMock(node.id, node), markMock(node.id)] as never,
    });
    await act(async () => push.tap({ notificationId: node.id, type: 'CHECKIN_LIKED' }));
    await view.release();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(routes.checkIn('c1')));
  });

  it('opens the notification that launched the app, once the router is ready (cold start)', async () => {
    mockRootState.mockReturnValue(undefined);
    const node = notificationsByType.NEW_FOLLOWER;
    const { ui, push } = mount({ launchTap: { notificationId: node.id, type: 'NEW_FOLLOWER' } });
    const view = await renderWithApi(ui, {
      mocks: [oneMock(node.id, node), markMock(node.id)] as never,
    });
    // Nothing is read or opened before the router exists.
    expect(push.service.takeLaunchTap).not.toHaveBeenCalled();

    mockRootState.mockReturnValue({ key: 'root' });
    // Any session change renders the bridge again; it now finds the router.
    await act(async () => useSessionStore.setState({ userId: 'user-1' }));
    await waitFor(() => expect(push.service.takeLaunchTap).toHaveBeenCalledTimes(1));
    await view.release();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(routes.user('user-9')));
    expect(router.push).toHaveBeenCalledTimes(1);
  });

  it('never opens a launch tap for a signed-out user, and still consumes it', async () => {
    useSessionStore.setState({ status: 'signedOut', userId: null });
    const { ui, push } = mount({ launchTap: { notificationId: 'n-follower', type: null } });
    await renderWithApi(ui, { mocks: [] });
    await waitFor(() => expect(push.service.takeLaunchTap).toHaveBeenCalledTimes(1));
    await act(async () => undefined);
    expect(router.push).not.toHaveBeenCalled();
  });

  it('opens the center when the announced notification is gone', async () => {
    const { ui, push } = mount();
    const view = await renderWithApi(ui, {
      mocks: [{ ...oneMock('n-gone', {}), result: graphqlError('NOT_FOUND') }] as never,
    });
    await act(async () => push.tap({ notificationId: 'n-gone', type: 'NEW_FOLLOWER' }));
    await view.release();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(routes.notifications));
  });

  it('opens the center when the server cannot be reached', async () => {
    const { ui, push } = mount();
    const view = await renderWithApi(ui, { mocks: [], offline: true });
    await act(async () => push.tap({ notificationId: 'n-x', type: null }));
    await view.release().catch(() => undefined);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(routes.notifications));
  });

  it('does not navigate for a notification whose target is not known', async () => {
    const node = notificationFixture('n-new', 'SOMETHING_NEW', { target: 'MOON', isRead: true });
    const { ui, push } = mount();
    const view = await renderWithApi(ui, { mocks: [oneMock('n-new', node)] as never });
    await act(async () => push.tap({ notificationId: 'n-new', type: 'SOMETHING_NEW' }));
    await view.release();
    await act(async () => undefined);
    expect(router.push).not.toHaveBeenCalled();
  });
});

describe('push: foreground', () => {
  it('refreshes the bell count when a push arrives', async () => {
    const counts = [2, 3];
    const { ui, push } = mount();
    const view = await renderWithApi(ui, {
      mocks: counts.map((count) => ({
        request: { query: UnreadNotificationCountDocument },
        result: { data: { unreadNotificationCount: count } },
      })) as never,
    });
    await view.release();
    expect(await screen.findByTestId('notification-badge')).toHaveTextContent('2');
    await act(async () => push.receive({ notificationId: 'n-new', type: 'CHECKIN_LIKED' }));
    await view.release();
    await waitFor(() => expect(screen.getByTestId('notification-badge')).toHaveTextContent('3'));
  });
});
