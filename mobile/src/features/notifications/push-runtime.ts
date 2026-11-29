import { permissions } from '@/lib/permissions';
import { createExpoPushService } from '@/lib/push';

import type { PushRuntime } from './push-context';
import { createPushRegistration, type PushRegistrationClient } from './push-registration';

/** The real push adapters for the app: Expo push, the system notification permission. */
export function createAppPushRuntime(client: PushRegistrationClient): PushRuntime {
  const push = createExpoPushService();
  const permission = permissions.notifications;
  return { push, permission, registration: createPushRegistration({ client, push, permission }) };
}
