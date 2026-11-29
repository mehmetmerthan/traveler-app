import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import type { PermissionState } from '@/lib/permissions';
import { Button, Card, Icon, Text, useTheme } from '@/ui';

export type NearbyOptInProps = {
  state: Exclude<PermissionState, 'granted'>;
  busy?: boolean;
  onEnable: () => void;
  onOpenSettings: () => void;
  testID?: string;
};

/**
 * The quiet, optional way to switch nearby places on (PERM-2). It explains first and only a tap
 * on its button shows the system dialog; the rest of Explore never waits for it. After a refusal
 * it offers to ask again, and once access is blocked it leads to the system settings.
 */
export function NearbyOptIn({
  state,
  busy = false,
  onEnable,
  onOpenSettings,
  testID,
}: NearbyOptInProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  const copy = state === 'undetermined' ? 'rationale' : state;
  return (
    <Card testID={testID} padding="lg" style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarMd,
            height: sizes.avatarMd,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: colors.accentSoft,
          }}
        >
          <Icon name="crosshairs-gps" color="onAccentSoft" />
        </View>
        <View style={{ flex: 1 }}>
          <Text variant="title3" accessibilityRole="header">
            {t('explore.nearbyOptIn.title')}
          </Text>
        </View>
      </View>
      <Text variant="body" color="textSecondary">
        {t(`explore.nearbyOptIn.${copy}`)}
      </Text>
      {state === 'blocked' ? (
        <Button
          testID={testID ? `${testID}-settings` : undefined}
          label={t('permissions.openSettings')}
          icon="cog-outline"
          variant="secondary"
          onPress={onOpenSettings}
        />
      ) : (
        <Button
          testID={testID ? `${testID}-enable` : undefined}
          label={state === 'denied' ? t('permissions.tryAgain') : t('explore.nearbyOptIn.enable')}
          icon="map-marker-outline"
          variant="secondary"
          loading={busy}
          onPress={onEnable}
        />
      )}
    </Card>
  );
}
