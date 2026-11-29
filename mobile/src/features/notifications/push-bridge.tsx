import { useApolloClient } from '@apollo/client/react';
import { useRootNavigationState } from 'expo-router';
import { useEffect, useRef } from 'react';
import { AppState } from 'react-native';

import { useSession, useSessionStore } from '@/features/auth/session-store';

import { usePush } from './push-context';
import { refreshNotificationState, useOpenPushTarget } from './use-notification-actions';

/**
 * Connects push to the app; it draws nothing. Mounted once by the root layout, inside the
 * router and the data providers.
 *
 * - While signed in: the device token is registered when the permission was already granted (it
 *   never asks, so a cold start shows no dialog), again when the app returns to the foreground
 *   and when the system rotates the token.
 * - A push that arrives while the app is open refreshes the bell count and the open center.
 * - A tap on a push (app in the background) and the tap that launched the app (cold start) both
 *   open the announced notification, once the router is ready and only for a signed-in user.
 */
export function PushBridge() {
  const { push, registration } = usePush();
  const client = useApolloClient();
  const { status } = useSession();
  const openTarget = useOpenPushTarget(client);
  const routerReady = Boolean(useRootNavigationState()?.key);
  const signedIn = status === 'signedIn';

  // The latest handler without resubscribing every time its dependencies change.
  const latestOpen = useRef(openTarget);
  useEffect(() => {
    latestOpen.current = openTarget;
  }, [openTarget]);

  useEffect(() => {
    if (!signedIn) return;
    void registration.sync();
    const stops = [
      push.onTokenChange(() => void registration.sync()),
      push.onReceived(() => refreshNotificationState(client)),
      push.onTap((payload) => void latestOpen.current(payload.notificationId)),
    ];
    const app = AppState.addEventListener('change', (next) => {
      if (next !== 'active') return;
      void registration.sync();
      refreshNotificationState(client);
    });
    return () => {
      for (const stop of stops) stop();
      app.remove();
    };
  }, [signedIn, push, registration, client]);

  // Cold start: the tap that launched the app is read once, whether or not anyone is signed in
  // (so it can never open later for another account).
  const launchRead = useRef(false);
  useEffect(() => {
    if (!routerReady || launchRead.current) return;
    launchRead.current = true;
    void push
      .takeLaunchTap()
      .then((payload) => {
        if (payload && useSessionStore.getState().status === 'signedIn') {
          return latestOpen.current(payload.notificationId);
        }
      })
      .catch(() => undefined);
  }, [routerReady, push]);

  return null;
}
