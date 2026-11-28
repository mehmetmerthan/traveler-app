import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Text } from './text';

export type CounterBadgeProps = {
  count: number;
  /** Display cap: counts above it show as "99+". A presentation limit, not a business rule. */
  max?: number;
  /** Render a zero count instead of nothing. */
  showZero?: boolean;
  /** Overrides the default "n new" announcement. */
  accessibilityLabel?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Small count bubble for tabs and the notification bell. */
export function CounterBadge({
  count,
  max = 99,
  showZero = false,
  accessibilityLabel,
  testID,
  style,
}: CounterBadgeProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii, borderWidths } = useTheme();
  if (count <= 0 && !showZero) return null;
  const text = count > max ? `${max}+` : String(Math.max(count, 0));

  return (
    <View
      testID={testID}
      accessible
      accessibilityLabel={accessibilityLabel ?? t('ui.counterNew', { count })}
      style={[
        {
          minWidth: sizes.iconMd,
          minHeight: sizes.iconMd,
          paddingHorizontal: spacing.xs,
          alignItems: 'center',
          justifyContent: 'center',
          borderRadius: radii.pill,
          borderWidth: borderWidths.hairline,
          borderColor: colors.accent,
          backgroundColor: colors.accentSoft,
        },
        style,
      ]}
    >
      <Text variant="numeralSmall" color="onAccentSoft">
        {text}
      </Text>
    </View>
  );
}
