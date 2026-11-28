import { createApiRuntime, unavailableRefresher, type ApiRuntime } from '@/lib/api';

import { useSessionStore } from './session-store';

/**
 * The app's API runtime: secure token storage, the Apollo client and the authenticated fetch
 * for REST, all sharing one token lifecycle. A failed refresh signs the user out through the
 * session store. P2-03 passes the real `refreshSession` call as the refresher; until then no
 * session exists, so nothing can be refreshed.
 */
export function createAppApiRuntime(): ApiRuntime {
  return createApiRuntime({
    refresher: unavailableRefresher,
    onSignedOut: () => useSessionStore.getState().signOut(),
  });
}
