import type { ApolloClient } from '@apollo/client';
import { Platform } from 'react-native';

import type { PermissionHelper } from '@/lib/permissions';
import type { PushService } from '@/lib/push';

import { RegisterPushTokenDocument, UnregisterPushTokenDocument } from './notification-operations';

export type PushRegistrationClient = Pick<ApolloClient, 'mutate'>;

export type PushRegistration = {
  /**
   * Registers this device's token for the signed-in user when the permission is already
   * granted, and does nothing otherwise: it never shows a dialog. A token that changed is
   * registered and the old one removed. Failures are swallowed (the next trigger retries).
   */
  sync: () => Promise<void>;
  /**
   * Removes this device's token from the server (BR-15.6), best effort, for sign-out. Must run
   * while the session is still valid.
   */
  unregister: () => Promise<void>;
};

export type PushRegistrationOptions = {
  client: PushRegistrationClient;
  push: PushService;
  permission: PermissionHelper;
};

function devicePlatform(): 'IOS' | 'ANDROID' {
  return Platform.OS === 'ios' ? 'IOS' : 'ANDROID';
}

/** Keeps the server's record of this device's push token right. One operation runs at a time. */
export function createPushRegistration({
  client,
  push,
  permission,
}: PushRegistrationOptions): PushRegistration {
  let registered: string | null = null;
  let queue: Promise<unknown> = Promise.resolve();

  const serial = <T>(task: () => Promise<T>): Promise<T> => {
    const run = queue.then(task, task);
    queue = run.catch(() => undefined);
    return run;
  };

  async function removeToken(token: string) {
    try {
      await client.mutate({
        mutation: UnregisterPushTokenDocument,
        variables: { input: { token } },
        fetchPolicy: 'no-cache',
      });
    } catch {
      // Best effort: an unknown token is a no-op on the server, and sign-out must not wait on it.
    }
  }

  return {
    sync: () =>
      serial(async () => {
        try {
          await push.prepare();
          if ((await permission.get()) !== 'granted') return;
          const token = await push.getToken();
          if (!token || token === registered) return;
          await client.mutate({
            mutation: RegisterPushTokenDocument,
            variables: { input: { token, platform: devicePlatform() } },
            fetchPolicy: 'no-cache',
          });
          const previous = registered;
          registered = token;
          if (previous) await removeToken(previous);
        } catch {
          // Offline, rate limited or a refused token: nothing to show; the next trigger retries.
        }
      }),

    unregister: () =>
      serial(async () => {
        let token = registered;
        if (!token) {
          try {
            token = (await permission.get()) === 'granted' ? await push.getToken() : null;
          } catch {
            token = null;
          }
        }
        registered = null;
        if (token) await removeToken(token);
      }),
  };
}
