import { useApolloClient, ApolloProvider } from '@apollo/client/react';
import { Stack, type ErrorBoundaryProps } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo } from 'react';
import { Platform } from 'react-native';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { I18nextProvider } from 'react-i18next';

import { createAppApiRuntime } from '@/features/auth/api-runtime';
import { AuthProvider } from '@/features/auth/auth-provider';
import { createAuthService } from '@/features/auth/auth-service';
import { createRestoredSession } from '@/features/auth/session-source';
import { restoreSession, useRestoreSession, useSession } from '@/features/auth/session-store';
import { SessionUnreachable } from '@/features/auth/session-unreachable';
import { PushBridge } from '@/features/notifications/push-bridge';
import { PushProvider } from '@/features/notifications/push-context';
import { createAppPushRuntime } from '@/features/notifications/push-runtime';
import { ConnectivityBanner } from '@/features/system/connectivity-banner';
import { AppErrorBoundary, ErrorFallback } from '@/features/system/error-boundary';
import { RestAccessProvider, type RestAccess } from '@/lib/api';
import { ConnectivityProvider, useOnReconnect } from '@/lib/connectivity';
import { initI18n } from '@/lib/i18n';
import { adoptAccountLanguage, useStoredLanguage } from '@/lib/i18n/language-preference';
import { CelebrationProvider, ToastProvider } from '@/ui/components';
import { ThemeProvider, useTheme } from '@/ui/theme';
import { useAppFonts } from '@/ui/theme/fonts';

// Keep the native splash screen up until the bundled fonts are ready (or time out).
void SplashScreen.preventAutoHideAsync();

/**
 * The auth gate. `Stack.Protected` removes the guarded group from the navigator while its
 * guard is false, so a signed-out user can only reach `(auth)` and a signed-in user only
 * `(app)`; the router redirects to the first accessible screen when the session changes or a
 * deep link points at an inaccessible route.
 */
function ThemedStack({ onRetryRestore }: { onRetryRestore: () => Promise<void> }) {
  const { colors } = useTheme();
  const { status } = useSession();
  // Stored tokens could not be checked because the server was unreachable: keep them, ask again.
  if (status === 'unreachable') return <SessionUnreachable onRetry={onRetryRestore} />;
  return (
    <>
      <StatusBar style="dark" />
      <Stack
        screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.canvas } }}
      >
        <Stack.Protected guard={status === 'signedIn'}>
          <Stack.Screen name="(app)" />
        </Stack.Protected>
        <Stack.Protected guard={status === 'signedOut'}>
          <Stack.Screen name="(auth)" />
        </Stack.Protected>
        <Stack.Protected guard={__DEV__}>
          <Stack.Screen name="dev/gallery" />
          <Stack.Screen name="dev/status" />
        </Stack.Protected>
      </Stack>
    </>
  );
}

/** When the connection returns, every active query that may have failed offline is refetched. */
function RefetchOnReconnect() {
  const client = useApolloClient();
  useOnReconnect(() => {
    void client.refetchQueries({ include: 'active' }).catch(() => undefined);
  });
  return null;
}

/**
 * Expo Router renders this instead of the route tree when a screen throws while rendering.
 * It sits outside the layout's providers, so it brings its own theme and language.
 */
export function ErrorBoundary({ error, retry }: ErrorBoundaryProps) {
  const i18n = useMemo(() => initI18n(), []);
  return (
    <ThemeProvider>
      <I18nextProvider i18n={i18n}>
        <ErrorFallback error={error} onRetry={() => void retry()} />
      </I18nextProvider>
    </ThemeProvider>
  );
}

export default function RootLayout() {
  const i18n = useMemo(() => initI18n(), []);
  const runtime = useMemo(() => createAppApiRuntime(), []);
  const { ready } = useAppFonts();
  const { status, signIn, signOut } = useSession();
  const pushRuntime = useMemo(() => createAppPushRuntime(runtime.client), [runtime]);
  const source = useMemo(
    () => createRestoredSession({ tokenStore: runtime.tokenStore, client: runtime.client }),
    [runtime],
  );
  const authService = useMemo(
    () =>
      createAuthService({
        client: runtime.client,
        tokenStore: runtime.tokenStore,
        onSignedIn: signIn,
        onSignedOut: signOut,
        // The device token leaves the server before the session ends (BR-15.6).
        beforeSignOut: pushRuntime.registration.unregister,
        adoptLanguage: adoptAccountLanguage,
        device:
          Platform.OS === 'ios' || Platform.OS === 'android'
            ? { platform: Platform.OS === 'ios' ? 'IOS' : 'ANDROID' }
            : undefined,
      }),
    [runtime, pushRuntime, signIn, signOut],
  );
  const rest = useMemo<RestAccess>(
    () => ({
      authFetch: runtime.authFetch,
      restBaseUrl: runtime.restBaseUrl,
      getAccessToken: () => runtime.authSession.getAccessToken(),
    }),
    [runtime],
  );
  // The language chosen in Settings applies before anything renders, also before sign-in.
  const languageReady = useStoredLanguage();
  useRestoreSession(source);

  // The splash stays up until fonts are ready and the stored session has been read.
  const launched = ready && languageReady && status !== 'loading';
  useEffect(() => {
    if (launched) void SplashScreen.hideAsync();
  }, [launched]);

  if (!launched) return null;

  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <ThemeProvider>
        <I18nextProvider i18n={i18n}>
          <AppErrorBoundary>
            <ConnectivityProvider>
              <ApolloProvider client={runtime.client}>
                <RestAccessProvider value={rest}>
                  <AuthProvider service={authService}>
                    <PushProvider value={pushRuntime}>
                      <ToastProvider>
                        <CelebrationProvider>
                          <RefetchOnReconnect />
                          <PushBridge />
                          <ConnectivityBanner>
                            <ThemedStack onRetryRestore={() => restoreSession(source)} />
                          </ConnectivityBanner>
                        </CelebrationProvider>
                      </ToastProvider>
                    </PushProvider>
                  </AuthProvider>
                </RestAccessProvider>
              </ApolloProvider>
            </ConnectivityProvider>
          </AppErrorBoundary>
        </I18nextProvider>
      </ThemeProvider>
    </GestureHandlerRootView>
  );
}
