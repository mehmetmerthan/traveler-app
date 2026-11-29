import { LogoutDocument } from '@/features/auth/auth-operations';
import { createAuthService, type AuthClient } from '@/features/auth/auth-service';
import { createMockClient } from '@/features/auth/test-utils';
import { createMemoryTokenStore } from '@/lib/storage/token-store';

import { UnregisterPushTokenDocument } from './notification-operations';
import { createPushRegistration } from './push-registration';
import { createFakePermission, createFakePush } from './test-utils';

/**
 * Sign-out and push (BR-15.6): the device token leaves the server before the session ends, so
 * the request is still authenticated and the device stops receiving the account's pushes.
 */
function setup(options: { token?: string | null; hang?: boolean } = {}) {
  const events: string[] = [];
  const tokenStore = createMemoryTokenStore({ accessToken: 'access-1', refreshToken: 'refresh-1' });
  const client = createMockClient();
  const registrationClient = {
    mutate: jest.fn(async (call: { mutation: unknown }) => {
      if (call.mutation !== UnregisterPushTokenDocument) return { data: {} };
      // The session is still valid while the token is removed.
      events.push(`unregister(access token ${await tokenStore.getAccessToken()})`);
      if (options.hang) await new Promise(() => undefined);
      return { data: { unregisterPushToken: { success: true } } };
    }),
  };
  client.mutate.mockImplementation(async (call: { mutation: unknown }) => {
    if (call.mutation === LogoutDocument) events.push('logout');
    return { data: {} };
  });
  const push = createFakePush({ token: 'ExponentPushToken[abc]' });
  const registration = createPushRegistration({
    client: registrationClient as never,
    push: push.service,
    permission: createFakePermission('granted'),
  });
  const service = createAuthService({
    client: client as unknown as AuthClient,
    tokenStore,
    onSignedIn: jest.fn(),
    onSignedOut: () => events.push('session cleared'),
    beforeSignOut: registration.unregister,
  });
  return { events, service, tokenStore, registrationClient };
}

describe('sign-out removes the push token first', () => {
  it('calls unregisterPushToken before the logout and before the session is cleared', async () => {
    const { events, service, tokenStore, registrationClient } = setup();
    await service.signOut();
    expect(events).toEqual(['unregister(access token access-1)', 'logout', 'session cleared']);
    expect(registrationClient.mutate).toHaveBeenCalledWith(
      expect.objectContaining({
        mutation: UnregisterPushTokenDocument,
        variables: { input: { token: 'ExponentPushToken[abc]' } },
      }),
    );
    expect(await tokenStore.getAccessToken()).toBeNull();
  });

  it('still signs out when removing the token fails', async () => {
    const { events, service, registrationClient } = setup();
    registrationClient.mutate.mockRejectedValue(new Error('offline'));
    await service.signOut();
    expect(events).toEqual(['logout', 'session cleared']);
  });

  it('does not wait for ever on a hanging network', async () => {
    jest.useFakeTimers();
    try {
      const { events, service } = setup({ hang: true });
      const done = service.signOut();
      await jest.advanceTimersByTimeAsync(10_000);
      await done;
      expect(events).toEqual(['unregister(access token access-1)', 'logout', 'session cleared']);
    } finally {
      jest.useRealTimers();
    }
  });
});
