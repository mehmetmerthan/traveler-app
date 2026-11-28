import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { routes } from '@/lib/routes';
import { Button, Icon, Screen, Text, useTheme } from '@/ui';

import { devUserId } from './session-source';
import { useSession } from './session-store';

/**
 * First screen of a signed-out user. The two buttons lead into the auth forms; the development
 * shortcut at the bottom exists only when `__DEV__` is true, so the shell can be walked through
 * before real sign-in lands (P2-04).
 */
export function IntroScreen() {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  const { signIn } = useSession();

  return (
    <Screen testID="screen-intro">
      <View style={{ flex: 1, justifyContent: 'space-between', paddingVertical: spacing.xl }}>
        <View style={{ flex: 1, justifyContent: 'center', gap: spacing.lg }}>
          <View
            style={{
              width: sizes.avatarXl,
              height: sizes.avatarXl,
              borderRadius: radii.pill,
              alignItems: 'center',
              justifyContent: 'center',
              backgroundColor: colors.primarySoft,
            }}
          >
            <Icon name="compass-rose" size="xl" color="onPrimarySoft" />
          </View>
          <Text variant="display" accessibilityRole="header">
            {t('intro.title')}
          </Text>
          <Text variant="bodyLarge" color="textSecondary">
            {t('intro.body')}
          </Text>
        </View>
        <View style={{ gap: spacing.sm }}>
          <Button
            label={t('intro.register')}
            size="lg"
            fullWidth
            onPress={() => router.push(routes.register)}
          />
          <Button
            label={t('intro.signIn')}
            size="lg"
            variant="secondary"
            fullWidth
            onPress={() => router.push(routes.signIn)}
          />
          {__DEV__ ? (
            <Button
              label={t('intro.devSignIn')}
              variant="ghost"
              icon="wrench-outline"
              fullWidth
              onPress={() => signIn(devUserId)}
            />
          ) : null}
        </View>
      </View>
    </Screen>
  );
}
