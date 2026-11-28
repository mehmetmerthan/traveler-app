import { ApolloProvider } from '@apollo/client/react';
import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo } from 'react';
import { I18nextProvider } from 'react-i18next';

import { useRestoreSession, useSession } from '@/features/auth/session-store';
import { createApolloClient } from '@/lib/apollo';
import { initI18n } from '@/lib/i18n';
import { ToastProvider } from '@/ui/components';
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

export default function RootLayout() {
  const i18n = useMemo(() => initI18n(), []);
  const client = useMemo(() => createApolloClient(), []);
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
        <ApolloProvider client={client}>
          <ToastProvider>
            <ThemedStack />
          </ToastProvider>
        </ApolloProvider>
      </I18nextProvider>
    </ThemeProvider>
  );
}
