import { Stack, router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { routes } from '@/lib/routes';
import { EmptyState, Screen } from '@/ui';

/**
 * Any path the app has no screen for (an old or mistyped link). Instead of the router's
 * development page it says so in the user's language and leads home (or to the Intro when the
 * user is signed out: the auth gate decides what "home" is).
 */
export default function NotFoundRoute() {
  const { t } = useTranslation();
  return (
    <>
      <Stack.Screen options={{ headerShown: false }} />
      <Screen testID="screen-notFound" edges={['top', 'bottom']}>
        <View style={{ flex: 1, justifyContent: 'center' }}>
          <EmptyState
            icon="map-marker-off-outline"
            title={t('shell.notFound.title')}
            body={t('shell.notFound.body')}
            action={{
              label: t('shell.notFound.action'),
              icon: 'home-outline',
              onPress: () => router.replace(routes.home),
            }}
          />
        </View>
      </Screen>
    </>
  );
}
