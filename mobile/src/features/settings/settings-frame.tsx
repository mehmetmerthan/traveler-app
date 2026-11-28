import { Stack } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

import { Screen, type ScreenProps } from '@/ui';

/** Shared frame of the settings screens: native header title and the screen root with its test id. */
export function SettingsScreenFrame({
  id,
  keyboardAvoiding = false,
  refreshControl,
  children,
}: {
  /** The `screens.<id>` key: its title is the header, and `screen-<id>` is the test id. */
  id: string;
  keyboardAvoiding?: boolean;
  refreshControl?: ScreenProps['refreshControl'];
  children: ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <>
      <Stack.Screen options={{ title: t(`screens.${id}.title`) }} />
      <Screen
        edges={['bottom']}
        keyboardAvoiding={keyboardAvoiding}
        refreshControl={refreshControl}
        testID={`screen-${id}`}
      >
        {children}
      </Screen>
    </>
  );
}
