import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { routes } from '@/lib/routes';
import { Button, Icon, Screen, Text, useTheme, type IconName } from '@/ui';

const highlights: { icon: IconName; key: 'checkIn' | 'share' | 'earn' }[] = [
  { icon: 'map-marker-check-outline', key: 'checkIn' },
  { icon: 'account-group-outline', key: 'share' },
  { icon: 'trophy-outline', key: 'earn' },
];

/**
 * First screen of a signed-out user (PERM-1): what the app does in three lines, then the two
 * ways in. Nothing here needs an account or a permission.
 */
export function IntroScreen() {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();

  return (
    <Screen testID="screen-intro">
      <View style={{ flex: 1, justifyContent: 'space-between', paddingVertical: spacing.xl }}>
        <View style={{ flex: 1, justifyContent: 'center', gap: spacing.xl }}>
          <View style={{ gap: spacing.lg }}>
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
          <View style={{ gap: spacing.lg }}>
            {highlights.map(({ icon, key }) => (
              <View
                key={key}
                testID={`intro-highlight-${key}`}
                accessible
                style={{ flexDirection: 'row', gap: spacing.md, alignItems: 'center' }}
              >
                <View
                  style={{
                    width: sizes.touchTarget,
                    height: sizes.touchTarget,
                    borderRadius: radii.md,
                    alignItems: 'center',
                    justifyContent: 'center',
                    backgroundColor: colors.surface,
                  }}
                >
                  <Icon name={icon} color="primary" />
                </View>
                <View style={{ flex: 1 }}>
                  <Text variant="bodyStrong">{t(`intro.features.${key}.title`)}</Text>
                  <Text variant="body" color="textSecondary">
                    {t(`intro.features.${key}.body`)}
                  </Text>
                </View>
              </View>
            ))}
          </View>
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
        </View>
      </View>
    </Screen>
  );
}
