import { Stack, useNavigation } from 'expo-router';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';

import { useStackScreenOptions } from '@/features/shell/stack-options';
import { IconButton } from '@/ui';

import { useComposeStore } from './compose-store';

/**
 * The check-in flow (Nearby, Compose, Result) as its own stack inside a modal. The close
 * button dismisses the whole modal: `useNavigation()` here is the parent stack's navigation
 * for the `new-check-in` route, so `goBack()` pops the modal, not a step of the flow.
 *
 * The compose session (request id, caption, photos, result) lives exactly as long as the
 * flow: closing the modal drops it, so the next check-in starts clean with a new request id.
 */
export function CheckInFlowLayout() {
  const { t } = useTranslation();
  const navigation = useNavigation();
  const options = useStackScreenOptions();

  useEffect(() => () => useComposeStore.getState().reset(), []);

  return (
    <Stack
      screenOptions={{
        ...options,
        headerRight: () => (
          <IconButton
            testID="check-in-flow-close"
            icon="close"
            label={t('nav.close')}
            onPress={() => navigation.goBack()}
          />
        ),
      }}
    >
      {/* The check-in is saved: going back to the form would invite a duplicate. */}
      <Stack.Screen name="result" options={{ headerBackVisible: false, gestureEnabled: false }} />
    </Stack>
  );
}
