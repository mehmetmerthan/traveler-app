import * as Notifications from 'expo-notifications';

import { createExpoPushService } from './expo-push-service';
import { parsePushPayload } from './push-port';

const mockConstants: { expoConfig: unknown; easConfig: unknown } = {
  expoConfig: null,
  easConfig: null,
};
jest.mock('expo-constants', () => ({
  __esModule: true,
  default: {
    get expoConfig() {
      return mockConstants.expoConfig;
    },
    get easConfig() {
      return mockConstants.easConfig;
    },
  },
}));

const native = jest.mocked(Notifications);

beforeEach(() => {
  jest.clearAllMocks();
  mockConstants.expoConfig = null;
  mockConstants.easConfig = null;
  native.getLastNotificationResponseAsync.mockResolvedValue(null);
});

describe('parsePushPayload', () => {
  it('reads the notification id and the type', () => {
    expect(parsePushPayload({ notificationId: 'n1', type: 'CHECKIN_LIKED' })).toEqual({
      notificationId: 'n1',
      type: 'CHECKIN_LIKED',
    });
    expect(parsePushPayload({ notificationId: 'n1' })).toEqual({
      notificationId: 'n1',
      type: null,
    });
  });

  it('rejects data that is not ours', () => {
    expect(parsePushPayload(null)).toBeNull();
    expect(parsePushPayload('n1')).toBeNull();
    expect(parsePushPayload({})).toBeNull();
    expect(parsePushPayload({ notificationId: '' })).toBeNull();
    expect(parsePushPayload({ notificationId: 7 })).toBeNull();
  });
});

describe('the Expo push adapter', () => {
  it('has no token without an EAS project id, and never calls the native token API', async () => {
    await expect(createExpoPushService().getToken()).resolves.toBeNull();
    expect(native.getExpoPushTokenAsync).not.toHaveBeenCalled();
  });

  it('reads the token with the project id', async () => {
    mockConstants.expoConfig = { extra: { eas: { projectId: 'project-1' } } };
    native.getExpoPushTokenAsync.mockResolvedValue({ type: 'expo', data: 'ExponentPushToken[a]' });
    await expect(createExpoPushService().getToken()).resolves.toBe('ExponentPushToken[a]');
    expect(native.getExpoPushTokenAsync).toHaveBeenCalledWith({ projectId: 'project-1' });
  });

  it('has no token when the platform cannot provide one (no Firebase, a simulator)', async () => {
    mockConstants.easConfig = { projectId: 'project-1' };
    native.getExpoPushTokenAsync.mockRejectedValue(new Error('no FCM'));
    await expect(createExpoPushService().getToken()).resolves.toBeNull();
  });

  it('sets the foreground handler once and never asks for the permission', async () => {
    const service = createExpoPushService();
    await service.prepare();
    await service.prepare();
    expect(native.setNotificationHandler).toHaveBeenCalledTimes(1);
    expect(native.requestPermissionsAsync).not.toHaveBeenCalled();
  });

  it('hands the launch tap over once and clears the system record', async () => {
    native.getLastNotificationResponseAsync.mockResolvedValue({
      notification: {
        request: { content: { data: { notificationId: 'n1', type: 'NEW_FOLLOWER' } } },
      },
    } as never);
    const tap = await createExpoPushService().takeLaunchTap();
    expect(tap).toEqual({ notificationId: 'n1', type: 'NEW_FOLLOWER' });
    expect(native.clearLastNotificationResponseAsync).toHaveBeenCalledTimes(1);
  });

  it('has no launch tap when the app was opened normally', async () => {
    await expect(createExpoPushService().takeLaunchTap()).resolves.toBeNull();
    expect(native.clearLastNotificationResponseAsync).not.toHaveBeenCalled();
  });

  it('passes only taps of our own pushes to the listener, and unsubscribes', () => {
    const remove = jest.fn();
    native.addNotificationResponseReceivedListener.mockReturnValue({ remove });
    const listener = jest.fn();
    const stop = createExpoPushService().onTap(listener);
    const emit = native.addNotificationResponseReceivedListener.mock.calls[0][0];
    emit({ notification: { request: { content: { data: { other: true } } } } } as never);
    emit({
      notification: { request: { content: { data: { notificationId: 'n2' } } } },
    } as never);
    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener).toHaveBeenCalledWith({ notificationId: 'n2', type: null });
    stop();
    expect(remove).toHaveBeenCalled();
  });
});
