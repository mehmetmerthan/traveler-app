import { ApolloProvider } from '@apollo/client/react';
import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useMemo } from 'react';
import { I18nextProvider } from 'react-i18next';

import { createApolloClient } from '@/lib/apollo';
import { initI18n } from '@/lib/i18n';
import { ToastProvider } from '@/ui/components';
import { ThemeProvider, useTheme } from '@/ui/theme';
import { useAppFonts } from '@/ui/theme/fonts';

// Keep the native splash screen up until the bundled fonts are ready (or time out).
void SplashScreen.preventAutoHideAsync();

function ThemedStack() {
  const { colors } = useTheme();
  return (
    <>
      <StatusBar style="dark" />
      <Stack
        screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.canvas } }}
      />
    </>
  );
}

export default function RootLayout() {
  const i18n = useMemo(() => initI18n(), []);
  const client = useMemo(() => createApolloClient(), []);
  const { ready } = useAppFonts();

  useEffect(() => {
    if (ready) void SplashScreen.hideAsync();
  }, [ready]);

  if (!ready) return null;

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
