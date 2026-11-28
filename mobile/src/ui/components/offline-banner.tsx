import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';

export type OfflineBannerProps = {
  /** Connectivity is detected elsewhere (P1-04); this component only presents it. */
  visible: boolean;
  /** Defaults to the localized "You are offline". */
  title?: string;
  /** Defaults to the localized explanation. */
  body?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Thin warning banner shown at the top of a screen while the device has no connection. */
export function OfflineBanner({ visible, title, body, testID, style }: OfflineBannerProps) {
  const { t } = useTranslation();
  const { colors, spacing } = useTheme();
  if (!visible) return null;
  return (
    <View
      testID={testID}
      accessibilityRole="alert"
      accessibilityLiveRegion="polite"
      accessible
      accessibilityLabel={`${title ?? t('ui.offline.title')}. ${body ?? t('ui.offline.body')}`}
      style={[
        {
          flexDirection: 'row',
          alignItems: 'center',
          gap: spacing.md,
          paddingVertical: spacing.md,
          paddingHorizontal: spacing.lg,
          backgroundColor: colors.warningSoft,
        },
        style,
      ]}
    >
      <Icon name="wifi-off" color="onWarningSoft" />
      <View style={{ flex: 1, gap: spacing.xxs }}>
        <Text variant="label" color="onWarningSoft">
          {title ?? t('ui.offline.title')}
        </Text>
        <Text variant="caption" color="onWarningSoft">
          {body ?? t('ui.offline.body')}
        </Text>
      </View>
    </View>
  );
}
