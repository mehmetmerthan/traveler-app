import { createFakePermission, createFakePush } from './test-utils';
import { RegisterPushTokenDocument, UnregisterPushTokenDocument } from './notification-operations';
import { createPushRegistration } from './push-registration';

function setup(state: 'granted' | 'denied' | 'blocked' | 'undetermined', token: string | null) {
  const client = { mutate: jest.fn((_options: unknown) => Promise.resolve({ data: {} })) };
  const push = createFakePush({ token });
  const permission = createFakePermission(state);
  const registration = createPushRegistration({
    client: client as never,
    push: push.service,
    permission,
  });
  return { client, push, permission, registration };
}

const calls = (client: { mutate: jest.Mock }) =>
  client.mutate.mock.calls.map(([options]) => ({
    document: options.mutation,
    input: options.variables.input,
  }));

describe('push token registration', () => {
  it('registers the token with the platform once the permission is granted', async () => {
    const { client, registration } = setup('granted', 'ExponentPushToken[abc]');
    await registration.sync();
    expect(calls(client)).toEqual([
      {
        document: RegisterPushTokenDocument,
        input: { token: 'ExponentPushToken[abc]', platform: 'IOS' },
      },
    ]);
  });

  it('never asks and never registers while the permission is not granted', async () => {
    for (const state of ['undetermined', 'denied', 'blocked'] as const) {
      const { client, push, permission, registration } = setup(state, 'ExponentPushToken[abc]');
      await registration.sync();
      expect(permission.request).not.toHaveBeenCalled();
      expect(push.service.getToken).not.toHaveBeenCalled();
      expect(client.mutate).not.toHaveBeenCalled();
    }
  });

  it('copes with a missing token (no project id or Firebase configuration)', async () => {
    const { client, registration } = setup('granted', null);
    await expect(registration.sync()).resolves.toBeUndefined();
    expect(client.mutate).not.toHaveBeenCalled();
  });

  it('registers the same token only once', async () => {
    const { client, registration } = setup('granted', 'ExponentPushToken[abc]');
    await registration.sync();
    await registration.sync();
    expect(client.mutate).toHaveBeenCalledTimes(1);
  });

  it('registers a changed token and removes the old one', async () => {
    const { client, push, registration } = setup('granted', 'ExponentPushToken[old]');
    await registration.sync();
    push.setToken('ExponentPushToken[new]');
    await registration.sync();
    expect(calls(client).slice(1)).toEqual([
      {
        document: RegisterPushTokenDocument,
        input: { token: 'ExponentPushToken[new]', platform: 'IOS' },
      },
      { document: UnregisterPushTokenDocument, input: { token: 'ExponentPushToken[old]' } },
    ]);
  });

  it('retries on the next trigger after a failed registration', async () => {
    const { client, registration } = setup('granted', 'ExponentPushToken[abc]');
    client.mutate.mockRejectedValueOnce(new Error('offline'));
    await registration.sync();
    await registration.sync();
    expect(client.mutate).toHaveBeenCalledTimes(2);
  });

  it('removes the registered token on unregister, and forgets it', async () => {
    const { client, registration } = setup('granted', 'ExponentPushToken[abc]');
    await registration.sync();
    client.mutate.mockClear();
    await registration.unregister();
    expect(calls(client)).toEqual([
      { document: UnregisterPushTokenDocument, input: { token: 'ExponentPushToken[abc]' } },
    ]);
    await registration.sync(); // the next sign-in registers again
    expect(calls(client).pop()?.document).toBe(RegisterPushTokenDocument);
  });

  it('reads the token when nothing was registered in this run, and does nothing without one', async () => {
    const withToken = setup('granted', 'ExponentPushToken[abc]');
    await withToken.registration.unregister();
    expect(calls(withToken.client)).toEqual([
      { document: UnregisterPushTokenDocument, input: { token: 'ExponentPushToken[abc]' } },
    ]);
    const denied = setup('denied', 'ExponentPushToken[abc]');
    await denied.registration.unregister();
    expect(denied.client.mutate).not.toHaveBeenCalled();
  });

  it('never fails sign-out when the server cannot be reached', async () => {
    const { client, registration } = setup('granted', 'ExponentPushToken[abc]');
    await registration.sync();
    client.mutate.mockRejectedValue(new Error('offline'));
    await expect(registration.unregister()).resolves.toBeUndefined();
  });
});
