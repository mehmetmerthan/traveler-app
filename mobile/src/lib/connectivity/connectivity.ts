import NetInfo, { type NetInfoState } from '@react-native-community/netinfo';

/**
 * Whether the device can reach a network at all. The only module that talks to NetInfo: the
 * rest of the app (and every test) uses this small interface (TESTING section 5).
 */
export interface Connectivity {
  /** Current state; resolves `true` (online) when it cannot be determined. */
  getOnline: () => Promise<boolean>;
  /** Calls `listener` on every change. Returns the unsubscribe function. */
  subscribe: (listener: (online: boolean) => void) => () => void;
}

/**
 * Offline means the device reports no network interface. `isInternetReachable` is deliberately
 * ignored: NetInfo derives it from a probe to a third-party URL, which would show a false
 * "offline" banner on networks that block it. A request that fails despite a connection
 * surfaces as a retryable NETWORK_ERROR on its own screen instead.
 */
export function isOnline(state: Pick<NetInfoState, 'isConnected'>): boolean {
  return state.isConnected !== false;
}

export function createNetInfoConnectivity(): Connectivity {
  return {
    getOnline: () => NetInfo.fetch().then(isOnline, () => true),
    subscribe: (listener) => NetInfo.addEventListener((state) => listener(isOnline(state))),
  };
}

/** Test double: `setOnline` pushes a change to every subscriber. */
export function createManualConnectivity(initialOnline = true) {
  let online = initialOnline;
  const listeners = new Set<(online: boolean) => void>();
  const connectivity: Connectivity = {
    getOnline: () => Promise.resolve(online),
    subscribe: (listener) => {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
  };
  return {
    connectivity,
    setOnline: (next: boolean) => {
      online = next;
      listeners.forEach((listener) => listener(next));
    },
    listenerCount: () => listeners.size,
  };
}
