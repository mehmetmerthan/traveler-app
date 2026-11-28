import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { IconName } from '../theme/icons';
import { Icon } from './icon';
import { Surface } from './surface';
import { Text } from './text';
import { useTheme } from '../theme/theme-provider';

export type StatTileProps = {
  /** Numbers are formatted for the current language (Turkish groups thousands with a dot). */
  value: number | string;
  label: string;
  icon?: IconName;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** A big number with a small label: points, check-ins, badges. */
export function StatTile({ value, label, icon, testID, style }: StatTileProps) {
  const { i18n } = useTranslation();
  const { spacing } = useTheme();
  const text =
    typeof value === 'number' ? new Intl.NumberFormat(i18n.language).format(value) : value;
  return (
    <Surface
      testID={testID}
      accessible
      accessibilityLabel={`${label}: ${text}`}
      tone="surface"
      radius="md"
      elevation="low"
      padding="lg"
      style={[{ gap: spacing.xs }, style]}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}>
        {icon ? <Icon name={icon} size="sm" color="primary" /> : null}
        <Text variant="caption" color="textSecondary" style={{ flexShrink: 1 }}>
          {label}
        </Text>
      </View>
      <Text variant="numeral" color="textPrimary">
        {text}
      </Text>
    </Surface>
  );
}
