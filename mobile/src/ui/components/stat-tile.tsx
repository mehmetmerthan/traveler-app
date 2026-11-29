import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { IconName } from '../theme/icons';
import { Icon } from './icon';
import { Surface } from './surface';
import { Text } from './text';
import { Touchable } from './touchable';
import { useTheme } from '../theme/theme-provider';

export type StatTileProps = {
  /** Numbers are formatted for the current language (Turkish groups thousands with a dot). */
  value: number | string;
  label: string;
  icon?: IconName;
  /** Makes the tile a button (followers and following open their lists). */
  onPress?: () => void;
  accessibilityHint?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** A big number with a small label: points, check-ins, badges. Pressable when `onPress` is given. */
export function StatTile({
  value,
  label,
  icon,
  onPress,
  accessibilityHint,
  testID,
  style,
}: StatTileProps) {
  const { i18n } = useTranslation();
  const { spacing } = useTheme();
  const text =
    typeof value === 'number' ? new Intl.NumberFormat(i18n.language).format(value) : value;
  const tile = (
    <Surface
      testID={onPress ? undefined : testID}
      accessible={!onPress}
      accessibilityLabel={onPress ? undefined : `${label}: ${text}`}
      tone="surface"
      radius="md"
      elevation="low"
      padding="lg"
      style={[{ gap: spacing.xs }, onPress ? undefined : style]}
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
  if (!onPress) return tile;
  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={`${label}: ${text}`}
      accessibilityHint={accessibilityHint}
      feedback="scale"
      onPress={onPress}
      style={style}
    >
      {tile}
    </Touchable>
  );
}
