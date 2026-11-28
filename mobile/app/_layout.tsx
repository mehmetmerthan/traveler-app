import { useApolloClient, ApolloProvider } from '@apollo/client/react';
import { Stack, type ErrorBoundaryProps } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo } from 'react';
import { I18nextProvider } from 'react-i18next';

import { createAppApiRuntime } from '@/features/auth/api-runtime';
import { useRestoreSession, useSession } from '@/features/auth/session-store';
import { ConnectivityBanner } from '@/features/system/connectivity-banner';
import { AppErrorBoundary, ErrorFallback } from '@/features/system/error-boundary';
import { ConnectivityProvider, useOnReconnect } from '@/lib/connectivity';
import { initI18n } from '@/lib/i18n';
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
function ThemedStack() {
  const { colors } = useTheme();
  const { status } = useSession();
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
  const { status } = useSession();
  useRestoreSession();

  // The splash stays up until fonts are ready and the stored session has been read.
  const launched = ready && status !== 'loading';
  useEffect(() => {
    if (launched) void SplashScreen.hideAsync();
  }, [launched]);

  if (!launched) return null;

  return (
    <ThemeProvider>
      <I18nextProvider i18n={i18n}>
        <AppErrorBoundary>
          <ConnectivityProvider>
            <ApolloProvider client={runtime.client}>
              <ToastProvider>
                <CelebrationProvider>
                  <RefetchOnReconnect />
                  <ConnectivityBanner>
                    <ThemedStack />
                  </ConnectivityBanner>
                </CelebrationProvider>
              </ToastProvider>
            </ApolloProvider>
          </ConnectivityProvider>
        </AppErrorBoundary>
      </I18nextProvider>
    </ThemeProvider>
  );
}
