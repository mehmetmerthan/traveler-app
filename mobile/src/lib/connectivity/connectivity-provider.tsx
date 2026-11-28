import { createContext, use, useEffect, useRef, useState, type ReactNode } from 'react';

import { createNetInfoConnectivity, type Connectivity } from './connectivity';

/** Without a provider (tests, previews) the app is considered online. */
const OnlineContext = createContext<boolean>(true);

export type ConnectivityProviderProps = {
  /** Defaults to NetInfo. Tests pass a manual source. */
  connectivity?: Connectivity;
  children: ReactNode;
};

/** Tracks connectivity once for the whole app. Mounted by the root layout. */
export function ConnectivityProvider({ connectivity, children }: ConnectivityProviderProps) {
  const [online, setOnline] = useState(true);
  const source = useRef<Connectivity | null>(null);
  source.current ??= connectivity ?? createNetInfoConnectivity();

  useEffect(() => {
    const current = source.current;
    if (!current) return;
    let active = true;
    current.getOnline().then(
      (value) => {
        if (active) setOnline(value);
      },
      () => undefined,
    );
    const unsubscribe = current.subscribe((value) => {
      if (active) setOnline(value);
    });
    return () => {
      active = false;
      unsubscribe();
    };
  }, []);

  return <OnlineContext value={online}>{children}</OnlineContext>;
}

/** True while the device has no network connection (QLT-4). */
export function useIsOffline(): boolean {
  return !use(OnlineContext);
}

/**
 * Runs `callback` each time the connection returns (offline to online) while mounted. Screens
 * use it to refetch what failed while offline (QLT-5): `useOnReconnect(() => void refetch())`.
 */
export function useOnReconnect(callback: () => void): void {
  const offline = useIsOffline();
  const wasOffline = useRef(offline);
  const latest = useRef(callback);
  useEffect(() => {
    latest.current = callback;
  });

  useEffect(() => {
    if (wasOffline.current && !offline) latest.current();
    wasOffline.current = offline;
  }, [offline]);
}
