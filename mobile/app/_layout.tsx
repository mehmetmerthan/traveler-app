import { ApolloProvider } from '@apollo/client/react';
import { Stack } from 'expo-router';
import { useMemo } from 'react';
import { I18nextProvider } from 'react-i18next';

import { createApolloClient } from '@/lib/apollo';
import { initI18n } from '@/lib/i18n';

export default function RootLayout() {
  const i18n = useMemo(() => initI18n(), []);
  const client = useMemo(() => createApolloClient(), []);

  return (
    <I18nextProvider i18n={i18n}>
      <ApolloProvider client={client}>
        <Stack screenOptions={{ headerShown: false }} />
      </ApolloProvider>
    </I18nextProvider>
  );
}
