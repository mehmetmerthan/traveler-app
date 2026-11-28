import { Stack, useNavigation } from 'expo-router';
import { useTranslation } from 'react-i18next';

import { useStackScreenOptions } from '@/features/shell/stack-options';
import { IconButton } from '@/ui';

/**
 * The check-in flow (Nearby, Compose, Result) as its own stack inside a modal. The close
 * button dismisses the whole modal: `useNavigation()` here is the parent stack's navigation
 * for the `new-check-in` route, so `goBack()` pops the modal, not a step of the flow.
 */
export function CheckInFlowLayout() {
  const { t } = useTranslation();
  const navigation = useNavigation();
  const options = useStackScreenOptions();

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
    />
  );
}
